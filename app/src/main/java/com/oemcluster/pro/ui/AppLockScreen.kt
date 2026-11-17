package com.oemcluster.pro.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.i18n.StringKey
import com.oemcluster.pro.runtime.AppLock
import com.oemcluster.pro.runtime.AppLockPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Kontrol merkezini açmadan önce çizilen PIN kapısı.
 *
 * Kadran **kapanmaz**: kilit yalnızca kontrol merkezini (garaj, ayarlar,
 * sayaç sıfırlama) korur. Sürüş sırasında hız/RPM görünmeye devam eder; bu
 * yüzden kilit ekranı ayrı bir uygulama kilidi değil, kontrol merkezinin
 * yerine geçen bir paneldir.
 *
 * Kurtarma veri silmez: cihazın kendi ekran kilidi doğrulanırsa kilit kalkar.
 * Cihazda ekran kilidi yoksa uygulama sahte bir "sıfırla" düğmesi sunmaz,
 * kullanıcıyı Android ayarlarından veri temizlemeye yönlendirir.
 */
@Composable
fun AppLockScreen(
    language: AppLanguage,
    lock: AppLock,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var remainingMs by remember { mutableLongStateOf(lock.remainingLockoutMs()) }

    // Bekleme süresi dolana kadar sayacı canlı tut. Süre bitince sayaç kendiliğinden
    // kaybolur; "yanlış PIN" satırı kalır, böylece ekranda 00:00 donup kalmaz.
    LaunchedEffect(lock.failedAttempts) {
        remainingMs = lock.remainingLockoutMs()
        while (remainingMs > 0L) {
            delay(250)
            remainingMs = lock.remainingLockoutMs()
        }
    }

    val credentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            lock.resetForRecovery()
            onClose()
        }
    }

    fun askDeviceCredential() {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard == null || !keyguard.isDeviceSecure) {
            message = tr(language, StringKey.LOCK_NO_DEVICE_LOCK)
            return
        }
        val reason = tr(language, StringKey.LOCK_CONFIRM_DEVICE)
        val intent = runCatching { keyguard.createConfirmDeviceCredentialIntent(null, reason) }
            .getOrNull()
        if (intent == null) {
            message = tr(language, StringKey.LOCK_NO_DEVICE_LOCK)
        } else {
            credentialLauncher.launch(intent)
        }
    }

    fun submit() {
        if (pin.isEmpty() || checking || remainingMs > 0L) return
        val candidate = pin
        checking = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { lock.verify(candidate) }
            checking = false
            pin = ""
            if (!ok) {
                message = tr(language, StringKey.LOCK_WRONG)
                remainingMs = lock.remainingLockoutMs()
            }
        }
    }

    PinSurface(
        title = tr(language, StringKey.LOCK_TITLE),
        subtitle = tr(language, StringKey.LOCK_HINT),
        icon = "🔒",
        accent = CcColors.orange,
        pin = pin,
        message = message,
        language = language,
        busy = checking,
        lockoutMs = remainingMs,
        fill = true,
        onDigit = { digit ->
            if (!checking && remainingMs <= 0L && pin.length < AppLock.PIN_MAX) {
                pin += digit
                message = null
            }
        },
        onBackspace = { if (!checking) pin = pin.dropLast(1) },
        onSubmit = { submit() },
        footer = {
            TextButton(onClick = { askDeviceCredential() }) {
                Text(
                    tr(language, StringKey.LOCK_FORGOT),
                    color = CcColors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            TextButton(onClick = onClose) {
                Text(
                    tr(language, StringKey.BUILDER_CLOSE),
                    color = CcColors.muted.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

/** PIN kurulumu / değiştirme / kaldırma penceresi. */
enum class PinSetupMode { SET, CHANGE, REMOVE }

@Composable
fun PinSetupDialog(
    language: AppLanguage,
    lock: AppLock,
    mode: PinSetupMode,
    onDismiss: () -> Unit,
    onResult: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var step by remember {
        mutableStateOf(if (mode == PinSetupMode.SET) SetupStep.NEW else SetupStep.CURRENT)
    }
    var pin by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var remainingMs by remember { mutableLongStateOf(lock.remainingLockoutMs()) }

    // Mevcut PIN birkaç kez yanlış girilirse kapıdaki ceza burada da geçerlidir:
    // kutu "PIN yanlış" deyip sessizce beklemesin, sayacı göstersin.
    LaunchedEffect(lock.failedAttempts) {
        remainingMs = lock.remainingLockoutMs()
        while (remainingMs > 0L) {
            delay(250)
            remainingMs = lock.remainingLockoutMs()
        }
    }

    fun submit() {
        if (pin.isEmpty() || checking || remainingMs > 0L) return
        when (step) {
            SetupStep.CURRENT -> {
                val candidate = pin
                checking = true
                scope.launch {
                    val ok = withContext(Dispatchers.Default) { lock.verify(candidate) }
                    checking = false
                    pin = ""
                    if (!ok) {
                        message = tr(language, StringKey.LOCK_WRONG)
                        remainingMs = lock.remainingLockoutMs()
                        return@launch
                    }
                    message = null
                    if (mode == PinSetupMode.REMOVE) {
                        lock.disable()
                        onResult(tr(language, StringKey.LOCK_REMOVED))
                        onDismiss()
                    } else {
                        step = SetupStep.NEW
                    }
                }
            }

            SetupStep.NEW -> {
                if (!lock.isValidPin(pin)) {
                    message = tr(language, StringKey.LOCK_SETUP_INVALID)
                    return
                }
                firstPin = pin
                pin = ""
                message = null
                step = SetupStep.REPEAT
            }

            SetupStep.REPEAT -> {
                if (pin != firstPin) {
                    message = tr(language, StringKey.LOCK_SETUP_MISMATCH)
                    pin = ""
                    return
                }
                val chosen = pin
                checking = true
                scope.launch {
                    // 120 000 PBKDF2 turu ana iş parçacığında ~100 ms takılma yapıyordu.
                    withContext(Dispatchers.Default) { lock.setPin(chosen) }
                    checking = false
                    onResult(tr(language, StringKey.LOCK_SAVED))
                    onDismiss()
                }
            }
        }
    }

    val title = when (mode) {
        PinSetupMode.SET -> tr(language, StringKey.LOCK_SET)
        PinSetupMode.CHANGE -> tr(language, StringKey.LOCK_CHANGE)
        PinSetupMode.REMOVE -> tr(language, StringKey.LOCK_REMOVE)
    }
    val subtitle = when (step) {
        SetupStep.CURRENT -> tr(language, StringKey.LOCK_SETUP_CURRENT)
        SetupStep.NEW -> tr(language, StringKey.LOCK_SETUP_NEW)
        SetupStep.REPEAT -> tr(language, StringKey.LOCK_SETUP_REPEAT)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF080C12),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, CcColors.border),
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.92f)
        ) {
            PinSurface(
                title = title,
                subtitle = subtitle,
                icon = if (mode == PinSetupMode.REMOVE) "🗑" else "🔐",
                accent = if (mode == PinSetupMode.REMOVE) CcColors.red else CcColors.cyan,
                pin = pin,
                message = message,
                language = language,
                busy = checking,
                lockoutMs = remainingMs,
                fill = false,
                onDigit = { digit ->
                    if (!checking && pin.length < AppLock.PIN_MAX) {
                        pin += digit
                        message = null
                    }
                },
                onBackspace = { if (!checking) pin = pin.dropLast(1) },
                onSubmit = { submit() },
                footer = {
                    TextButton(onClick = onDismiss) {
                        Text(
                            tr(language, StringKey.BUILDER_CLOSE),
                            color = CcColors.muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            )
        }
    }
}

private enum class SetupStep { CURRENT, NEW, REPEAT }

/**
 * Hem kilit kapısının hem PIN kurulum penceresinin ortak gövdesi: solda başlık,
 * nokta göstergesi ve mesaj; sağda 12 tuşlu özel tuş takımı. Sistem klavyesi
 * kullanılmaz — tam ekran/yatay modda IME paneli tuş takımını örtüyordu.
 */
@Composable
private fun PinSurface(
    title: String,
    subtitle: String,
    icon: String,
    accent: Color,
    pin: String,
    message: String?,
    language: AppLanguage,
    busy: Boolean,
    lockoutMs: Long,
    fill: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    footer: @Composable () -> Unit
) {
    BoxWithConstraints(
        modifier = (if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .background(CcColors.bg),
        contentAlignment = Alignment.Center
    ) {
        val stacked = maxWidth < 560.dp
        val body: @Composable () -> Unit = {
            Column(
                modifier = Modifier.widthIn(max = 380.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(icon, fontSize = 26.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    title,
                    color = CcColors.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.6.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    color = CcColors.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                PinDots(count = pin.length, accent = accent)
                Spacer(Modifier.height(10.dp))
                PinMessage(
                    message = message,
                    lockoutMs = lockoutMs,
                    busy = busy,
                    language = language
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { footer() }
            }
        }
        val pad: @Composable () -> Unit = {
            PinPad(
                language = language,
                enabled = !busy && lockoutMs <= 0L,
                onDigit = onDigit,
                onBackspace = onBackspace,
                onSubmit = onSubmit
            )
        }

        if (stacked) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                body()
                Spacer(Modifier.height(14.dp))
                pad()
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 30.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(30.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1.05f), contentAlignment = Alignment.Center) { body() }
                Box(modifier = Modifier.weight(0.95f), contentAlignment = Alignment.Center) { pad() }
            }
        }
    }
}

@Composable
private fun PinDots(count: Int, accent: Color) {
    // En az dört yuva gösterilir: boş ekranda "kaç hane?" sorusu doğmasın.
    val slots = maxOf(4, count)
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        repeat(slots) { index ->
            val filled = index < count
            Box(
                modifier = Modifier
                    .size(if (filled) 11.dp else 9.dp)
                    .background(
                        color = if (filled) accent else Color.Transparent,
                        shape = CircleShape
                    )
                    .border(
                        width = 1.dp,
                        color = if (filled) accent else CcColors.border,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun PinMessage(
    message: String?,
    lockoutMs: Long,
    busy: Boolean,
    language: AppLanguage
) {
    val text = when {
        lockoutMs > 0L -> "${tr(language, StringKey.LOCK_LOCKED_OUT)}  ${formatLockout(lockoutMs)}"
        busy -> null
        else -> message
    }
    Box(
        modifier = Modifier
            .heightIn(min = 20.dp)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (text != null) {
            Text(
                text = text,
                color = if (lockoutMs > 0L) CcColors.gold else CcColors.red,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                fontFamily = if (lockoutMs > 0L) FontFamily.Monospace else FontFamily.Default
            )
        }
    }
}

/** Kalan bekleme süresini dil bağımsız `mm:ss` olarak yazar. */
private fun formatLockout(ms: Long): String = AppLockPolicy.formatLockout(ms)

@Composable
private fun PinPad(
    language: AppLanguage,
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("⌫", "0", "OK")
    )
    Column(
        modifier = Modifier.widthIn(max = 300.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (label in row) {
                    val isBackspace = label == "⌫"
                    val isSubmit = label == "OK"
                    PinKey(
                        label = if (isSubmit) tr(language, StringKey.LOCK_OK) else label,
                        tone = when {
                            isSubmit -> CcColors.orange
                            isBackspace -> CcColors.muted
                            else -> CcColors.text
                        },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            when {
                                isBackspace -> onBackspace()
                                isSubmit -> onSubmit()
                                else -> onDigit(label[0])
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PinKey(
    label: String,
    tone: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .background(
                color = if (enabled) CcColors.panel2 else CcColors.panel2.copy(alpha = 0.45f),
                shape = RoundedCornerShape(9.dp)
            )
            .border(
                width = 1.dp,
                color = if (enabled) CcColors.border else CcColors.border.copy(alpha = 0.5f),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) tone else tone.copy(alpha = 0.35f),
            fontSize = if (label.length > 2) 10.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

private fun tr(language: AppLanguage, key: StringKey): String =
    LocalizationManager.getString(key, language)
