package com.oemcluster.pro.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Ayar belgesinin bu APK sürümüyle uyumu.
 *
 * Sürüm kapısının amacı veri kaybını önlemektir: daha yeni bir MotoCross
 * sürümüyle yazılmış ayar/garaj belgesi eski bir APK ile açıldığında
 * (kullanıcı APK'yı geriye kurdu) belge **okunmadan** korunur. Eski sürüm
 * bilmediği alanları sessizce ezmediği için kullanıcının garajı, sayaçları ve
 * rekorları yeni sürüme dönüldüğünde aynen yerinde olur.
 */
sealed interface PreferencesLoadStatus {

    /** Cihazda kayıtlı belge yok; ilk açılış. */
    data object Fresh : PreferencesLoadStatus

    /** Belge bu sürümün şemasıyla yazılmış. */
    data object Current : PreferencesLoadStatus

    /** Eski şema okundu, eksik alanlar varsayılanla tamamlandı ve yedek alındı. */
    data class Migrated(val fromSchema: Int) : PreferencesLoadStatus

    /**
     * Belge bu APK'nin anlayabileceğinden yeni. Uygulama bu durumda normal
     * akışa devam etmez; güncelleme ekranı gösterilir ve belge hiç yazılmaz.
     */
    data class BlockedNewerSchema(
        val storedSchema: Int,
        val supportedSchema: Int
    ) : PreferencesLoadStatus

    /**
     * Belge JSON olarak çözülemedi. Ham içerik yedeğe alınır, uygulama
     * varsayılanlarla açılır; hiçbir kullanıcı verisi silinmez.
     */
    data class Unreadable(val backupKey: String) : PreferencesLoadStatus
}

/**
 * Ayar belgesini şema sürümüne göre okur ve yükseltir.
 *
 * Yazma yapmaz: diske yazma kararı [AppPreferencesRepository]'e aittir, böylece
 * engellenen (daha yeni şema) bir belge asla üzerine yazılmaz.
 */
internal object PreferencesDocumentMigrator {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    /** Belgenin bildirdiği şema; alan hiç yoksa 0 (şema alanı öncesi belge). */
    fun readSchemaVersion(raw: String): Int? = runCatching {
        json.parseToJsonElement(raw)
            .jsonObject["schemaVersion"]
            ?.jsonPrimitive
            ?.intOrNull
    }.getOrNull()

    /** Bozuk JSON ise null döner; çağıran ham belgeyi yedeğe alır. */
    fun decode(raw: String): ClusterPreferences? =
        runCatching { json.decodeFromString<ClusterPreferences>(raw) }.getOrNull()

    fun encode(value: ClusterPreferences): String =
        json.encodeToString(ClusterPreferences.serializer(), value)
}
