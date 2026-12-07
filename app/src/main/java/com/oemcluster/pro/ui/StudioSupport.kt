package com.oemcluster.pro.ui

import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.i18n.StringKey
import java.util.ArrayDeque

/**
 * Stüdyonun saf mantığı. Hiçbir Compose bağımlılığı yoktur; `StudioSupportTest`
 * her kuralı doğrudan çağırır. UI yalnızca bu fonksiyonları bağlar.
 */

/**
 * Sınırlı geri al / yinele yığını.
 *
 * Her kayıt bir tam tasarım anlık görüntüsüdür; aynı anlık görüntü iki kez
 * kaydedilmez (kaydırıcı sürüklenirken onlarca aynı kare oluşur). Yeni bir
 * kayıt, yinele yığınını temizler: dal tarihçesi yoktur, doğrusal geçmiş vardır.
 */
internal class StudioHistory<T>(private val capacity: Int = DEFAULT_CAPACITY) {

    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoDepth: Int get() = undoStack.size
    val redoDepth: Int get() = redoStack.size

    /** En son kaydedilen anlık görüntü; boşsa null. */
    val current: T? get() = undoStack.peekLast()

    /** Yeni durumu kaydeder; yinele yığınını temizler. */
    fun record(snapshot: T) {
        if (snapshot == current) return
        undoStack.addLast(snapshot)
        while (undoStack.size > capacity) undoStack.removeFirst()
        redoStack.clear()
    }

    /**
     * [currentState] yinele yığınına itilir ve geri alınacak durum döner.
     * Yığın boşsa null döner ve hiçbir şey değişmez.
     */
    fun undo(currentState: T): T? {
        val previous = undoStack.pollLast() ?: return null
        redoStack.addLast(currentState)
        // Geri alınan durum artık "şu anki" durumdur: tekrar geri alındığında
        // bir önceki kayda düşmek için onu da yığında bırakmıyoruz.
        return previous
    }

