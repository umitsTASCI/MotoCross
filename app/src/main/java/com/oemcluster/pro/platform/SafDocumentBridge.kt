package com.oemcluster.pro.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MotoCrossBackupPayload(
    val schemaVersion: Int = 1,
    val themeKey: String = "night",
    val activeBikeId: String = "",
    val iceName: String = "SÜRÜCÜ",
    val iceBloodType: String = "A Rh+",
    val iceAllergies: String = "BİLİNEN ALERJİ YOK",
    val icePhone: String = "112 ACİL",
    val useMph: Boolean = false,
    val useFahrenheit: Boolean = false,
    val clock24h: Boolean = true,
    val keepScreenOn: Boolean = true,
    val focusLockSpeedKmh: Int = 30,
)

private val backupJson = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun encodeBackupJson(payload: MotoCrossBackupPayload): String =
    backupJson.encodeToString(payload)

fun decodeBackupJson(raw: String): Result<MotoCrossBackupPayload> = runCatching {
    val trimmed = raw.trim()
    require(trimmed.startsWith("{")) { "Geçersiz .mcbackup JSON biçimi" }
    backupJson.decodeFromString<MotoCrossBackupPayload>(trimmed)
}

fun writeTextToUri(context: Context, uri: Uri, text: String): Result<Unit> = runCatching {
    val stream = context.contentResolver.openOutputStream(uri)
        ?: error("SAF yazma akışı açılamadı")
    stream.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
}

fun readTextFromUri(context: Context, uri: Uri): Result<String> = runCatching {
    val stream = context.contentResolver.openInputStream(uri)
        ?: error("SAF okuma akışı açılamadı")
    stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
}

fun takePersistableReadPermission(context: Context, uri: Uri): Boolean = runCatching {
    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
}.isSuccess
