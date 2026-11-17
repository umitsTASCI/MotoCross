package com.oemcluster.pro

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * "Ağa çıkmaz" vaadinin ve izin yüzeyinin bekçisi.
 *
 * Uygulamanın tanıtımındaki en güçlü cümle "internet izni yok" cümlesidir; bu test onu
 * yorum değil, kural hâline getirir. Üç sessiz hatayı yakalar:
 *
 * 1. Manifeste ağ izni (veya serbest bir yeni izin) eklenmesi.
 * 2. Yeni bir dışa açık bileşen eklenmesi — başka bir uygulamanın niyet gönderebildiği
 *    her yüzey, ağ izni olmayan bir uygulamada bile veri sızdırabilir.
 * 3. Kaynakta ağ API'si kullanılması (`java.net.*`, okhttp, WebView). İzin olmadan da
 *    çağrı yazılabilir; derleyici bunu engellemez, bu test engeller.
 *
 * Ayrıca yedek kuralları denetlenir: teşhis kilidi ve ileride eklenecek uygulama kilidi
 * hiçbir yedekte taşınmamalı, yoksa yeni cihazda geri yüklenen bir yedek paneli açık başlatır.
 */
class SecurityAuditTest {

    /** Manifestte bulunmasına izin verilen izinler ve gerekçeleri. */
    private val allowedPermissions = mapOf(
        "android.permission.HIGH_SAMPLING_RATE_SENSORS" to "200 Hz üstü IMU örneklemesi",
        "android.permission.ACCESS_FINE_LOCATION" to "GNSS Doppler hızı",
        "android.permission.ACCESS_COARSE_LOCATION" to "GNSS yaklaşık konum",
        "android.permission.RECORD_AUDIO" to "akustik FFT devir (isteğe bağlı)",
        "android.permission.WAKE_LOCK" to "sürüş sırasında ekran/CPU"
    )

    /** Ağ erişimi anlamına gelen her izin adı parçası. */
    private val networkPermissionHints = listOf(
        "INTERNET", "NETWORK", "WIFI", "BLUETOOTH", "NFC", "DOWNLOAD"
    )

    @Test
    fun manifestDeclaresNoNetworkPermission() {
        val permissions = manifestPermissions()
        for (permission in permissions) {
            val name = permission.uppercase()
            assertTrue(
                "$permission ağ erişimi verir; uygulama ağa çıkmaz",
                networkPermissionHints.none { name.contains(it) }
            )
        }
        assertTrue(
            "İzin listesi boş görünüyor; manifest ayrıştırılamadı mı?",
            permissions.isNotEmpty()
        )
    }

    @Test
    fun everyPermissionIsAllowlisted() {
        val unknown = manifestPermissions().filterNot { it in allowedPermissions }
        assertEquals(
            "Yeni izin eklendi; gerekçesini SecurityAuditTest.allowedPermissions'a yazın:\n" +
                unknown.joinToString("\n"),
            emptyList<String>(),
            unknown
        )
    }

    @Test
    fun onlyTheLauncherActivityIsExported() {
        val document = manifest()
        val nodes = document.getElementsByTagName("activity")
        val exported = mutableListOf<String>()
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as Element
            val flag = element.getAttribute("android:exported")
            if (flag == "true") exported += element.getAttribute("android:name")
        }
        assertEquals(listOf(".MainActivity"), exported)

        for (tag in listOf("service", "receiver", "provider")) {
            val others = document.getElementsByTagName(tag)
            assertEquals("$tag eklenmemeli", 0, others.length)
        }
    }

    @Test
    fun diagnosticsAndLockFilesStayOutOfBackups() {
        val document = manifest()
        val application = document.getElementsByTagName("application").item(0) as Element
        assertEquals("allowBackup", "true", application.getAttribute("android:allowBackup"))
        for (attribute in listOf("android:fullBackupContent", "android:dataExtractionRules")) {
            val reference = application.getAttribute(attribute)
            assertTrue("$attribute eksik", reference.startsWith("@xml/"))
            val file = resolve("src/main/res/xml/${reference.removePrefix("@xml/")}.xml")
            assertNotNull("$attribute dosyası yok", file)
            val body = file!!.readText()
            for (excluded in listOf("motocross_admin_v1.xml", "motocross_lock_v1.xml")) {
                assertTrue(
                    "$attribute $excluded dosyasını dışlamıyor",
                    body.contains(excluded)
                )
            }
        }
    }

    @Test
    fun noNetworkApiIsUsedInSource() {
        val root = resolveDirectory("src/main/java")
        assertNotNull("kaynak ağacı bulunamadı", root)
        val forbidden = listOf(
            "java.net.",
            "okhttp",
            "HttpURLConnection",
            "URLConnection",
            "WebView",
            "loadUrl(",
            "java.net.Socket"
        )
        val hits = mutableListOf<String>()
        root!!.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                for (token in forbidden) {
                    if (text.contains(token)) hits += "${file.name}: $token"
                }
            }
        assertEquals(
            "Kaynakta ağ API'si kullanılıyor:\n" + hits.joinToString("\n"),
            emptyList<String>(),
            hits
        )
    }

    // --- yardımcılar ----------------------------------------------------------

    private fun manifest() = DocumentBuilderFactory.newInstance()
        .newDocumentBuilder()
        .parse(
            resolve("src/main/AndroidManifest.xml")
                ?: error("AndroidManifest.xml bulunamadı")
        )

    private fun manifestPermissions(): List<String> {
        val nodes = manifest().getElementsByTagName("uses-permission")
        return (0 until nodes.length).map {
            (nodes.item(it) as Element).getAttribute("android:name")
        }
    }

    private fun resolve(relative: String): File? = candidates(relative).firstOrNull { it.isFile }

    private fun resolveDirectory(relative: String): File? =
        candidates(relative).firstOrNull { it.isDirectory }

    private fun candidates(relative: String): List<File> {
        val workdir = System.getProperty("user.dir") ?: "."
        return listOf(
            File(relative),
            File("app/$relative"),
            File("../app/$relative"),
            File("$workdir/$relative"),
            File("$workdir/app/$relative")
        )
    }
}