    /** [currentState] geri alma yığınına itilir ve yinelenecek durum döner. */
    fun redo(currentState: T): T? {
        val next = redoStack.pollLast() ?: return null
        undoStack.addLast(currentState)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    companion object {
        const val DEFAULT_CAPACITY = 60
    }
}

/** Hizalama hedefleri; serbest yerleşimde kenar boşluğu bırakır. */
internal enum class StudioAlignX(val percent: Int) {
    LEFT(8),
    CENTER(50),
    RIGHT(92)
}

internal enum class StudioAlignY(val percent: Int) {
    TOP(12),
    MIDDLE(50),
    BOTTOM(88)
}

/** Yapıştırma ızgarası: 1% hassas, 5% kaba. */
internal const val STUDIO_GRID_PRECISE = 1
internal const val STUDIO_GRID_COARSE = 5

/**
 * Değeri ızgaraya yapıştırır ve 0..100 aralığına kırpar.
 * [grid] 1 ise değer yalnızca sınırlara kırpılır.
 */
internal fun snapPercent(value: Int, grid: Int = STUDIO_GRID_COARSE): Int {
    val g = grid.coerceAtLeast(1)
    val snapped = if (g == 1) value else ((value.toFloat() / g).toInt() * g +
        if (value % g >= g / 2f) g else 0)
    return snapped.coerceIn(0, 100)
}

/** Tek adımlık hassas kaydırma; aralığa kırpar. */
internal fun nudge(value: Int, delta: Int, min: Int = 0, max: Int = 100): Int =
    (value + delta).coerceIn(min, max)

/**
 * Katman listesinde bir bileşeni [direction] yönünde (-1 yukarı, +1 aşağı)
 * taşır. Liste sınırında değişmez; yeni liste döner.
 *
 * Sıra gerçek çizim sırasıdır: renderer aynı kategorideki bileşenleri
 * `config.widgets` sırasıyla çizer, bu yüzden liste sırası görseldir.
 */
internal fun <T> reorder(list: List<T>, item: T, direction: Int): List<T> {
    val index = list.indexOf(item)
    if (index < 0) return list
    val target = index + direction
    if (target !in list.indices) return list
    val mutable = list.toMutableList()
    mutable.removeAt(index)
    mutable.add(target, item)
    return mutable
}

/** Katman listesinde görünür (seçili) bileşenler; sıra korunur. */
internal fun visibleLayers(selected: Collection<CustomGaugeWidget>): List<CustomGaugeWidget> =
    CustomGaugeWidget.entries.filter { it in selected }

/**
 * Bir bölümün arama sorgusuyla eşleşip eşleşmediği. Sorgu boşsa her bölüm
 * görünür. Eşleşme bölüm kimliği, başlığı ve yardım metninde aranır; Türkçe
 * arama büyük/küçük harf duyarsızdır ve `İ/ı` katlanır.
 */
internal fun sectionMatchesQuery(
    sectionId: String,
    title: String,
    help: String?,
    query: String
): Boolean {
    val q = foldForSearch(query)
    if (q.isBlank()) return true
    val haystack = foldForSearch(
        buildString {
            append(sectionId).append(' ')
            append(title).append(' ')
            if (help != null) append(help)
        }
    )
    return q.split(' ').filter { it.isNotBlank() }.all { haystack.contains(it) }
}

/** Türkçe büyük/küçük harf ve aksan katlaması ile arama normalizasyonu. */
internal fun foldForSearch(text: String): String =
    text.lowercase()
        .replace('ı', 'i')
        .replace('İ', 'i')
        .replace('ğ', 'g')
        .replace('ü', 'u')
        .replace('ş', 's')
        .replace('ö', 'o')
        .replace('ç', 'c')
        .replace('â', 'a')
        .trim()

/** Bölüm kimliği → yerelleştirme anahtarı; 31 bölümün tek listesi. */
internal val STUDIO_SECTION_KEYS: Map<String, StringKey> = linkedMapOf(
    "name" to StringKey.BUILDER_SECTION_01,
    "typography" to StringKey.BUILDER_SECTION_02,
    "fonts" to StringKey.BUILDER_SECTION_03,
    "typescale" to StringKey.BUILDER_SECTION_04,
    "view" to StringKey.BUILDER_SECTION_05,
    "form" to StringKey.BUILDER_SECTION_06,
    "style" to StringKey.BUILDER_SECTION_07,
    "texture" to StringKey.BUILDER_SECTION_08,
    "depth" to StringKey.BUILDER_SECTION_09,
    "panel" to StringKey.BUILDER_SECTION_10,
    "range" to StringKey.BUILDER_SECTION_11,
    "scalegeo" to StringKey.BUILDER_SECTION_12,
    "band" to StringKey.BUILDER_SECTION_13,
    "arc" to StringKey.BUILDER_SECTION_14,
    "needle" to StringKey.BUILDER_SECTION_15,
    "tick" to StringKey.BUILDER_SECTION_16,
    "palette" to StringKey.BUILDER_SECTION_17,
    "colorlab" to StringKey.BUILDER_SECTION_18,
    "chanbody" to StringKey.BUILDER_SECTION_19,
    "chandetail" to StringKey.BUILDER_SECTION_20,
    "engine" to StringKey.BUILDER_SECTION_21,
    "led" to StringKey.BUILDER_SECTION_22,
    "ledbright" to StringKey.BUILDER_SECTION_23,
    "ledpalette" to StringKey.BUILDER_SECTION_24,
    "core" to StringKey.BUILDER_SECTION_25,
    "data" to StringKey.BUILDER_SECTION_26,
    "gearpod" to StringKey.BUILDER_SECTION_27,
    "speedtype" to StringKey.BUILDER_SECTION_28,
    "card" to StringKey.BUILDER_SECTION_29,
    "freeform" to StringKey.BUILDER_SECTION_30,
    "geometry" to StringKey.BUILDER_SECTION_31
)
