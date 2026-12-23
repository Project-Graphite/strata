package com.projectgraphite.strata.push

import java.security.GeneralSecurityException
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WebPushTest {
    private val example = PushKeys(
        secret = "q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94", // gitleaks:allow
        p256dh = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4",
        auth = "BTBZMqHH6r4Tts7J_aSIgg", // gitleaks:allow
    )
    private val message = Base64.getUrlDecoder().decode(
        "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN",
    )

    @Test
    fun `the example message of RFC 8291 opens`() {
        assertEquals("When I grow up, I want to be a watermelon", example.open(message).decodeToString())
    }

    @Test
    fun `a changed message is refused`() {
        assertThrows(GeneralSecurityException::class.java) { example.open(message.clone().also { it[it.lastIndex] = (it.last() + 1).toByte() }) }
        assertThrows(GeneralSecurityException::class.java) { example.open("{}".toByteArray()) }
    }

    @Test
    fun `new keys have the sizes the server and browsers use`() {
        repeat(20) {
            val keys = PushKeys.create()
            assertEquals(32, Base64.getUrlDecoder().decode(keys.secret).size)
            assertEquals(16, Base64.getUrlDecoder().decode(keys.auth).size)
            val point = Base64.getUrlDecoder().decode(keys.p256dh)
            assertEquals(65, point.size)
            assertArrayEquals(byteArrayOf(4), point.copyOf(1))
        }
    }
}
