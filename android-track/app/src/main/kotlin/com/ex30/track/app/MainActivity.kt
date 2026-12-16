package com.ex30.track.app

import android.os.Bundle
import android.Manifest.permission.*
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ex30.track.hud.DeltaScale
import com.ex30.track.ui.hud.RacingHud

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        TrackSessionController.show()
    }

    override fun onStop() {
        TrackSessionController.hide(isChangingConfigurations)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx=applicationContext
        Library.io.execute { Library.clean(ctx); runCatching { ArchiveCleanup.schedule(ctx) } }
        TrackSessionController.restoreSource(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color.Black, surface = Color(0xFF0E0E10))) {
                App(viewModel())
            }
        }
    }
}

@Composable
private fun App(vm: HudViewModel) {
    val hud by vm.hud.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val current = hud
        if (current != null) {
            // Pist modu: menü ve buton yok. Geri hareketi pist modundan çıkar.
            val view = LocalView.current
            DisposableEffect(Unit) {
                view.keepScreenOn = true
                onDispose { view.keepScreenOn = false }
            }
            BackHandler { vm.stop() }
            // Sistem çubukları ve araç göstergeleri kapatılmaz: yalnızca güvenli alan kullanılır.
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Box(Modifier.weight(1f)) { SessionHud(current) }
                if (current.details != null) Button(onClick={vm.stop()},modifier=Modifier.fillMaxWidth()) {
                    Text("Kaydı durdur ve sakla")
                }
            }
        } else {
            HomeScreen(vm)
        }
    }
}

@Composable
fun SessionHud(frame: HudUi, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        frame.details?.let { Strip(it, if(it.contains("HATASI")) Color.Red else ice) }
        if (frame.sprint) SprintHud(frame) else if (frame.state == null) {
            Text(frame.message, color = Color.Yellow, fontSize = 20.sp)
            Text("${frame.speed} km/h", color = Color.White, fontSize = 36.sp)
        } else {
            RacingHud(frame.state, frame.map, frame.car)
        }
    }
}

@Composable
private fun HomeScreen(vm: HudViewModel) {
    val s = vm.settings
    val context = LocalContext.current
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val sprint = tab == 1
    var pendingSprint by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val imu = remember { hasImu(context) }
    var error by remember { mutableStateOf<Int?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (sprint == pendingSprint && tab != 2) error = TrackSessionController.startSelected(context,pendingSprint)
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(key(tab) { rememberScrollState() }).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("EX30", color=Color.White, fontSize=30.sp, fontWeight=FontWeight.Black)
            Text("  TRACK",color=ice,fontSize=30.sp,fontWeight=FontWeight.Black)
            Spacer(Modifier.weight(1f))
            Text("▰▰▰", color=ice,fontSize=22.sp)
        }
        Options(listOf(0 to "PİST",1 to "PERFORMANS",2 to "KAYITLAR"),tab) { tab=it; error=null }
        if (tab==2) { ArchiveScreen(); return@Column }
        if (sprint) {
            Strip("0–100   /   100–200   /   400 m   /   100–0")
            Text("Yalnızca kapalı pistte kullanın. Kayıt başlayana kadar ölçüm yapılmaz. Eğim, GPS irtifasından tahmin edilir.",color=dim)
        }

        Section(stringResource(R.string.gps_source)) {
            Options(buildList {
                add(Source.SIM to "SIM")
                add(Source.GPS to "GPS")
                if (imu) add(Source.GPS_IMU to "GPS + IMU")
            }, s.source) { TrackSessionController.selectSource(context, it); error = null }
            if (!imu) Text(stringResource(R.string.no_imu))
        }
        if (!sprint) {
        if (s.source!=Source.SIM) {
            Options(listOf("learn" to "Öğren","istanbul" to "İstanbul Park","korfez" to "Körfez"),s.circuit) {
                vm.settings=s.copy(circuit=it)
                context.getSharedPreferences("track",0).edit().putString("circuit",it).apply()
            }
            CircuitInfo(s.circuit)
        }
        Section(stringResource(R.string.home_reference)) {
            Options(
                listOf(
                    RefOption.PB to stringResource(R.string.ref_pb),
                    RefOption.SB to stringResource(R.string.ref_sb),
                    RefOption.LAST to stringResource(R.string.ref_last),
                    RefOption.OPT to stringResource(R.string.ref_opt),
                    RefOption.SOPT to stringResource(R.string.ref_sopt),
                ),
                s.reference,
            ) { vm.settings = s.copy(reference = it) }
        }
        Section(stringResource(R.string.home_scale)) {
            val auto = stringResource(R.string.home_scale_auto)
            Options(
                listOf<Pair<DeltaScale?, String>>(null to auto) + DeltaScale.entries.map { it to "±" + it.seconds.toString().removeSuffix(".0") },
                s.scale,
            ) { vm.settings = s.copy(scale = it) }
        }
        Section(stringResource(R.string.home_minis)) {
            val off = stringResource(R.string.home_minis_off)
            Options(listOf(0 to off, 10 to "10", 20 to "20", 40 to "40"), s.miniSectors) { vm.settings = s.copy(miniSectors = it) }
        }
        }
        if (s.source != Source.SIM) {
            if (!sprint && s.circuit=="learn") Text(stringResource(R.string.gps_note),color=Color.Yellow)
            Text("GPS konumu ve telemetri yalnızca bu cihazda saklanır.",color=dim)
            Button(onClick = {
                if (context.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                    error = TrackSessionController.startSelected(context,sprint)
                else {
                    pendingSprint=sprint
                    permission.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
                }
            }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text(if(sprint) "Performans kaydını başlat" else "Pist kaydını başlat", fontSize = 20.sp)
            }
            error?.let { reason ->
                Text(stringResource(reason), color = Color.Red)
                if (reason == R.string.gps_permission || reason == R.string.gps_disabled) {
                    Button(onClick = {
                        val intent = if (reason == R.string.gps_disabled)
                            android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                        else android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + context.packageName))
                        runCatching { context.startActivity(intent) }.onFailure { error = R.string.gps_settings_missing }
                    }) { Text(stringResource(R.string.gps_settings)) }
                }
            }
        } else {
            if (sprint) { Text("Ölçüm için GPS veya GPS + IMU seçin.",color=ice); return@Column }
            Section(stringResource(R.string.home_speed)) {
                Options(listOf(1 to "1×", 2 to "2×", 4 to "4×"), s.speed) { vm.settings = s.copy(speed = it) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_gps_dropout), color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Switch(checked = s.gpsDropout, onCheckedChange = { vm.settings = s.copy(gpsDropout = it) })
            }

            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.start() }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text(stringResource(R.string.home_start_sim), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(stringResource(R.string.home_sim_note), color = Color(0xFFFFD60A), fontSize = 14.sp)
        }
        Text(stringResource(R.string.home_exit_hint), color = Color(0xFF8E8E93), fontSize = 14.sp)
        Text(stringResource(R.string.home_phase2), color = Color(0xFF8E8E93), fontSize = 14.sp)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Color(0xFF8E8E93), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        content()
    }
}

@Composable
private fun <T> Options(items: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, label) in items) {
            val on = value == selected
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(if (on) Color(0xFF12324A) else Color.Transparent)
                    .border(1.dp, if (on) ice else Color(0xFF3A3A3C), shape)
                    .clickable { onSelect(value) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) Color.White else Color(0xFFAEAEB2), fontSize = if(label=="PERFORMANS") 11.sp else 14.sp, maxLines = 2)
            }
        }
    }
}
