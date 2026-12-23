package com.projectgraphite.strata.push

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable

private const val POINT_BYTES = 65
private const val HEADER_BYTES = 21
private val curve: ECParameterSpec by lazy { AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }.getParameterSpec(ECParameterSpec::class.java) }

@Serializable
class PushKeys(val secret: String, val p256dh: String, val auth: String) {
    fun open(message: ByteArray): ByteArray {
        if (message.size <= HEADER_BYTES || message[HEADER_BYTES - 1].toInt() != POINT_BYTES) throw GeneralSecurityException("Not an aes128gcm push message")
        val sender = message.copyOfRange(HEADER_BYTES, HEADER_BYTES + POINT_BYTES)
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(KeyFactory.getInstance("EC").generatePrivate(ECPrivateKeySpec(BigInteger(1, bytes(secret)), curve)))
            doPhase(publicKey(sender), true)
            generateSecret()
        }
        val material = derive(bytes(auth), shared, "WebPush: info\u0000".toByteArray() + bytes(p256dh) + sender, 32)
        val salt = message.copyOf(16)
        val padded = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(derive(salt, material, "Content-Encoding: aes128gcm\u0000".toByteArray(), 16), "AES"),
                GCMParameterSpec(128, derive(salt, material, "Content-Encoding: nonce\u0000".toByteArray(), 12)),
            )
            doFinal(message, HEADER_BYTES + POINT_BYTES, message.size - HEADER_BYTES - POINT_BYTES)
        }
        return padded.copyOf(padded.indexOfLast { it.toInt() != 0 }.coerceAtLeast(0))
    }

    companion object {
        fun create(): PushKeys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair().let { pair ->
            PushKeys(
                text(fixed((pair.private as ECPrivateKey).s)),
                text((pair.public as ECPublicKey).w.let { byteArrayOf(4) + fixed(it.affineX) + fixed(it.affineY) }),
                text(ByteArray(16).also(SecureRandom()::nextBytes)),
            )
        }

        private fun text(value: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(value)

        private fun bytes(value: String) = Base64.getUrlDecoder().decode(value)

        private fun fixed(number: BigInteger) = number.toByteArray().let { ByteArray((32 - it.size).coerceAtLeast(0)) + it.takeLast(32) }

        private fun publicKey(point: ByteArray) = KeyFactory.getInstance("EC").generatePublic(
            ECPublicKeySpec(ECPoint(BigInteger(1, point.copyOfRange(1, 33)), BigInteger(1, point.copyOfRange(33, POINT_BYTES))), curve),
        )

        private fun derive(salt: ByteArray, input: ByteArray, info: ByteArray, size: Int): ByteArray = seal(seal(salt, input), info + 1).copyOf(size)

        private fun seal(key: ByteArray, value: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(value)
        }
    }
}
