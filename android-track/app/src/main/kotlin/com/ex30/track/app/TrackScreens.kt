package com.ex30.track.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.ex30.track.timing.*
import com.ex30.track.timing.Retention
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.*
import kotlin.math.*

internal val ice = Color(0xFF63D6FF)
internal val lime = Color(0xFF90F47E)
internal val dim = Color(0xFFB2C0D1)
internal val panel = Color(0xFF141B25)
private val amber = Color(0xFFFFB55B)
private fun fmt(n: Double?, digits: Int = 1) = n?.let { ("%."+digits+"f").format(Locale.ROOT,it) } ?: "—"
private fun clock(ms: Long) = "%02d:%02d.%03d".format(Locale.ROOT,ms/60000,ms/1000%60,ms%1000)
private fun circuitName(id: String) = when (id) {
    "istanbul" -> "İstanbul Park"
    "korfez" -> "Körfez"
    "sprint" -> "Performans"
    else -> "Pist öğrenme"
}

@Composable
internal fun Strip(text: String, color: Color = ice) {
    Text(text, fontFamily=FontFamily.Monospace, fontWeight=FontWeight.Bold, color=color, fontSize=13.sp,
        modifier=Modifier.fillMaxWidth().background(panel).padding(10.dp))
}

@Composable
internal fun Route(points: List<Pair<Double,Double>>, index: Int = 0, closed: Boolean = false) {
    if (points.isEmpty()) return
    val xy = remember(points) {
        val k = cos(Math.toRadians(points.first().first))
        val left = points.minOf { it.second }
        val top = points.maxOf { it.first }
        val offsets = points.map { Offset(((it.second-left)*k).toFloat(), (top-it.first).toFloat()) }
        val w = offsets.maxOf { it.x }; val h = offsets.maxOf { it.y }
        val scale = maxOf(w,h,1e-7f)
        offsets.map { Offset((it.x-w/2)/scale,(it.y-h/2)/scale) }
    }
    val extents = remember(xy) { Offset(xy.maxOf { it.x }*2+.1f,xy.maxOf { it.y }*2+.1f) }
    val route = remember(xy,closed) {
        Path().apply {
            xy.forEachIndexed { i,p -> if(i==0) moveTo(p.x,p.y) else lineTo(p.x,p.y) }
            if(closed) close()
        }
    }
    Canvas(Modifier.fillMaxWidth().height(185.dp).background(panel,RoundedCornerShape(8.dp))) {
        val k = min(size.width/extents.x,size.height/extents.y)*.9f
        fun pos(p: Offset) = center + p*k
        drawContext.canvas.save()
        drawContext.canvas.translate(center.x,center.y)
        drawContext.canvas.scale(k,k)
        drawPath(route,Color(0xFF39495B),style=Stroke(9.dp.toPx()/k,join=StrokeJoin.Round))
        drawPath(route,Color.White,style=Stroke(2.dp.toPx()/k,join=StrokeJoin.Round))
        drawContext.canvas.restore()
        drawCircle(lime,5.dp.toPx(),pos(xy.first()))
        drawCircle(if (closed) lime else ice,7.dp.toPx(),pos(xy[index.coerceIn(xy.indices)]))
    }
}

@Composable
internal fun CircuitInfo(id: String) {
    val layout = Circuits.layout(id) ?: return
    val points = remember(id) { layout.centerline.map { it.lat to it.lon } }
    Route(points,closed=true)
    Text(if(id=="korfez") "Körfez  ·  Pit düzlüğünde sanal çizgi" else "İstanbul Park  ·  Haritadaki start çizgisi",color=lime)
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Text("© OpenStreetMap contributors · ODbL 1.0\nopenstreetmap.org/copyright",color=dim,fontSize=12.sp)
    Text("Pist verisi ve lisans ↗",Modifier.clickable {
        runCatching { uri.openUri("https://github.com/sedatturan29/ex30/blob/codex/track-device-gnss/android-track/core/timing/CIRCUITS.md") }
    },color=ice,fontSize=13.sp)
}

