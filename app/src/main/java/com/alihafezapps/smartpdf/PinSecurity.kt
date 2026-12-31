package com.alihafezapps.smartpdf

import android.content.Context
import android.util.Base64
import androidx.biometric.BiometricManager
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Hardened local Vault PIN + Strong Biometric (Fingerprint/Face) protection:
 * - Salted PBKDF2WithHmacSHA256 (120,000 iterations)
 * - Constant-time verification + exponential lockout against brute force
 * - Supports Arabic-Indic (٠-٩) digits seamlessly
 */
object PinSecurity {
    private const val PREFS = "smartpdf_sec"
    private const val KEY_HASH = "pin_hash"
    private const val KEY_SALT = "pin_salt"
    private const val KEY_FAILS = "pin_fails"
    private const val KEY_LOCK_UNTIL = "pin_lock_until"
    private const val KEY_BIO_ENABLED = "bio_enabled"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    enum class VerifyStatus { OK, WRONG_PIN, LOCKED_OUT }

    fun isValidPinFormat(pin: String): Boolean {
        val norm = SmartPdfEngine.normalizeDigitsOnly(pin)
        return norm.length in 4..6 && norm.all { it.isDigit() }
    }

    fun generateSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val norm = SmartPdfEngine.normalizeDigitsOnly(pin)
        val spec = PBEKeySpec(norm.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun verifyHash(pin: String, salt: ByteArray, expectedHash: ByteArray): Boolean =
        MessageDigest.isEqual(hashPin(pin, salt), expectedHash)

    fun lockoutDurationMs(failedAttempts: Int): Long = when {
        failedAttempts < 5 -> 0L
        failedAttempts == 5 -> 30_000L
        failedAttempts == 6 -> 120_000L
        else -> 300_000L
    }

    fun isPinEnabled(ctx: Context): Boolean {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return !sp.getString(KEY_HASH, null).isNullOrBlank() && !sp.getString(KEY_SALT, null).isNullOrBlank()
    }

    fun setPin(ctx: Context, pin: String): Boolean {
        val norm = SmartPdfEngine.normalizeDigitsOnly(pin)
        if (!isValidPinFormat(norm)) return false
        val salt = generateSalt()
        val hash = hashPin(norm, salt)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt(KEY_FAILS, 0)
            .putLong(KEY_LOCK_UNTIL, 0L)
            .apply()
        return true
    }

    fun clearPin(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_HASH)
            .remove(KEY_SALT)
            .putInt(KEY_FAILS, 0)
            .putLong(KEY_LOCK_UNTIL, 0L)
            .putBoolean(KEY_BIO_ENABLED, false)
            .apply()
    }

    fun canUseStrongBiometric(ctx: Context): Boolean = runCatching {
        BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    fun isBiometricEnabled(ctx: Context): Boolean {
        if (!isPinEnabled(ctx)) return false
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BIO_ENABLED, false)
    }

    fun setBiometricEnabled(ctx: Context, enabled: Boolean) {
        val allow = enabled && isPinEnabled(ctx) && canUseStrongBiometric(ctx)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_BIO_ENABLED, allow)
            .apply()
    }

    fun onBiometricAuthenticated(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_FAILS, 0)
            .putLong(KEY_LOCK_UNTIL, 0L)
            .apply()
    }

    fun remainingLockoutSeconds(ctx: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val until = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LOCK_UNTIL, 0L)
        return ((until - nowMs).coerceAtLeast(0L) + 999L) / 1000L
    }

    fun verifyPin(ctx: Context, pin: String, nowMs: Long = System.currentTimeMillis()): VerifyStatus {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (sp.getLong(KEY_LOCK_UNTIL, 0L) > nowMs) return VerifyStatus.LOCKED_OUT
        val saltB64 = sp.getString(KEY_SALT, null) ?: return VerifyStatus.OK
        val hashB64 = sp.getString(KEY_HASH, null) ?: return VerifyStatus.OK
        val salt = runCatching { Base64.decode(saltB64, Base64.NO_WRAP) }.getOrNull() ?: return VerifyStatus.WRONG_PIN
        val expected = runCatching { Base64.decode(hashB64, Base64.NO_WRAP) }.getOrNull() ?: return VerifyStatus.WRONG_PIN

        val norm = SmartPdfEngine.normalizeDigitsOnly(pin)
        return if (verifyHash(norm, salt, expected)) {
            sp.edit().putInt(KEY_FAILS, 0).putLong(KEY_LOCK_UNTIL, 0L).apply()
            VerifyStatus.OK
        } else {
            val fails = sp.getInt(KEY_FAILS, 0) + 1
            val dur = lockoutDurationMs(fails)
            sp.edit()
                .putInt(KEY_FAILS, fails)
                .putLong(KEY_LOCK_UNTIL, if (dur > 0L) nowMs + dur else 0L)
                .apply()
            if (dur > 0L) VerifyStatus.LOCKED_OUT else VerifyStatus.WRONG_PIN
        }
    }
}
