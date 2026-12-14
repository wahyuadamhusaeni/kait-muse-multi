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

    val hasPin: Boolean get() = prefs.contains("pin_hash")

    fun setPin(pin: String?) {
        if (pin.isNullOrEmpty()) {
            prefs.edit().remove("pin_hash").remove("pin_salt").apply()
            return
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("pin_salt", salt.toHex())
            .putString("pin_hash", hashPin(pin, salt))
            .apply()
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