@Composable
private fun ResultRow(r: RunResult) {
    Column(Modifier.fillMaxWidth().background(panel).padding(10.dp)) {
        Row {
            Text(r.name,Modifier.weight(1f),color=Color.White,fontWeight=FontWeight.Bold)
            Text(fmt(r.seconds,2)+" sn   "+fmt(r.metres)+" m",color=if(r.sparse) amber else lime,fontFamily=FontFamily.Monospace)
        }
        Text("Eğim %"+fmt(r.grade)+"   ·   Δh "+fmt(r.rise)+" m"+if(r.sparse) "   ·   Seyrek GPS" else "",color=dim,fontSize=13.sp)
    }
}

@Composable
internal fun SprintHud(frame: HudUi) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp), horizontalAlignment=Alignment.CenterHorizontally) {
        Text(frame.message,color=ice,fontWeight=FontWeight.Bold)
        Text(frame.speed+" km/h",fontFamily=FontFamily.Monospace,fontSize=36.sp,color=Color.White)
        Text("Son 50–100 m   ·   Eğim %"+fmt(frame.grade),color=dim)
        for (name in listOf("0–100","100–200","400 m","100–0")) {
            val r=frame.results.find { it.name==name }
            if (r==null) Strip("$name    —",dim) else ResultRow(r)
        }
    }
}

private fun Retention.label() = if(this==Retention.NEVER) "Silinmesin" else count.toString()+" "+when(unit) {
    "d" -> "gün"; "w" -> "hafta"; "m" -> "ay"; else -> "yıl"
}

