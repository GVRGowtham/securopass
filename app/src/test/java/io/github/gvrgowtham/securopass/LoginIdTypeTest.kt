package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.data.model.LoginIdType
import io.github.gvrgowtham.securopass.data.model.VaultSecretPayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class LoginIdTypeTest {

    @Test
    fun inferFromValue_detectsEmailPhoneAndUsername() {
        assertEquals(LoginIdType.EMAIL, LoginIdType.inferFromValue("alice@gmail.com"))
        assertEquals(LoginIdType.PHONE, LoginIdType.inferFromValue("+91 98765 43210"))
        assertEquals(LoginIdType.PHONE, LoginIdType.inferFromValue("9876543210"))
        assertEquals(LoginIdType.USERNAME, LoginIdType.inferFromValue("gvrgowtham"))
        assertEquals(LoginIdType.EMAIL, LoginIdType.inferFromValue(""))
    }

    @Test
    fun legacySecretPayloadWithoutLoginIdType_decodesCleanly() {
        val legacyJson = """{"username":"+919876543210","password":"secret","url":"","notes":""}"""
        val json = Json { ignoreUnknownKeys = true }
        val payload = json.decodeFromString<VaultSecretPayload>(legacyJson)

        assertEquals("+919876543210", payload.username)
        assertEquals("", payload.loginIdType)
        assertEquals(
            LoginIdType.PHONE,
            LoginIdType.fromNameOrNull(payload.loginIdType) ?: LoginIdType.inferFromValue(payload.username)
        )
    }
}
