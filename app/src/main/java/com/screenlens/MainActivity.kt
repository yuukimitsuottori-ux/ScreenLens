package com.screenlens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.screenlens.ui.ScreenLensTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ScreenLensTheme { Surface(Modifier.fillMaxSize()) { HomeScreen() } } }
    }
}

private fun hasNotifPermission(ctx: Context) =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()

    var source by remember { mutableStateOf(prefs.source) }
    var target by remember { mutableStateOf(prefs.target) }
    var auto by remember { mutableStateOf(prefs.auto) }
    var interval by remember { mutableFloatStateOf(prefs.intervalMs / 1000f) }
    var overlayOk by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var notifOk by remember { mutableStateOf(hasNotifPermission(ctx)) }
    var modelMsg by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var pendingStart by remember { mutableStateOf(false) }
    val running by TranslatorService.running.collectAsState()

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (res.resultCode == Activity.RESULT_OK && data != null) {
            val i = Intent(ctx, TranslatorService::class.java)
                .setAction(TranslatorService.ACTION_START)
                .putExtra(TranslatorService.EXTRA_CODE, res.resultCode)
                .putExtra(TranslatorService.EXTRA_DATA, data)
            ContextCompat.startForegroundService(ctx, i)
        }
    }
    fun launchProjection() {
        val mpm = ctx.getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(mpm.createScreenCaptureIntent())
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notifOk = granted; launchProjection() }

    fun startService() {
        if (!Settings.canDrawOverlays(ctx)) {
            pendingStart = true
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
            )
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && !notifOk) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else launchProjection()
    }

    fun stopService() {
        ctx.startService(Intent(ctx, TranslatorService::class.java).setAction(TranslatorService.ACTION_STOP))
    }

    // Setelah user memberi izin overlay di Settings, langsung lanjut mulai (tanpa tap lagi).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        overlayOk = Settings.canDrawOverlays(ctx)
        notifOk = hasNotifPermission(ctx)
        if (pendingStart && overlayOk) {
            pendingStart = false
            startService()
        } else if (!overlayOk) pendingStart = pendingStart
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // ------------------------------------------------ header
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surface)
                    )
                )
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            Column {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Translate, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text("ScreenLens", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Terjemahkan teks apa pun di layarmu, langsung di tempat.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

            // ------------------------------------------------ status
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (running) androidx.compose.ui.graphics.Color(0xFF19D3B4) else MaterialTheme.colorScheme.outline)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (running) "Aktif — layar diterjemahkan otomatis" else "Belum aktif",
                        fontWeight = FontWeight.SemiBold
                    )
                }
                PermRow("Izin tampil di atas aplikasi lain", overlayOk)
                if (Build.VERSION.SDK_INT >= 33) PermRow("Izin notifikasi", notifOk)
            }

            // ------------------------------------------------ bahasa
            SectionCard {
                Text("Bahasa", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LanguagePicker(
                        label = "Dari", value = source, includeAuto = true,
                        options = Languages.sources, modifier = Modifier.weight(1f)
                    ) { source = it; prefs.source = it }
                    FilledTonalIconButton(
                        onClick = {
                            if (source != "auto" && Languages.sources.any { it.code == target }) {
                                val s = source; source = target; target = s
                                prefs.source = source; prefs.target = target
                            }
                        },
                        enabled = source != "auto"
                    ) { Icon(Icons.Rounded.SwapHoriz, "Tukar") }
                    LanguagePicker(
                        label = "Ke", value = target, includeAuto = false,
                        options = Languages.all, modifier = Modifier.weight(1f)
                    ) { target = it; prefs.target = it }
                }
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            downloading = true
                            modelMsg = "Mengunduh model bahasa…"
                            modelMsg = try {
                                val src = if (source == "auto") "en" else source
                                if (src != target) TranslationEngine.ensureModel(src, target)
                                "Model siap dipakai ✓"
                            } catch (e: Exception) {
                                "Gagal mengunduh. Periksa koneksi internet."
                            }
                            downloading = false
                        }
                    },
                    enabled = !downloading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Siapkan model offline")
                }
                modelMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text(
                    "OCR berjalan di perangkat. Terjemahan juga offline setelah model diunduh sekali.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ------------------------------------------------ otomatis
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Mode otomatis", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "Terjemahkan terus-menerus tanpa mengetuk. Matikan kalau mau terjemah manual lewat tombol melayang.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = auto, onCheckedChange = { auto = it; prefs.auto = it })
                }
                if (auto) {
                    Text("Interval: ${"%.1f".format(interval)} detik", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = interval,
                        onValueChange = { interval = (it * 2).roundToInt() / 2f },
                        onValueChangeFinished = { prefs.intervalMs = (interval * 1000).toLong() },
                        valueRange = 1.5f..8f
                    )
                }
            }

            // ------------------------------------------------ start / stop
            Button(
                onClick = { if (running) stopService() else startService() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                shape = RoundedCornerShape(20.dp),
                colors = if (running) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                else ButtonDefaults.buttonColors()
            ) {
                Icon(if (running) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (running) "Hentikan" else if (!overlayOk) "Beri izin & mulai" else "Mulai terjemah otomatis",
                    fontSize = 18.sp, fontWeight = FontWeight.Bold
                )
            }

            Text(
                "Cukup tekan Mulai sekali, lalu buka aplikasi apa pun: teks terjemahan otomatis muncul menimpa teks asli. Tombol 文A bisa diketuk untuk terjemah ulang seketika. Kamu juga bisa menambahkan tile ScreenLens di Pengaturan Cepat untuk mulai/berhenti tanpa membuka aplikasi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 32.dp)
            )
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun PermRow(text: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
            tint = if (ok) androidx.compose.ui.graphics.Color(0xFF19D3B4) else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LanguagePicker(
    label: String,
    value: String,
    includeAuto: Boolean,
    options: List<Lang>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.padding(horizontal = 4.dp)) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Languages.name(value), maxLines = 1)
            }
            Icon(Icons.Rounded.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (includeAuto) DropdownMenuItem(
                text = { Text("Deteksi otomatis") },
                onClick = { onSelect("auto"); open = false }
            )
            options.forEach { l ->
                DropdownMenuItem(text = { Text(l.name) }, onClick = { onSelect(l.code); open = false })
            }
        }
    }
}
