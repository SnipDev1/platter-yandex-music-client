package com.platter.music.platform

import com.sun.jna.platform.win32.Crypt32Util
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantReadWriteLock
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.read
import kotlin.concurrent.write

@Serializable
private data class KeyValueSnapshot(
    val strings: Map<String, String> = emptyMap(),
    val booleans: Map<String, Boolean> = emptyMap(),
    val longs: Map<String, Long> = emptyMap(),
    val stringSets: Map<String, List<String>> = emptyMap(),
)

class DesktopKeyValueStore(
    private val file: File,
    private val debounceMs: Long = 0L,
) : KeyValueStore {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = false
    }
    private val lock = ReentrantReadWriteLock()
    private var snapshot: KeyValueSnapshot = loadFromDisk()
    private var dirty: Boolean = false
    private var pendingFlush: ScheduledFuture<*>? = null
    private val flushExecutor by lazy {
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "platter-kv-flush").apply { isDaemon = true }
        }
    }

    private fun loadFromDisk(): KeyValueSnapshot {
        if (!file.isFile) return KeyValueSnapshot()
        return runCatching {
            json.decodeFromString<KeyValueSnapshot>(file.readText(Charsets.UTF_8))
        }.getOrDefault(KeyValueSnapshot())
    }

    private fun writeSnapshotToDisk(next: KeyValueSnapshot) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(next), Charsets.UTF_8)
        runCatching {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }.onFailure {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun persistLocked(next: KeyValueSnapshot) {
        if (next == snapshot) return
        snapshot = next
        if (debounceMs <= 0L) {
            dirty = false
            writeSnapshotToDisk(next)
            return
        }
        dirty = true
        pendingFlush?.cancel(false)
        pendingFlush = flushExecutor.schedule({ flushSync() }, debounceMs, TimeUnit.MILLISECONDS)
    }

    fun flushSync() = lock.write {
        pendingFlush?.cancel(false)
        pendingFlush = null
        if (!dirty) return@write
        dirty = false
        runCatching { writeSnapshotToDisk(snapshot) }
    }

    override fun getString(key: String, defaultValue: String?): String? = lock.read {
        snapshot.strings[key] ?: defaultValue
    }

    override fun putString(key: String, value: String) = lock.write {
        if (snapshot.strings[key] == value) return@write
        val next = snapshot.strings.toMutableMap()
        next[key] = value
        persistLocked(snapshot.copy(strings = next))
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = lock.read {
        snapshot.booleans[key] ?: defaultValue
    }

    override fun putBoolean(key: String, value: Boolean) = lock.write {
        if (snapshot.booleans[key] == value) return@write
        val next = snapshot.booleans.toMutableMap()
        next[key] = value
        persistLocked(snapshot.copy(booleans = next))
    }

    override fun getLong(key: String, defaultValue: Long): Long = lock.read {
        snapshot.longs[key] ?: defaultValue
    }

    override fun putLong(key: String, value: Long) = lock.write {
        if (snapshot.longs[key] == value) return@write
        val next = snapshot.longs.toMutableMap()
        next[key] = value
        persistLocked(snapshot.copy(longs = next))
    }

    override fun getStringSet(key: String, defaultValue: Set<String>): Set<String> = lock.read {
        snapshot.stringSets[key]?.toSet() ?: defaultValue
    }

    override fun putStringSet(key: String, value: Set<String>) = lock.write {
        val nextList = value.toList()
        if (snapshot.stringSets[key] == nextList) return@write
        val next = snapshot.stringSets.toMutableMap()
        next[key] = nextList
        persistLocked(snapshot.copy(stringSets = next))
    }

    override fun remove(key: String) = lock.write {
        if (
            key !in snapshot.strings &&
            key !in snapshot.booleans &&
            key !in snapshot.longs &&
            key !in snapshot.stringSets
        ) {
            return@write
        }
        persistLocked(
            snapshot.copy(
                strings = snapshot.strings - key,
                booleans = snapshot.booleans - key,
                longs = snapshot.longs - key,
                stringSets = snapshot.stringSets - key,
            )
        )
    }
}

@Serializable
private data class SecretPayload(
    val token: String? = null,
    val scToken: String? = null,
    val statsUid: Long? = null,
    val statsJwt: String? = null,
    val statsExpiresAtMs: Long = 0L,
)

class DesktopSecureTokenStore(
    private val configDir: File,
    private val allowOsKeyring: Boolean = true,
) : SecureTokenStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = ReentrantReadWriteLock()
    private val secretFile = File(configDir, "credentials.sec")
    private val keyFile = File(configDir, ".platter.key")

    @Volatile
    private var cached: SecretPayload? = null

    override fun saveToken(token: String) {
        updatePayload { it.copy(token = token) }
    }

    override fun getToken(): String? = readPayload().token

    override fun hasStoredToken(): Boolean = cached?.let { !it.token.isNullOrBlank() } ?: !getToken().isNullOrBlank()

    override fun clearToken() {
        updatePayload { it.copy(token = null, statsUid = null, statsJwt = null) }
    }

    override fun saveSoundCloudToken(token: String) {
        val trimmed = token.trim()
        require(trimmed.isNotEmpty()) { "SoundCloud token cannot be empty" }
        updatePayload { it.copy(scToken = trimmed) }
    }

    override fun getSoundCloudToken(): String? = readPayload().scToken

    override fun hasSoundCloudToken(): Boolean =
        cached?.let { !it.scToken.isNullOrBlank() } ?: !getSoundCloudToken().isNullOrBlank()

    override fun clearSoundCloudToken() {
        updatePayload { it.copy(scToken = null) }
    }

    override fun saveStatsSession(uid: Long, jwt: String) {
        saveStatsSession(uid, jwt, 0L)
    }

    override fun saveStatsSession(uid: Long, jwt: String, expiresAtMs: Long) {
        updatePayload { it.copy(statsUid = uid, statsJwt = jwt, statsExpiresAtMs = expiresAtMs) }
    }

    override fun getStatsJwt(expectedUid: Long): String? {
        val payload = readPayload()
        return if (payload.statsUid == expectedUid) payload.statsJwt else null
    }

    override fun getStatsJwtExpiresAtMs(expectedUid: Long): Long {
        val payload = readPayload()
        return if (payload.statsUid == expectedUid) payload.statsExpiresAtMs else 0L
    }

    override fun clearStatsSession() {
        updatePayload { it.copy(statsUid = null, statsJwt = null, statsExpiresAtMs = 0L) }
    }

    private fun readPayload(): SecretPayload {
        cached?.let { return it }
        return lock.read {
            cached?.let { return@read it }
            val loaded = loadFromOsKeyring() ?: loadFromSealedFile() ?: SecretPayload()
            cached = loaded
            loaded
        }
    }

    private fun updatePayload(transform: (SecretPayload) -> SecretPayload) = lock.write {
        val current = readPayload()
        val next = transform(current)
        cached = next
        if (next == SecretPayload()) {
            clearOsKeyring()
            runCatching { secretFile.delete() }
            return@write
        }
        val raw = json.encodeToString(next)
        if (!saveToOsKeyring(raw)) {
            saveToSealedFile(raw)
        } else {
            // Keep encrypted local backup disabled when OS keyring succeeds to avoid duplicate plain copies,
            // or overwrite sealed file too? Clearing old sealed file prevents stale token resurrection.
            runCatching { secretFile.delete() }
        }
    }

    private fun saveToOsKeyring(rawJson: String): Boolean {
        if (!allowOsKeyring || !DesktopOs.isLinux) return false
        if (System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrBlank()) return false
        var proc: Process? = null
        return runCatching {
            val encoded = Base64.getEncoder().encodeToString(rawJson.toByteArray(Charsets.UTF_8))
            val started = ProcessBuilder(
                "secret-tool", "store",
                "--label=Platter Yandex Music Credentials",
                "application", "com.platter.music",
                "account", "default",
            )
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            proc = started
            started.outputStream.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
            if (!started.waitFor(2, TimeUnit.SECONDS)) {
                started.destroyForcibly()
                return false
            }
            started.exitValue() == 0
        }.getOrDefault(false).also {
            proc?.let { p ->
                runCatching { p.inputStream.close() }
                runCatching { p.errorStream.close() }
                if (p.isAlive) p.destroyForcibly()
            }
        }
    }

    private fun loadFromOsKeyring(): SecretPayload? {
        if (!allowOsKeyring || !DesktopOs.isLinux) return null
        if (System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrBlank()) return null
        var proc: Process? = null
        return runCatching {
            val started = ProcessBuilder(
                "secret-tool", "lookup",
                "application", "com.platter.music",
                "account", "default",
            )
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            proc = started
            if (!started.waitFor(2, TimeUnit.SECONDS)) {
                started.destroyForcibly()
                return null
            }
            if (started.exitValue() != 0) return null
            val encoded = started.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().trim() }
            if (encoded.isBlank()) return null
            val raw = String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
            json.decodeFromString<SecretPayload>(raw)
        }.getOrNull().also {
            proc?.let { p ->
                runCatching { p.outputStream.close() }
                runCatching { p.inputStream.close() }
                runCatching { p.errorStream.close() }
                if (p.isAlive) p.destroyForcibly()
            }
        }
    }

    private fun clearOsKeyring() {
        if (!allowOsKeyring || !DesktopOs.isLinux) return
        if (System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrBlank()) return
        var proc: Process? = null
        runCatching {
            val started = ProcessBuilder(
                "secret-tool", "clear",
                "application", "com.platter.music",
                "account", "default",
            )
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            proc = started
            if (!started.waitFor(2, TimeUnit.SECONDS)) {
                started.destroyForcibly()
            }
        }
        proc?.let { p ->
            runCatching { p.outputStream.close() }
            runCatching { p.inputStream.close() }
            runCatching { p.errorStream.close() }
            if (p.isAlive) p.destroyForcibly()
        }
    }

    private fun saveToSealedFile(rawJson: String) {
        configDir.mkdirs()
        val plain = rawJson.toByteArray(Charsets.UTF_8)
        val encrypted = if (DesktopOs.isWindows) {
            Crypt32Util.cryptProtectData(plain)
        } else {
            aesGcmEncrypt(plain)
        }
        writeOwnerOnlyBytes(secretFile, encrypted)
    }

    private fun loadFromSealedFile(): SecretPayload? {
        if (!secretFile.isFile) return null
        return runCatching {
            val bytes = secretFile.readBytes()
            val plain = if (DesktopOs.isWindows) {
                Crypt32Util.cryptUnprotectData(bytes)
            } else {
                aesGcmDecrypt(bytes)
            }
            json.decodeFromString<SecretPayload>(String(plain, Charsets.UTF_8))
        }.getOrNull()
    }

    private fun getOrCreateLocalKey(): SecretKeySpec {
        if (keyFile.isFile) {
            val bytes = runCatching { keyFile.readBytes() }.getOrNull()
            if (bytes != null && bytes.size == 32) {
                restrictOwnerOnly(keyFile)
                return SecretKeySpec(bytes, "AES")
            }
        }
        configDir.mkdirs()
        val gen = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = gen.generateKey().encoded
        writeOwnerOnlyBytes(keyFile, key)
        return SecretKeySpec(key, "AES")
    }

    private fun writeOwnerOnlyBytes(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching { tmp.delete() }
        if (!DesktopOs.isWindows) {
            Files.createFile(
                tmp.toPath(),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
            )
        }
        Files.write(tmp.toPath(), bytes)
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun aesGcmEncrypt(plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateLocalKey(), GCMParameterSpec(128, iv))
        val sealed = cipher.doFinal(plain)
        return iv + sealed
    }

    private fun aesGcmDecrypt(blob: ByteArray): ByteArray {
        require(blob.size > 12) { "Corrupt credential store" }
        val iv = blob.copyOfRange(0, 12)
        val body = blob.copyOfRange(12, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateLocalKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(body)
    }

    private fun restrictOwnerOnly(target: File) {
        if (DesktopOs.isWindows) return
        runCatching {
            Files.setPosixFilePermissions(target.toPath(), PosixFilePermissions.fromString("rw-------"))
        }
    }
}
