package com.oemcluster.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Sürüm kapısı ekranı.
 *
 * Cihazdaki ayar/garaj belgesi bu APK'den daha yeni bir şema ile yazıldığında
 * gösterilir. Uygulama bu ekranda kalır: eski sürüm, bilmediği alanları
 * varsayılanla ezip kullanıcının garajını, sayaçlarını veya rekorlarını
 * kaybettiremez. Belge hiç yazılmaz, yedekleri silinmez; kullanıcı yeni APK'yı
 * kurduğunda her şey olduğu gibi yerinde olur.
 */
@Composable
fun UpdateRequiredScreen(
    versionName: String,
    versionCode: Int,
    storedSchema: Int,
    supportedSchema: Int,
    onOpenUpdatePage: () -> Unit,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF07090E), Color(0xFF0C121B), Color(0xFF07090E))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .padding(horizontal = 26.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "⚠",
                color = CcColors.gold,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "GÜNCELLEME GEREKLİ",
                color = CcColors.orange,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Cihazdaki MotoCross verileri bu uygulama sürümünden daha yeni bir " +
                    "sürümle yazılmış. Eski sürüm bu veriyi yanlış okuyup ezmesin diye " +
                    "uygulama başlatılmadı.",
                color = CcColors.text,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Hiçbir veri silinmedi. Garaj, sayaçlar, rekorlar ve ayarlar olduğu gibi " +
                    "duruyor; güncel sürümü aynı uygulamanın üzerine kurduğunuzda kaldığınız " +
                    "yerden devam eder.",
                color = CcColors.muted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .border(1.dp, CcColors.border, RoundedCornerShape(10.dp))
                    .background(CcColors.panel, RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                VersionCell("UYGULAMA", "v$versionName", "($versionCode)")
                VersionCell("KAYITLI VERİ", "şema v$storedSchema", "")
                VersionCell("BU SÜRÜM", "şema v$supportedSchema", "destekliyor")
            }

            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenUpdatePage,
                    colors = ButtonDefaults.buttonColors(containerColor = CcColors.orange),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "GÜNCELLEME SAYFASINI AÇ",
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                }
                Button(
                    onClick = onExit,
                    colors = ButtonDefaults.buttonColors(containerColor = CcColors.panel2),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CcColors.border),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "VERİLERİ KORUYARAK ÇIK",
                        color = CcColors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Güncelleme APK'sı GitHub Releases sayfasındadır. Kurulum " +
                    "\"com.oemcluster.pro\" kimliğinin üzerine yapıldığı için Android " +
                    "uygulama verilerini silmez.",
                color = CcColors.muted.copy(alpha = 0.75f),
                fontSize = 10.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun VersionCell(label: String, value: String, hint: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = CcColors.muted,
            fontSize = 8.5.sp,
            letterSpacing = 0.8.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = CcColors.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace
        )
        if (hint.isNotBlank()) {
            Text(text = hint, color = CcColors.muted, fontSize = 8.5.sp)
        }
    }
}
