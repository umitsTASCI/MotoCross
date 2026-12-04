package com.oemcluster.pro.runtime

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Kontrol merkezi kilidi (PIN).
 *
 * **Ne korur, ne korumaz.** Bu kilit, eline telefonu alan birinin kadranı
 * bozmasını, garajı silmesini veya ayarları değiştirmesini engeller. Veriyi
 * şifrelemez: kök erişimi veya `adb shell pm clear` olan biri zaten uygulama
 * verisini silebilir. Bu yüzden "şifreli kasa" değil, "direksiyon kilidi"
 * olarak tasarlandı — sürüş sırasında kadran açık kalır, ayarlar PIN ister.
 *
 * **Neden ayrı dosya?** Kilit durumu araç belgesinde (`cluster_document`)
 * tutulsaydı [com.oemcluster.pro.data.PREFERENCES_SCHEMA_VERSION] artardı,
 * yedek dosyasına sızardı ve kullanıcı verisiyle birlikte başka bir sürüme
 * taşınırdı. `motocross_lock_v1` bu yüzden `res/xml/backup_rules.xml` ve
 * `res/xml/data_extraction_rules.xml` içinde yedekten dışlanır.
 *
 * **PIN nasıl saklanır?** Düz metin değil: 16 baytlık rastgele tuz + PBKDF2
 * (HMAC-SHA256, [ITERATIONS] tur). Tuz ve tur sayısı dosyada tutulur; ileride
 * tur sayısı artırılırsa eski PIN'ler doğrulanmaya devam eder.
 *
 * **Kurtarma.** "PIN'i unuttum" veriyi silmez: cihazın kendi ekran kilidi
 * (desen/PIN/parmak izi) doğrulanırsa kilit kaldırılır. Cihazda ekran kilidi
 * yoksa uygulama bir kurtarma yolu uydurmaz; kullanıcıyı Android ayarlarından
 * veri temizlemeye yönlendirir — sahte bir "sıfırla" düğmesi kilidi anlamsız
 * kılardı.
 */
