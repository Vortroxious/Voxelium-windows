/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.core.accounts

import io.github.voxelium.core.TempDir
import io.github.voxelium.core.logging.Logger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class SecretStoreTests {
    /** Stands in for DPAPI off Windows: reverses and flips the bytes. */
    private object FakeProtector : SecretProtector {
        override fun protect(data: ByteArray) = data.reversedArray().map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun unprotect(data: ByteArray) = data.map { (it.toInt() xor 0x5A).toByte() }.toByteArray().reversedArray()
    }

    private val account = MicrosoftAccount(
        username = "Steve", uuid = "0123456789abcdef0123456789abcdef", xuid = "2535400000000000",
        minecraftAccessToken = "mc-token-SECRET", minecraftTokenExpiry = Instant.ofEpochSecond(1_900_000_000),
        microsoftRefreshToken = "refresh-SECRET", clientId = null
    )

    @Test
    fun secretsAreNeverWrittenInPlainText() {
        TempDir().use { tmp ->
            val file = File(tmp.dir, "config/secrets.bin")
            val store = EncryptedFileStore(file, FakeProtector, Logger())
            AccountStore(store).save(account)
            store.put("curseforge.userKey", "cf-SECRET")
            val raw = file.readBytes().decodeToString()
            assertFalse(raw.contains("SECRET"))
            assertTrue(raw.startsWith("VXS1"))
            // A new store reads it back.
            val again = AccountStore(EncryptedFileStore(file, FakeProtector, Logger()))
            assertEquals(account, again.load())
            assertEquals("cf-SECRET", EncryptedFileStore(file, FakeProtector, Logger()).get("curseforge.userKey"))
        }
    }

    @Test
    fun removingTheLastSecretDeletesTheFile() {
        TempDir().use { tmp ->
            val file = File(tmp.dir, "secrets.bin")
            val store = EncryptedFileStore(file, FakeProtector, Logger())
            store.put("a", "1")
            store.remove("a")
            assertFalse(file.exists())
            assertNull(store.get("a"))
        }
    }

    @Test
    fun unreadableFileMeansSignedOut() {
        TempDir().use { tmp ->
            val file = File(tmp.dir, "secrets.bin")
            file.writeText("VXS1 garbage from another PC")
            val log = Logger()
            assertNull(AccountStore(EncryptedFileStore(file, FakeProtector, log)).load())
            assertTrue(log.snapshot.any { it.category == "secrets" })
        }
    }

    @Test
    fun accountJsonRoundTripsWithClientId() {
        val withId = account.copy(clientId = "my-azure-app")
        assertEquals(withId, AccountStore.decode(AccountStore.encode(withId)))
        assertNull(AccountStore.decode("{}"))
    }

    @Test
    fun offWindowsSecretsStayInMemory() {
        TempDir().use { tmp ->
            val store = SecretStore.forThisComputer(tmp.dir, osName = "Mac OS X")
            store.put("a", "1")
            assertEquals("1", store.get("a"))
            assertTrue(tmp.dir.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun dpapiRoundTripOnWindows() {
        assumeTrue(System.getProperty("os.name").lowercase().startsWith("windows"))
        val sealed = DpapiProtector.protect("hello".toByteArray())
        assertFalse(sealed.decodeToString().contains("hello"))
        assertEquals("hello", DpapiProtector.unprotect(sealed).decodeToString())
    }
}
