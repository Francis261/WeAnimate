package com.example.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates request spacing and automatic retry backoff for agentic AI turns so the app
 * never floods provider endpoints while recovering reliably from transient failures.
 */
data class AiRetryEvent(
    val attempt: Int,
    val maxRetries: Int,
    val delayMs: Long,
    val reason: String,
    val isRateLimit: Boolean,
)

class AiExhaustedRetriesException(
    val attemptsMade: Int,
    val maxRetries: Int,
    val lastReason: String,
    cause: Throwable? = null,
) : Exception(
    "Stopped after $maxRetries retries ($attemptsMade total attempts). Reason: $lastReason",
    cause,
)

class AiRequestPacer(
    private val minGapMs: Long = AiRetryPolicy.DEFAULT_MIN_REQUEST_GAP_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) {
    @Volatile
    private var lastFinishedAtMs: Long = 0L
    private val turnMutex = Mutex()

    /** Serializes requests sharing this pacer so concurrent callers cannot bypass spacing. */
    suspend fun <T> withExclusiveTurn(block: suspend () -> T): T = turnMutex.withLock { block() }

    suspend fun awaitTurnGap(onWaiting: suspend (Long) -> Unit = {}) {
        val last = lastFinishedAtMs
        if (last <= 0L) return
        val elapsed = clockMs() - last
        val remaining = minGapMs - elapsed
        if (remaining > 0L) {
            onWaiting(remaining)
            sleeper(remaining)
        }
    }

    fun markRequestFinished() {
        lastFinishedAtMs = clockMs()
    }
}

object AiRetryPolicy {
    const val MAX_TRANSIENT_RETRIES = 10
    /** Fixed local retry wait. It never grows with the retry number. */
    const val DEFAULT_RETRY_DELAY_MS = 5_000L
    const val DEFAULT_MIN_REQUEST_GAP_MS = 1_600L

    @Suppress("UNUSED_PARAMETER")
    fun computeRetryDelayMs(retryNumber: Int, isRateLimit: Boolean): Long = DEFAULT_RETRY_DELAY_MS

    /** Honors an explicit provider Retry-After hint; otherwise uses the fixed local delay. */
    fun retryAfterMs(error: Throwable): Long? {
        val text = generateSequence(error) { it.cause }.take(5)
            .joinToString(" ") { it.message.orEmpty() }
        val seconds = Regex("(?i)retry[-_ ]after\\s*[:=]?\\s*(\\d+(?:\\.\\d+)?)\\s*s?")
            .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        return seconds?.takeIf { it >= 0.0 }?.let { (it * 1_000.0).toLong() }
    }

    fun isRateLimitError(error: Throwable): Boolean {
        val msg = collectErrorText(error)
        return "429" in msg ||
            "rate limit" in msg ||
            "too many requests" in msg ||
            "resource exhausted" in msg ||
            "resource_exhausted" in msg ||
            "quota" in msg
    }

    fun isRetryableAiError(error: Throwable): Boolean {
        if (error is CancellationException) return false
        if (error is AiExhaustedRetriesException) return false
        val msg = collectErrorText(error)
        // Hard permanent errors that will not improve by repeating the exact same request
        val permanent =
            "authentication failed" in msg ||
                "http 401" in msg ||
                "http 403" in msg ||
                "invalid api key" in msg ||
                "no api key saved" in msg ||
                "api key is missing" in msg ||
                "not found for account" in msg ||
                "model retired" in msg ||
                "http 410" in msg ||
                "base url must start with https" in msg ||
                "private or local network" in msg ||
                "invalid url" in msg ||
                "app check" in msg ||
                // Malformed request: the same body will be rejected the same way every time.
                "http 400" in msg ||
                "http 404" in msg ||
                "http 422" in msg ||
                "invalid request" in msg ||
                // Account balance: the provider priced the request against the account and
                // refused it. Repeating it cannot help and only delays the real error.
                "http 402" in msg ||
                "requires more credits" in msg ||
                "insufficient credit" in msg ||
                "not enough credit" in msg ||
                "payment required" in msg
        if (permanent) return false

        // All transient network/server/rate-limit/output/parsing glitches retry cleanly
        return isRateLimitError(error) ||
            "500" in msg ||
            "502" in msg ||
            "503" in msg ||
            "504" in msg ||
            "timeout" in msg ||
            "timed out" in msg ||
            "deadline" in msg ||
            "unavailable" in msg ||
            "overloaded" in msg ||
            "high demand" in msg ||
            "safety screen" in msg ||
            "empty response" in msg ||
            "no completion choices" in msg ||
            "connection reset" in msg ||
            "connection abort" in msg ||
            "broken pipe" in msg ||
            "eof" in msg ||
            "socket" in msg ||
            "network" in msg ||
            "unable to resolve host" in msg ||
            "failed to connect" in msg ||
            "json" in msg ||
            error.isMaxTokenStop()
    }

