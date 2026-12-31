package com.portal.calendar

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocketFactory
import javax.security.auth.x500.X500Principal

/**
 * The https address of the phone page. A home network has no certificate authority, so the
 * Portal signs its own and browsers warn once. The key is made here and can't leave the keystore.
 */
object SecureAddress {
    const val PORT = ConfigServer.PORT + 1000
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "phone-page"

    /** Blocking, and slow the first time. */
    fun sockets(): SSLServerSocketFactory {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        if (!store.containsAlias(ALIAS)) makeKey()
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keys.init(store, null)
        return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }.serverSocketFactory
    }

    private fun makeKey() {
        val now = System.currentTimeMillis()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).apply {
            initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                // TLS hashes the data itself, so it needs to sign without a digest too.
                .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                .setCertificateSubject(X500Principal("CN=PortalHub"))
                .setCertificateSerialNumber(BigInteger.valueOf(now))
                .setCertificateNotBefore(Date(now - TimeUnit.DAYS.toMillis(1)))
                .setCertificateNotAfter(Date(now + TimeUnit.DAYS.toMillis(3650)))
                .build())
        }.generateKeyPair()
    }
}
