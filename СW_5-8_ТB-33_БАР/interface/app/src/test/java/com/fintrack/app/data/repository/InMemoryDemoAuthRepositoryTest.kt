package com.fintrack.app.data.repository

import com.fintrack.app.domain.repository.AuthResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlinx.coroutines.runBlocking

class InMemoryDemoAuthRepositoryTest {
    private val repository = InMemoryDemoAuthRepository()

    @Test
    fun registeredUserCanLogInWithNormalizedEmail() = runBlocking {
        assertEquals(
            AuthResult.SUCCESS,
            repository.register("User@example.com", "secure-pass-1".toCharArray())
        )
        assertEquals(
            AuthResult.SUCCESS,
            repository.login(" user@EXAMPLE.com ", "secure-pass-1".toCharArray())
        )
    }

    @Test
    fun rejectsDuplicateEmailAndIncorrectPassword() = runBlocking {
        repository.register("user@example.com", "secure-pass-1".toCharArray())

        assertEquals(
            AuthResult.EMAIL_ALREADY_REGISTERED,
            repository.register(" USER@example.com ", "different-pass".toCharArray())
        )
        assertEquals(
            AuthResult.INVALID_CREDENTIALS,
            repository.login("user@example.com", "wrong-pass".toCharArray())
        )
    }

    @Test
    fun clearsPasswordCharacterArrayAfterRegistration() = runBlocking {
        val password = "secure-pass-1".toCharArray()

        repository.register("user@example.com", password)

        assertArrayEquals(CharArray(password.size), password)
    }
}
