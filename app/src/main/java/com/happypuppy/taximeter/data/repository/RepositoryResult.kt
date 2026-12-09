package com.happypuppy.taximeter.data.repository

import kotlinx.coroutines.CancellationException

/**
 * Runs a suspending repository block and wraps non-cancellation exceptions into [Result.failure],
 * preserving Kotlin structured concurrency by rethrowing [CancellationException].
 */
internal inline fun <T> safeRepoCall(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
