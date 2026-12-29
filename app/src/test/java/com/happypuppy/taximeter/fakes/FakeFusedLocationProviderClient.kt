package com.happypuppy.taximeter.fakes

import android.app.Activity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.tasks.OnFailureListener
import com.google.android.gms.tasks.OnSuccessListener
import com.google.android.gms.tasks.Task
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.Executor

/**
 * [FusedLocationProviderClient] is a wide interface; a [Proxy] keeps the fake
 * free of dozens of unused overrides. Every call returns null unless [handler]
 * says otherwise.
 */
object FakeFusedLocationProviderClient {

    /** Captures the latest [LocationCallback] passed to `requestLocationUpdates`. */
    class CapturingClient {
        var lastCallback: LocationCallback? = null
            private set

        val client: FusedLocationProviderClient = create { method, args ->
            if (method.name == "requestLocationUpdates") {
                lastCallback = args?.filterIsInstance<LocationCallback>()?.firstOrNull()
                completedTask()
            } else {
                null
            }
        }
    }

    /** Accepts every call and does nothing. */
    fun noOp(): FusedLocationProviderClient = create { method, _ ->
        if (method.name == "requestLocationUpdates") completedTask() else null
    }

    /** Behaves like the real client when the location runtime permission is missing. */
    fun withoutPermission(): FusedLocationProviderClient = create { method, _ ->
        if (method.name == "requestLocationUpdates") {
            throw SecurityException("Client must have ACCESS_FINE_LOCATION permission")
        }
        null
    }

    /** Returns a failed Task when `requestLocationUpdates` is called, invoking failure listeners on JVM. */
    fun failingAsync(
        error: Exception = SecurityException("Async permission denied")
    ): FusedLocationProviderClient = create { method, _ ->
        if (method.name == "requestLocationUpdates") {
            FakeFailedTask<Void>(error)
        } else {
            null
        }
    }

    private fun completedTask(): Task<Void> = FakeCompletedTask()

    private class FakeCompletedTask<T> : Task<T>() {
        override fun isComplete(): Boolean = true
        override fun isSuccessful(): Boolean = true
        override fun isCanceled(): Boolean = false
        @Suppress("UNCHECKED_CAST")
        override fun getResult(): T = null as T

        override fun <X : Throwable?> getResult(exceptionType: Class<X>): T = result

        override fun getException(): Exception? = null

        override fun addOnSuccessListener(listener: OnSuccessListener<in T>): Task<T> {
            listener.onSuccess(result)
            return this
        }

        override fun addOnSuccessListener(
            executor: Executor,
            listener: OnSuccessListener<in T>
        ): Task<T> {
            executor.execute { listener.onSuccess(result) }
            return this
        }

        override fun addOnSuccessListener(
            activity: Activity,
            listener: OnSuccessListener<in T>
        ): Task<T> = this

        override fun addOnFailureListener(listener: OnFailureListener): Task<T> = this

        override fun addOnFailureListener(
            executor: Executor,
            listener: OnFailureListener
        ): Task<T> = this

        override fun addOnFailureListener(
            activity: Activity,
            listener: OnFailureListener
        ): Task<T> = this
    }

    private class FakeFailedTask<T>(private val error: Exception) : Task<T>() {
        override fun isComplete(): Boolean = true
        override fun isSuccessful(): Boolean = false
        override fun isCanceled(): Boolean = false
        override fun getResult(): T = throw error

        override fun <X : Throwable?> getResult(exceptionType: Class<X>): T {
            if (exceptionType.isInstance(error)) {
                exceptionType.cast(error)?.let { throw it }
            }
            throw error
        }

        override fun getException(): Exception = error

        override fun addOnSuccessListener(listener: OnSuccessListener<in T>): Task<T> = this

        override fun addOnSuccessListener(
            executor: Executor,
            listener: OnSuccessListener<in T>
        ): Task<T> = this

        override fun addOnSuccessListener(
            activity: Activity,
            listener: OnSuccessListener<in T>
        ): Task<T> = this

        override fun addOnFailureListener(listener: OnFailureListener): Task<T> {
            listener.onFailure(error)
            return this
        }

        override fun addOnFailureListener(
            executor: Executor,
            listener: OnFailureListener
        ): Task<T> {
            executor.execute { listener.onFailure(error) }
            return this
        }

        override fun addOnFailureListener(
            activity: Activity,
            listener: OnFailureListener
        ): Task<T> {
            listener.onFailure(error)
            return this
        }
    }

    private fun create(handler: (Method, Array<Any?>?) -> Any?): FusedLocationProviderClient =
        Proxy.newProxyInstance(
            FusedLocationProviderClient::class.java.classLoader,
            arrayOf(FusedLocationProviderClient::class.java)
        ) { _, method, args -> handler(method, args) } as FusedLocationProviderClient
}
