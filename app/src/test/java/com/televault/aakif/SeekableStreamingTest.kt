package com.televault.aakif

import com.televault.aakif.backup.FloodWaitHelper
import com.televault.aakif.backup.MediaIndexSyncEngine
import com.televault.aakif.backup.SeekableChunkCrypto
import com.televault.aakif.backup.SeekableChunkDescriptor
import com.televault.aakif.backup.computeSlidingPrefetchWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeekableStreamingTest {

    @Test
    fun findChunkIndex_binarySearchesExactRanges() {
        val chunks = listOf(
            SeekableChunkDescriptor(0, plainOffset = 0L, plainLength = 100L, encryptedSizeBytes = 164L),
            SeekableChunkDescriptor(1, plainOffset = 100L, plainLength = 150L, encryptedSizeBytes = 214L),
            SeekableChunkDescriptor(2, plainOffset = 250L, plainLength = 50L, encryptedSizeBytes = 114L)
        )
        assertEquals(0, SeekableChunkCrypto.findChunkIndex(chunks, 0L))
        assertEquals(0, SeekableChunkCrypto.findChunkIndex(chunks, 99L))
        assertEquals(1, SeekableChunkCrypto.findChunkIndex(chunks, 100L))
        assertEquals(1, SeekableChunkCrypto.findChunkIndex(chunks, 249L))
        assertEquals(2, SeekableChunkCrypto.findChunkIndex(chunks, 250L))
        assertEquals(2, SeekableChunkCrypto.findChunkIndex(chunks, 299L))
        assertEquals(-1, SeekableChunkCrypto.findChunkIndex(chunks, 300L))
        assertEquals(-1, SeekableChunkCrypto.findChunkIndex(chunks, -5L))
    }

    @Test
    fun floodWaitHelper_parsesTelegramWaitDurations() {
        assertEquals(18L, FloodWaitHelper.parseWaitSeconds("FLOOD_WAIT_18"))
        assertEquals(42L, FloodWaitHelper.parseWaitSeconds("A wait of 42 seconds is required"))
        assertEquals(120L, FloodWaitHelper.parseWaitSeconds("FLOOD_WAIT_999"))
        assertNull(FloodWaitHelper.parseWaitSeconds("Network timeout"))
    }

    @Test
    fun mediaIndexSyncEngine_guessesExpectedMimeTypes() {
        assertEquals("video/mp4", MediaIndexSyncEngine.guessMimeType("clip.MP4"))
        assertEquals("audio/mpeg", MediaIndexSyncEngine.guessMimeType("track.mp3"))
        assertEquals("image/webp", MediaIndexSyncEngine.guessMimeType("photo.webp"))
        assertEquals("application/pdf", MediaIndexSyncEngine.guessMimeType("report.pdf"))
        assertEquals("application/vnd.android.package-archive", MediaIndexSyncEngine.guessMimeType("app.apk"))
    }

    @Test
    fun slidingPrefetchWindow_warmsTailOnStartAndAdaptsToSeekDirection() {
        assertEquals(
            emptyList<Int>(),
            computeSlidingPrefetchWindow(currentChunkIndex = 0, totalChunks = 1, seekingBackward = false)
        )
        assertEquals(
            listOf(1, 2, 3, 7),
            computeSlidingPrefetchWindow(currentChunkIndex = 0, totalChunks = 8, seekingBackward = false)
        )
        assertEquals(
            listOf(4, 5, 6, 2),
            computeSlidingPrefetchWindow(currentChunkIndex = 3, totalChunks = 8, seekingBackward = false)
        )
        assertEquals(
            listOf(4, 3, 6),
            computeSlidingPrefetchWindow(currentChunkIndex = 5, totalChunks = 8, seekingBackward = true)
        )
    }
}
