/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Takes the place of the Mac's Keychain (Accounts/Keychain.swift).
 */

package io.github.voxelium.core.accounts

import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.platform.win32.WinCrypt
import io.github.voxelium.core.logging.Logger
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Small secrets (account tokens, the player's own CurseForge key) by name. Never written in plain text. */
interface SecretStore {
    fun get(name: String): String?
    fun put(name: String, value: String)
    fun remove(name: String)

    companion object {
        /**
         * DPAPI-encrypted `config\secrets.bin` on Windows. Elsewhere (working on the UI on a Mac)
         * secrets are kept in memory only, so nothing is written unencrypted.
         */
        fun forThisComputer(configDir: File, osName: String = System.getProperty("os.name") ?: ""): SecretStore =
            if (osName.lowercase().startsWith("windows")) EncryptedFileStore(File(configDir, "secrets.bin"), DpapiProtector)
            else MemorySecretStore()
    }
}

/** Encrypts and decrypts bytes for this computer's user. */
interface SecretProtector {
    fun protect(data: ByteArray): ByteArray
    fun unprotect(data: ByteArray): ByteArray
}

/**
 * Windows Data Protection (DPAPI, `CryptProtectData`): only the same Windows user on the same PC
 * can decrypt, and no password is asked for. Extra entropy ties the data to Voxelium.
 */
object DpapiProtector : SecretProtector {
    private val entropy = "io.github.voxelium.windows/secrets/v1".toByteArray()

    override fun protect(data: ByteArray): ByteArray =
        Crypt32Util.cryptProtectData(data, entropy, WinCrypt.CRYPTPROTECT_UI_FORBIDDEN, "Voxelium", null)

    override fun unprotect(data: ByteArray): ByteArray =
        Crypt32Util.cryptUnprotectData(data, entropy, WinCrypt.CRYPTPROTECT_UI_FORBIDDEN, null)
}

/** Secrets as one encrypted JSON object in [file] (a `VXS1` header, then the protected bytes). */
class EncryptedFileStore(
    val file: File,
    private val protector: SecretProtector,
    private val log: Logger = Logger.shared
) : SecretStore {
    private val lock = Any()

    override fun get(name: String): String? = synchronized(lock) { read()[name] }

    override fun put(name: String, value: String) = synchronized(lock) { write(read() + (name to value)) }

    override fun remove(name: String) = synchronized(lock) {
        val all = read()
        if (name in all) write(all - name)
    }

    private fun read(): Map<String, String> {
        if (!file.isFile) return emptyMap()
        return try {
            val bytes = file.readBytes()
            require(bytes.size > MAGIC.size && bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) { "not a Voxelium secrets file" }
            val plain = protector.unprotect(bytes.copyOfRange(MAGIC.size, bytes.size))
            JSON.decodeFromString(MAP, plain.decodeToString())
        } catch (e: Exception) {
            // Copied from another PC or user, or damaged: it can't be read, so sign in again.
            log.error("secrets", "Can't read ${file.name} (${e.javaClass.simpleName}); signed-in accounts need to sign in again.")
            emptyMap()
        }
    }

    private fun write(all: Map<String, String>) {
        file.parentFile?.mkdirs()
        if (all.isEmpty()) {
            file.delete()
            return
        }
        val sealed = protector.protect(JSON.encodeToString(MAP, all).toByteArray())
        val tmp = File(file.parentFile, ".${file.name}.tmp")
        tmp.writeBytes(MAGIC + sealed)
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private companion object {
        val MAGIC = "VXS1".toByteArray()
        val MAP = MapSerializer(String.serializer(), String.serializer())
        val JSON = Json
    }
}

/** Secrets for this run only. */
class MemorySecretStore : SecretStore {
    private val map = java.util.concurrent.ConcurrentHashMap<String, String>()
    override fun get(name: String): String? = map[name]
    override fun put(name: String, value: String) { map[name] = value }
    override fun remove(name: String) { map.remove(name) }
}