@Composable
internal fun ArchiveScreen() {
    val ctx = LocalContext.current.applicationContext
    var policy by remember { mutableStateOf(Library.policy(ctx)) }
    var pending by remember { mutableStateOf<Retention?>(null) }
    var show by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var selected by remember { mutableStateOf<File?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val date = remember { SimpleDateFormat("dd.MM.yyyy  HH:mm:ss", Locale.ROOT) }
    LaunchedEffect(policy,refresh) {
        files = withContext(Library.dispatcher) {
            Library.clean(ctx)
            TrackArchive.files(Library.folder(ctx)).filter { it != Library.active }
        }
    }
    val file = selected
    if (file != null) {
        BackHandler { selected=null }
        TextButton(onClick={ selected=null }) { Text("‹  Kayıtlara dön",color=ice) }
        ReplayView(file)
        return
    }
    Strip("ARŞİV   /   "+files.size+" seans   ·   "+sizeText(files.sumOf { it.length() }))
    Text("Otomatik silme · Kayıt yaşı",color=dim)
    Box {
        OutlinedButton(onClick={show=true}) { Text(policy.label()+"   ▾",color=Color.White) }
        DropdownMenu(expanded=show,onDismissRequest={show=false}) {
            Retention.entries.forEach { r ->
                DropdownMenuItem(text={Text(r.label())},onClick={show=false; if(r!=policy) pending=r})
            }
        }
    }
    pending?.let { choice ->
        AlertDialog(onDismissRequest={pending=null},title={Text(choice.label())},
            text={Text(if(choice==Retention.NEVER) "Otomatik silme kapanacak."
                else "Bu süreyi dolduran kayıtlar şimdi ve sonraki açılışlarda kalıcı olarak silinir.")},
            confirmButton={TextButton(onClick={
                ctx.getSharedPreferences("track",0).edit().putString("retention",choice.name).apply()
                policy=choice; pending=null; refresh++
                Library.io.execute { runCatching { ArchiveCleanup.schedule(ctx) } }
            }) {Text("Uygula")}},dismissButton={TextButton(onClick={pending=null}) {Text("Vazgeç")}})
    }
    if(files.isEmpty()) Text("Henüz kaydedilmiş GPS seansı yok.",color=dim)
    var limit by remember { mutableIntStateOf(25) }
    for (f in files.take(limit)) {
        val parts=f.nameWithoutExtension.split('_',limit=3)
        Column(Modifier.fillMaxWidth().background(panel).clickable {selected=f}.padding(14.dp)) {
            Text(circuitName(parts[1])+"   /   "+parts[2].replace("_"," + "),color=ice,fontWeight=FontWeight.Bold)
            Text(date.format(Date(parts[0].toLong()))+"   ·   "+sizeText(f.length()),color=Color.White)
            Text("▶  Tekrar oynat",color=lime,fontSize=13.sp)
        }
    }
    if (files.size>limit) TextButton(onClick={limit+=25}) { Text("Daha fazla kayıt",color=ice) }
}

@Composable
private fun ReplayView(file: File) {
    val data by produceState<Replay?>(null,file) {
        value=withContext(Library.dispatcher) { runCatching { TrackArchive.read(file) }.getOrElse { Replay(emptyList(),emptyList(),emptyList()) } }
    }
    val replay=data
    if (replay==null) { Text("Okunuyor…",color=dim); return }
    val frames=replay.frames
    if (frames.isEmpty()) { Text("Okunabilir örnek yok.",color=amber); return }
    val path=remember(file) { frames.map { it.lat to it.lon } }
    val duration=frames.last().ms
    var ms by remember(file) { mutableLongStateOf(0) }
    var playing by remember(file) { mutableStateOf(false) }
    var factor by remember { mutableIntStateOf(1) }
    LaunchedEffect(playing,factor) {
        var last=android.os.SystemClock.elapsedRealtime()
        while (playing && ms<duration) {
            delay(50)
            val now=android.os.SystemClock.elapsedRealtime()
            ms=min(duration,ms+(now-last)*factor)
            last=now
        }
        playing=false
    }
    val i=frames.binarySearchBy(ms) { it.ms }.let { if(it<0) (-it-2).coerceAtLeast(0) else it }
    val f=frames[i]
    Strip("REPLAY    "+clock(ms)+" / "+clock(duration)+"    "+sizeText(file.length()))
    Route(path,i)
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Button(onClick={ if(ms==duration) ms=0; playing=!playing },enabled=duration>0) {Text(if(playing) "Duraklat" else "Oynat")}
        OutlinedButton(onClick={factor=if(factor==4) 1 else factor*2}) {Text("$factor×",color=ice)}
    }
    Slider(value=ms.toFloat(),onValueChange={ms=it.toLong().coerceIn(0,duration)},valueRange=0f..max(1L,duration).toFloat())
    if(ms-f.ms>2500) Strip("GPS kesintisi",amber) else {
        Strip(fmt(f.speed?.times(3.6))+" km/h    ·    "+fmt(f.altitude)+" m    ·    ±"+fmt(f.accuracy.toDouble())+" m")
        Text("Uydu "+f.sats+"   ·   IMU "+f.accel+" m/s²   "+f.gyro+" rad/s",color=dim)
        if (f.lap>0) Text("TUR "+f.lap+"   "+(f.elapsed?.let { clock(it/1000000) } ?: "—")+"   Δ "+fmt(f.delta?.div(1e9),3)+" sn",color=lime)
        if (f.grade!=null) Text("Eğim %"+fmt(f.grade), color=dim)
    }
    for ((lap,item) in replay.laps) Strip("TUR "+lap+"    "+clock(item.lastLap!!/1000000)+if(item.valid) "" else "   Geçersiz",if(item.valid) lime else amber)
    if(replay.runs.isNotEmpty()) Strip("SEANS SONUÇLARI")
    for ((t,r) in replay.runs) {
        TextButton(onClick={ ms=t.coerceIn(0,duration) }) {Text("▶  "+clock(t),color=ice)}
        ResultRow(r)
    }
}
