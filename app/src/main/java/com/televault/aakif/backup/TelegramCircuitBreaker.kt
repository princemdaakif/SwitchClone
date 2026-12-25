package com.televault.aakif.backup

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

enum class CircuitState {
    CLOSED,
    OPEN,
    HALF_OPEN
}

/**
 * Thread-safe Circuit Breaker + Rate-Limit Guard for Telegram MTProto & Cloud API calls.
 * Protects against FloodWait storms and repeated network hang failures with exponential cooldown.
 */
class TelegramCircuitBreaker(
    private val failureThreshold: Int = 4,
    private val baseCooldownMs: Long = 15_000L,
    private val maxCooldownMs: Long = 120_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = ReentrantLock()
    private var state: CircuitState = CircuitState.CLOSED
    private var consecutiveFailures: Int = 0
    private var openUntilMs: Long = 0L
    private var lastAttemptMs: Long = 0L
    private var minIntervalMs: Long = 0L

    fun currentState(): CircuitState = lock.withLock {
        refreshStateLocked(clockMs())
        state
    }

    fun remainingCooldownMs(): Long = lock.withLock {
        val now = clockMs()
        refreshStateLocked(now)
        if (state == CircuitState.OPEN) (openUntilMs - now).coerceAtLeast(0L) else 0L
    }

    fun ensureCanExecute(module: String = "TELEGRAM"): Result<Unit> = lock.withLock {
        val now = clockMs()
        refreshStateLocked(now)
        if (state == CircuitState.OPEN) {
            val waitSec = ((openUntilMs - now) / 1000L).coerceAtLeast(1L)
            DiagnosticLogBuffer.warn(module, "CIRCUIT_OPEN", "Paused Telegram calls for ${waitSec}s cooldown")
            return@withLock Result.failure(
                IllegalStateException("Telegram rate-limit protection active. Retry in ${waitSec}s.")
            )
        }
        if (minIntervalMs > 0L && (now - lastAttemptMs) < minIntervalMs) {
            val gap = minIntervalMs - (now - lastAttemptMs)
            if (gap > 0L) {
                lastAttemptMs = now + gap
            }
        } else {
            lastAttemptMs = now
        }
        Result.success(Unit)
    }

    fun recordSuccess() {
        lock.withLock {
            state = CircuitState.CLOSED
            consecutiveFailures = 0
            openUntilMs = 0L
            minIntervalMs = 0L
        }
    }

    fun recordFailure(throwable: Throwable?, module: String = "TELEGRAM") {
        val msg = throwable?.message.orEmpty()
        val floodWaitSeconds = extractFloodWaitSeconds(msg)
        lock.withLock {
            val now = clockMs()
            if (floodWaitSeconds > 0L) {
                val cooldown = (floodWaitSeconds * 1000L).coerceIn(5_000L, maxCooldownMs)
                state = CircuitState.OPEN
                consecutiveFailures = failureThreshold
                openUntilMs = now + cooldown
                minIntervalMs = 1_500L
                DiagnosticLogBuffer.warn(module, "FLOOD_WAIT", "Rate limited; backing off ${cooldown / 1000L}s")
                return
            }

            if (isUserOrValidationError(msg)) {
                return
            }

            consecutiveFailures++
            if (state == CircuitState.HALF_OPEN || consecutiveFailures >= failureThreshold) {
                val shift = (consecutiveFailures - failureThreshold).coerceIn(0, 3)
                val cooldown = (baseCooldownMs shl shift).coerceAtMost(maxCooldownMs)
                state = CircuitState.OPEN
                openUntilMs = now + cooldown
                DiagnosticLogBuffer.warn(module, "CIRCUIT_TRIPPED", "Opened circuit for ${cooldown / 1000L}s after $consecutiveFailures failures")
            }
        }
    }

    fun reset() {
        lock.withLock {
            state = CircuitState.CLOSED
            consecutiveFailures = 0
            openUntilMs = 0L
            lastAttemptMs = 0L
            minIntervalMs = 0L
        }
    }

    private fun refreshStateLocked(now: Long) {
        if (state == CircuitState.OPEN && now >= openUntilMs) {
            state = CircuitState.HALF_OPEN
        }
    }

    companion object {
        private val floodRegex = Regex("(?i)FLOOD_WAIT_(\\d+)|retry(?:\\s+in|\\s+after)?\\s+(\\d+)\\s*s")

        fun extractFloodWaitSeconds(message: String): Long {
            val m = floodRegex.find(message) ?: return 0L
            val g1 = m.groupValues.getOrNull(1)?.toLongOrNull()
            val g2 = m.groupValues.getOrNull(2)?.toLongOrNull()
            return g1 ?: g2 ?: 0L
        }

        private fun isUserOrValidationError(message: String): Boolean {
            val lower = message.lowercase()
            return lower.contains("cancelled") ||
                lower.contains("phone_number_invalid") ||
                lower.contains("phone_code_invalid") ||
                lower.contains("password_hash_invalid") ||
                lower.contains("session_password_needed") ||
                lower.contains("enter a valid phone") ||
                lower.contains("enter the 5-digit")
        }
    }
}

object TelegramCircuitBreakerRegistry {
    val shared = TelegramCircuitBreaker()
}
