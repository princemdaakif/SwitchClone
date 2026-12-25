package com.televault.aakif.backup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.televault.aakif.data.model.NetworkPerformanceMode
import java.util.concurrent.atomic.AtomicLong

data class AdaptiveTransferProfile(
    val chunkSizeBytes: Long,
    val parallelStreams: Int,
    val prefetchAheadChunks: Int,
    val isSlowLink: Boolean,
    val reason: String
)

/**
 * Monitors active Android connectivity (Wi-Fi vs metered cellular, link bandwidth) and
 * rolling transfer throughput to adapt chunk sizes and concurrent stream counts automatically:
 * - Slow/metered/low-data links: 2–4 MB chunks, 1 steady stream, 1 prefetch chunk
 * - Fast Wi-Fi links: 16–32 MB chunks, 2–4 concurrent streams, 3 prefetch chunks
 */
object NetworkAdaptationEngine {
    const val CHUNK_2MB = 2L * 1024L * 1024L
    const val CHUNK_4MB = 4L * 1024L * 1024L
    const val CHUNK_8MB = 8L * 1024L * 1024L
    const val CHUNK_16MB = 16L * 1024L * 1024L
    const val CHUNK_32MB = 32L * 1024L * 1024L
    const val CHUNK_1900MB = 1900L * 1024L * 1024L

    private const val SLOW_LINK_KBPS_THRESHOLD = 2_500
    private const val SLOW_EWMA_BYTES_PER_SEC = 350_000L

    private val ewmaBytesPerSec = AtomicLong(0L)

    fun recordTransferSample(bytesTransferred: Long, durationMs: Long) {
        if (bytesTransferred <= 0L || durationMs <= 0L) return
        val instantBps = (bytesTransferred * 1000L) / durationMs.coerceAtLeast(1L)
        val prev = ewmaBytesPerSec.get()
        val next = if (prev <= 0L) instantBps else ((prev * 7L) + (instantBps * 3L)) / 10L
        ewmaBytesPerSec.set(next.coerceAtLeast(1L))
    }

    fun getEwmaBytesPerSec(): Long = ewmaBytesPerSec.get()

    fun resetSamplesForTest() {
        ewmaBytesPerSec.set(0L)
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun evaluate(
        context: Context,
        mode: NetworkPerformanceMode,
        lowDataMode: Boolean,
        requestedChunkBytes: Long = CHUNK_1900MB,
        configuredStreams: Int = 3
    ): AdaptiveTransferProfile {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val net = cm?.activeNetwork
        val caps = net?.let { cm.getNetworkCapabilities(it) }
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isMetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
        val downstreamKbps = caps?.linkDownstreamBandwidthKbps ?: 0
        return computeAdaptiveProfile(
            mode = mode,
            lowDataMode = lowDataMode,
            isWifi = isWifi,
            isMetered = isMetered,
            downstreamKbps = downstreamKbps,
            ewmaThroughputBytesPerSec = ewmaBytesPerSec.get(),
            requestedChunkBytes = requestedChunkBytes,
            configuredStreams = configuredStreams
        )
    }

    fun currentPrefetchAheadChunks(
        context: Context,
        mode: NetworkPerformanceMode = NetworkPerformanceMode.AUTO,
        lowDataMode: Boolean = false
    ): Int = evaluate(context, mode, lowDataMode).prefetchAheadChunks

    fun computeAdaptiveProfile(
        mode: NetworkPerformanceMode,
        lowDataMode: Boolean,
        isWifi: Boolean,
        isMetered: Boolean,
        downstreamKbps: Int,
        ewmaThroughputBytesPerSec: Long,
        requestedChunkBytes: Long = CHUNK_1900MB,
        configuredStreams: Int = 3
    ): AdaptiveTransferProfile {
        // Respect user-requested Telegram split size up to 1.9 GB (1900 MB).
        // Never secretly chop files into 2 MB spam parts — adapt stream concurrency instead.
        val desiredChunk = requestedChunkBytes.coerceIn(CHUNK_16MB, CHUNK_1900MB)
        val chunkLabel = if (desiredChunk >= 1024L * 1024L * 1024L) {
            "%.1f GB".format(desiredChunk / (1024.0 * 1024.0 * 1024.0))
        } else {
            "${desiredChunk / (1024L * 1024L)} MB"
        }

        if (lowDataMode) {
            return AdaptiveTransferProfile(
                chunkSizeBytes = CHUNK_2MB,
                parallelStreams = 1,
                prefetchAheadChunks = 1,
                isSlowLink = true,
                reason = "Low Data mode (2 MB chunks, 1 steady stream)"
            )
        }
        if (mode == NetworkPerformanceMode.LOW_SPEED_FRIENDLY) {
            return AdaptiveTransferProfile(
                chunkSizeBytes = CHUNK_4MB,
                parallelStreams = 1,
                prefetchAheadChunks = 1,
                isSlowLink = true,
                reason = "Low-Speed Friendly mode (4 MB chunks, 1 steady stream)"
            )
        }

        val slowMeasured = ewmaThroughputBytesPerSec in 1L..SLOW_EWMA_BYTES_PER_SEC
        val slowLinkCap = downstreamKbps in 1..SLOW_LINK_KBPS_THRESHOLD
        if (isMetered || !isWifi || slowMeasured || slowLinkCap) {
            return AdaptiveTransferProfile(
                chunkSizeBytes = desiredChunk,
                parallelStreams = 1,
                prefetchAheadChunks = 1,
                isSlowLink = true,
                reason = "Metered/cellular link ($chunkLabel Telegram parts, 1 steady stream)"
            )
        }

        val streams = configuredStreams.coerceIn(2, 4)
        return AdaptiveTransferProfile(
            chunkSizeBytes = desiredChunk,
            parallelStreams = streams,
            prefetchAheadChunks = 3,
            isSlowLink = false,
            reason = "Fast Wi-Fi ($chunkLabel Telegram parts, $streams streams)"
        )
    }
}