    fun shortFailureReason(error: Throwable): String {
        val raw = formatFriendlyAiError(error).trim()
        return raw.ifBlank { error::class.simpleName ?: "Unknown provider error" }.take(180)
    }

    private fun collectErrorText(error: Throwable): String {
        return generateSequence(error) { it.cause }
            .take(5)
            .joinToString(" | ") { "${it::class.simpleName.orEmpty()} ${it.message.orEmpty()}" }
            .lowercase()
    }

    /**
     * Executes [block] with a minimum pacing gap before every call and automatic retries
     * up to [maxRetries] times on retryable failures.
     */
    suspend fun <T> executeWithPacingAndRetry(
        pacer: AiRequestPacer,
        maxRetries: Int = MAX_TRANSIENT_RETRIES,
        sleeper: suspend (Long) -> Unit = { delay(it) },
        onPacing: suspend (waitMs: Long) -> Unit = {},
        onRetry: suspend (AiRetryEvent) -> Unit = {},
        block: suspend (attemptIndex: Int) -> T,
    ): T {
        return pacer.withExclusiveTurn {
        val safeMaxRetries = maxRetries.coerceIn(0, MAX_TRANSIENT_RETRIES)
        var lastError: Throwable? = null
        for (attempt in 0..safeMaxRetries) {
            pacer.awaitTurnGap(onWaiting = onPacing)
            try {
                val result = block(attempt)
                pacer.markRequestFinished()
                return@withExclusiveTurn result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                pacer.markRequestFinished()
                lastError = e
                val canRetry = attempt < safeMaxRetries && isRetryableAiError(e)
                if (!canRetry) {
                    if (attempt >= safeMaxRetries && isRetryableAiError(e)) {
                        throw AiExhaustedRetriesException(
                            attemptsMade = attempt + 1,
                            maxRetries = safeMaxRetries,
                            lastReason = shortFailureReason(e),
                            cause = e,
                        )
                    }
                    throw e
                }
                val retryNum = attempt + 1
                val rateLimited = isRateLimitError(e)
                val fixedWaitMs = computeRetryDelayMs(retryNum, isRateLimit = rateLimited)
                val providerWaitMs = if (rateLimited) retryAfterMs(e) else null
                val waitMs = maxOf(fixedWaitMs, providerWaitMs ?: 0L)
                onRetry(
                    AiRetryEvent(
                        attempt = retryNum,
                        maxRetries = safeMaxRetries,
                        delayMs = waitMs,
                        reason = shortFailureReason(e),
                        isRateLimit = rateLimited,
                    )
                )
                sleeper(waitMs)
            }
        }
        val finalErr = lastError ?: IllegalStateException("AI request failed without error detail.")
        throw AiExhaustedRetriesException(
            attemptsMade = safeMaxRetries + 1,
            maxRetries = safeMaxRetries,
            lastReason = shortFailureReason(finalErr),
            cause = finalErr,
        )
        }
    }
}
