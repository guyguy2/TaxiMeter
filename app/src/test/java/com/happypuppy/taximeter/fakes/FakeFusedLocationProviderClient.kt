package com.happypuppy.taximeter.fakes

import com.google.android.gms.location.FusedLocationProviderClient
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * [FusedLocationProviderClient] is a wide interface; a [Proxy] keeps the fake
 * free of dozens of unused overrides. Every call returns null unless [handler]
 * says otherwise.
 */
object FakeFusedLocationProviderClient {

    /** Accepts every call and does nothing. */
    fun noOp(): FusedLocationProviderClient = create { _, _ -> null }

    /** Behaves like the real client when the location runtime permission is missing. */
    fun withoutPermission(): FusedLocationProviderClient = create { method, _ ->
        if (method.name == "requestLocationUpdates") {
            throw SecurityException("Client must have ACCESS_FINE_LOCATION permission")
        }
        null
    }

    private fun create(handler: (Method, Array<Any?>?) -> Any?): FusedLocationProviderClient =
        Proxy.newProxyInstance(
            FusedLocationProviderClient::class.java.classLoader,
            arrayOf(FusedLocationProviderClient::class.java)
        ) { _, method, args -> handler(method, args) } as FusedLocationProviderClient
}
