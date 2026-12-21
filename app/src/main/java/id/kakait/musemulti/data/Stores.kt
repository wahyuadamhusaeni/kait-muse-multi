package id.kakait.musemulti.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import java.security.MessageDigest
import java.security.SecureRandom

/** Penyimpanan daftar profil di SharedPreferences sebagai JSON. */
class AccountStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("kait_accounts", Context.MODE_PRIVATE)

    fun load(): List<AccountProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { AccountProfile.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun save(profiles: List<AccountProfile>) {
        val arr = JSONArray()
        profiles.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    private companion object { const val KEY_PROFILES = "profiles_json" }
}

/** Pengaturan aplikasi: kunci PIN, biometrik, notifikasi. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("kait_settings", Context.MODE_PRIVATE)

    var biometricEnabled: Boolean
        get() = prefs.getBoolean("biometric", false)
        set(v) = prefs.edit().putBoolean("biometric", v).apply()

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean("notifications", true)
        set(v) = prefs.edit().putBoolean("notifications", v).apply()

    /** SYSTEM, LIGHT, atau DARK. Disimpan sebagai string supaya mudah dibaca. */
    var themeMode: String
        get() = prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM"
        set(v) = prefs.edit().putString("theme_mode", v).apply()

    /** Nama profil WebView yang gagal dihapus dan perlu dicoba lagi. */
    var pendingProfileDeletes: Set<String>
        get() = prefs.getStringSet("pending_profile_deletes", emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet("pending_profile_deletes", v).apply()

    val hasPin: Boolean get() = prefs.contains("pin_hash")
    val hasRecoveryCode: Boolean get() = prefs.contains("recovery_hash")

    /**
     * Atur atau matikan PIN. Saat PIN dipasang, kode pemulihan baru
     * dibuat dan dikembalikan untuk ditampilkan SEKALI ke pengguna.
     * Yang disimpan hanya hash-nya. Null bila PIN dimatikan.
     */
    fun setPin(pin: String?): String? {
        if (pin.isNullOrEmpty()) {
            prefs.edit()
                .remove("pin_hash").remove("pin_salt")
                .remove("recovery_hash").remove("recovery_salt")
                .apply()
            return null
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("pin_salt", salt.toHex())
            .putString("pin_hash", hashPin(pin, salt))
            .apply()
        return generateRecoveryCode()
    }

    /** Buat kode pemulihan baru, menggantikan yang lama. Ditampilkan sekali. */
    fun generateRecoveryCode(): String {
        val code = RecoveryCode.generate()
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("recovery_salt", salt.toHex())
            .putString("recovery_hash", hashPin(RecoveryCode.normalize(code), salt))
            .apply()
        return code
    }

    fun verifyRecoveryCode(code: String): Boolean {
        val saltHex = prefs.getString("recovery_salt", null) ?: return false
        val expected = prefs.getString("recovery_hash", null) ?: return false
        val actual = hashPin(RecoveryCode.normalize(code), saltHex.fromHex())
        return MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray())
    }

    /**
     * Reset PIN memakai kode pemulihan, tanpa menghapus sesi akun.
     * Mengembalikan kode pemulihan BARU untuk ditampilkan sekali,
     * atau null bila kode salah. Kode lama hangus setelah dipakai.
     */
    fun resetPinWithRecovery(code: String, newPin: String): String? {
        if (!verifyRecoveryCode(code)) return null
        return setPin(newPin)
    }

    fun verifyPin(pin: String): Boolean {
        val saltHex = prefs.getString("pin_salt", null) ?: return false
        val expected = prefs.getString("pin_hash", null) ?: return false
        val actual = hashPin(pin, saltHex.fromHex())
        return MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray())
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        var digest = salt + pin.toByteArray(Charsets.UTF_8)
        val md = MessageDigest.getInstance("SHA-256")
        repeat(10_000) { digest = md.digest(digest) }
        return digest.toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    private fun String.fromHex(): ByteArray =
        chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

/**
 * Kode pemulihan PIN, format XXXX-XXXX-XXXX dari alfabet tanpa
 * karakter membingungkan. Logika murni supaya bisa diuji unit test.
 */
object RecoveryCode {
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    fun generate(random: SecureRandom = SecureRandom()): String {
        val raw = buildString {
            repeat(12) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        }
        return format(raw)
    }

    fun format(raw: String): String =
        normalize(raw).chunked(4).joinToString("-")

    /** Samakan masukan pengguna: huruf besar, tanpa spasi dan tanda hubung. */
    fun normalize(code: String): String =
        code.uppercase().filter { it.isLetterOrDigit() }
}
