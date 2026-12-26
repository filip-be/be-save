package io.github.filipbe.besave.banks

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.Certificate
import java.time.Duration
import java.time.Instant
import java.util.Base64
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val STORE = "AndroidKeyStore"
private const val ALIAS = "enable-banking"
private val TOKEN_VALID_FOR = Duration.ofMinutes(5)

/**
 * The key that opens this User's Bank Connections. Android creates it in the phone's secure hardware, which signs with it
 * only while the phone is unlocked and never gives it away.
 */
class BankKey {
    fun sign(content: ByteArray): ByteArray = usingTheKey {
        Signature.getInstance("SHA256withRSA").run {
            val key = store().getKey(ALIAS, null) ?: throw IOException("This phone has no certificate yet")
            initSign(key as PrivateKey)
            update(content)
            sign()
        }
    }

    /** What the User uploads to Enable Banking, so that it knows this phone's signature. Creates the key the first time. */
    fun certificate(): String = usingTheKey {
        if (!store().containsAlias(ALIAS)) createKey()
        store().getCertificate(ALIAS).toPem()
    }

    private fun createKey() {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setKeySize(4096)
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
            .setUnlockedDeviceRequired(true)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, STORE).run {
            initialize(spec)
            generateKeyPair()
        }
    }

    private fun store() = KeyStore.getInstance(STORE).apply { load(null) }

    private fun <T> usingTheKey(use: () -> T): T = try {
        use()
    } catch (e: GeneralSecurityException) {
        throw IOException("The phone cannot use its key", e)
    }
}

private fun Certificate.toPem(): String {
    val content = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(encoded)
    return "-----BEGIN CERTIFICATE-----\n$content\n-----END CERTIFICATE-----\n"
}

/** A JSON Web Token that proves to Enable Banking who asks. */
fun bankToken(applicationId: String, now: Instant, sign: (ByteArray) -> ByteArray): String {
    val header = buildJsonObject {
        put("typ", "JWT")
        put("alg", "RS256")
        put("kid", applicationId)
    }
    val claims = buildJsonObject {
        put("iss", "enablebanking.com")
        put("aud", "api.enablebanking.com")
        put("iat", now.epochSecond)
        put("exp", (now + TOKEN_VALID_FOR).epochSecond)
    }
    val content = "${encode(header.toString().toByteArray())}.${encode(claims.toString().toByteArray())}"
    return "$content.${encode(sign(content.toByteArray()))}"
}

private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