class AppLock private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    /** Kilit kurulu mu. Kapalıyken [unlocked] her zaman `true`. */
    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, false))
        private set

    /** Bu oturumda kontrol merkezi açık mı. Uygulama arka plana inince kapanır. */
    var unlocked by mutableStateOf(!enabled)
        private set

    /** Üst üste yanlış deneme sayısı (başarılı girişte sıfırlanır). */
    var failedAttempts by mutableIntStateOf(prefs.getInt(KEY_FAILED, 0))
        private set

    /** Bekleme süresinin bittiği an (`SystemClock.elapsedRealtime`); 0 = bekleme yok. */
    private var lockoutUntil by mutableLongStateOf(prefs.getLong(KEY_LOCKOUT_UNTIL, 0L))

    /** PIN biçimi: 4–8 hane, yalnızca rakam. */
    fun isValidPin(pin: String): Boolean = AppLockPolicy.isValidPin(pin)

    /** Yeni PIN yazar; kilit etkinleşir ve bu oturum açık kalır. */
    fun setPin(pin: String) {
        // Biçim kontrolü çağıranda da var; buradaki kapı, yanlış bir çağrının
        // kilit dosyasını yarım yazmasını engeller (require ile çökmek yerine).
        if (!isValidPin(pin)) return
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        prefs.edit {
            putBoolean(KEY_ENABLED, true)
            putString(KEY_SALT, salt.toHex())
            putString(KEY_HASH, hash(pin, salt, ITERATIONS).toHex())
            putInt(KEY_ITERATIONS, ITERATIONS)
            putInt(KEY_FAILED, 0)
            putLong(KEY_LOCKOUT_UNTIL, 0L)
        }
        failedAttempts = 0
        lockoutUntil = 0L
        enabled = true
        unlocked = true
    }

    /** Kilit kaldırılır ve saklanan tuz/hash silinir. PIN sormaz; çağıran doğrular. */
    fun disable() {
        prefs.edit { clear() }
        failedAttempts = 0
        lockoutUntil = 0L
        enabled = false
        unlocked = true
    }

    /**
     * PIN'i doğrular ve deneme sayacını işler.
     *
     * Bekleme süresi dolmadan yapılan denemeler hash'e hiç gitmez; böylece
     * kaba kuvvet denemesi bekleme cezasını atlayamaz.
     */
    fun verify(pin: String): Boolean {
        if (!enabled) return true
        if (!isValidPin(pin)) return false
        if (remainingLockoutMs() > 0L) return false
        // Bozuk bir kilit dosyası (tek sayıda hex, sıfır tur) çökme değil "hayır"
        // üretmeli: kilit açılmaz, uygulama ayakta kalır.
        val matches = runCatching {
            val salt = prefs.getString(KEY_SALT, null)?.hexToBytes() ?: return false
            val expected = prefs.getString(KEY_HASH, null)?.hexToBytes() ?: return false
            // Tur sayısı dosyadan gelir: ileride artırılan bir sabit eski
            // PIN'leri doğrulamaya devam etsin. Ama dosyayı yazabilen biri
            // `iterations = 1` yazarak hash'i ucuzlatabilir ya da milyarlarca
            // turla cihazı kilitleyebilir. Aralık dışı değer "bozuk kayıt"
            // sayılır ve doğrulama reddedilir (fail closed).
            val rounds = AppLockPolicy.sanitizeIterations(prefs.getInt(KEY_ITERATIONS, ITERATIONS))
                ?: return false
            val actual = hash(pin, salt, rounds)
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
        if (matches) {
            prefs.edit {
                putInt(KEY_FAILED, 0)
                putLong(KEY_LOCKOUT_UNTIL, 0L)
            }
            failedAttempts = 0
            lockoutUntil = 0L
            unlocked = true
            return true
        }
        val attempts = (failedAttempts + 1).coerceAtMost(MAX_TRACKED_ATTEMPTS)
        val waitMs = lockoutFor(attempts)
        val until = if (waitMs > 0L) android.os.SystemClock.elapsedRealtime() + waitMs else 0L
        prefs.edit {
            putInt(KEY_FAILED, attempts)
            putLong(KEY_LOCKOUT_UNTIL, until)
        }
        failedAttempts = attempts
        lockoutUntil = until
        return false
    }

    /** Kontrol merkezini yeniden kilitler (uygulama arka plana inince). */
    fun relock() {
        if (enabled) unlocked = false
    }

    /**
     * Bekleme süresinden kalan milisaniye; 0 = serbest.
     *
     * Süre duvar saatiyle değil `elapsedRealtime` ile ölçülür: kullanıcı saati
     * ileri alarak cezayı atlayamaz. Karşılığı, cihaz yeniden başlatılırsa
     * beklemenin sıfırlanması — ceza omuz üstünden bakanı caydırmak içindir,
     * adli inceleme için değil. Yeniden başlatmadan kalan eski bir son tarih,
     * cezanın üst sınırından uzun görünürse [AppLockPolicy.remainingFrom]
     * onu bozuk kayıt sayar.
     */
    fun remainingLockoutMs(): Long =
        AppLockPolicy.remainingFrom(lockoutUntil - android.os.SystemClock.elapsedRealtime())

    /** Cihaz kimliği doğrulandıktan sonraki kurtarma: kilit kaldırılır, veri kalır. */
    fun resetForRecovery() = disable()

    private fun hash(pin: String, salt: ByteArray, rounds: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, rounds, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Kaçıncı yanlış denemeden sonra ne kadar beklenecek.
     *
     * 5. denemede 30 sn, 10. denemede 5 dk, 15. denemede 15 dk. Sayaç 15'te
     * durur; bekleme her yeni denemede tazelenir.
     */
    private fun lockoutFor(attempts: Int): Long = AppLockPolicy.lockoutFor(attempts)

    companion object {
        /** Araç belgesinden ayrı dosya; yedek kurallarında dışlanır. */
        const val PREFS_FILE = "motocross_lock_v1"

        const val PIN_MIN = AppLockPolicy.PIN_MIN
        const val PIN_MAX = AppLockPolicy.PIN_MAX
        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256

        /** PBKDF2 tur sayısı: orta seviye bir telefonda ~80 ms. */
        const val ITERATIONS = 120_000

        private const val MAX_TRACKED_ATTEMPTS = 15

        private const val KEY_ENABLED = "enabled"
        private const val KEY_SALT = "salt"
        private const val KEY_HASH = "hash"
        private const val KEY_ITERATIONS = "iterations"
        private const val KEY_FAILED = "failed"
        private const val KEY_LOCKOUT_UNTIL = "lockoutUntil"

        @Volatile
        private var singleton: AppLock? = null

        /** Aynı süreçte tek örnek: MainActivity `onStop` da aynı nesneyi kilitler. */
        fun get(context: Context): AppLock =
            singleton ?: synchronized(this) {
                singleton ?: AppLock(context.applicationContext).also { singleton = it }
            }
    }
}

/** Kilit nesnesini hatırla; tekil örnek olduğu için tekrar oluşturulmaz. */
@Composable
fun rememberAppLock(): AppLock {
    val context = LocalContext.current
    return remember(context) { AppLock.get(context) }
}

/**
 * Kilidin cihazdan bağımsız kuralları — JVM testinde doğrulanabilen tek parça.
 *
 * Hash ve dosya erişimi Android'e bağlı; ama "PIN kaç hane olmalı", "kaçıncı
 * denemede ne kadar beklenecek" ve "kalan süre nasıl yazılır" soruları saf
 * fonksiyonlardır. Kurallar burada tutulur ki [AppLock] ile UI aynı sayıları
 * kullansın ve test ikisini birden kilitlesin.
 */
internal object AppLockPolicy {

    const val PIN_MIN = 4
    const val PIN_MAX = 8

    /**
     * Kabul edilen PBKDF2 tur aralığı.
     *
     * Alt sınır, hash'i ucuzlatan bir kurcalamayı; üst sınır ise doğrulamayı
     * dakikalarca sürükleyen bir dosya değerini reddeder. [MAX_ITERATIONS]
     * orta seviye bir telefonda ~0,7 sn'ye denk gelir — kullanıcı için fark
     * edilir ama kabul edilebilir; üstü artık kurcalamadır.
     */
    const val MIN_ITERATIONS = 10_000
    const val MAX_ITERATIONS = 1_000_000

    /** Aralık dışı tur sayısı `null` döner; çağıran doğrulamayı reddetmeli. */
    fun sanitizeIterations(raw: Int): Int? =
        raw.takeIf { it in MIN_ITERATIONS..MAX_ITERATIONS }

    /** En uzun ceza: 15 dakika. Daha uzun bir "kalan süre" bozuk kayıttır. */
    const val MAX_LOCKOUT_MS = 15 * 60_000L

    fun isValidPin(pin: String): Boolean =
        pin.length in PIN_MIN..PIN_MAX && pin.all { it.isDigit() }

    /** 5 → 30 sn, 10 → 5 dk, 15+ → 15 dk. */
    fun lockoutFor(attempts: Int): Long = when {
        attempts >= 15 -> MAX_LOCKOUT_MS
        attempts >= 10 -> 5 * 60_000L
        attempts >= 5 -> 30_000L
        else -> 0L
    }

    /**
     * Ham farkı geçerli bir kalan süreye çevirir.
     *
     * `elapsedRealtime` cihaz yeniden başlatılınca sıfırlandığı için, önceki
     * oturumdan kalan bir son tarih saatlerce ileride görünebilir. Ceza en
     * fazla [MAX_LOCKOUT_MS] olabilir; fazlası sıfır sayılır.
     */
    fun remainingFrom(rawMs: Long): Long =
        if (rawMs in 1..MAX_LOCKOUT_MS) rawMs else 0L

    /** Kalan süre, dil bağımsız `mm:ss`. */
    fun formatLockout(ms: Long): String {
        val total = ((ms + 999) / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(total / 60, total % 60)
    }
}

private fun ByteArray.toHex(): String =
    joinToString("") { "%02x".format(it) }

private fun String.hexToBytes(): ByteArray =
    ByteArray(length / 2) { index ->
        substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
