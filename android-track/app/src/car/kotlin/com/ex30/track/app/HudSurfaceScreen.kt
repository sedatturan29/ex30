package com.ex30.track.app

import android.content.Context
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.app.Presentation
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Orta ekranın sürüşte açık kalan ekranı (EX30 Reader'daki DashScreen ile aynı yöntem):
 * şablonun çizim yüzeyine bir sanal ekran açılır, üzerine Presentation içinde Compose HUD konur.
 *
 * Pist modu kapalıyken yalnızca "Pist modu kapalı" yazısı görünür; HUD yalnızca pist seansında çizilir.
 * Temel işler (başlat/durdur) hem buradaki eylem çubuğunda hem tam uygulamada vardır.
 * Arabada denenmedi.
 */
class HudSurfaceScreen(ctx: CarContext) : Screen(ctx) {
    private val main = Handler(Looper.getMainLooper())
    private var vd: VirtualDisplay? = null
    private var pres: Presentation? = null
    private var owner: ViewTreeOwner? = null
    private val visibleArea = MutableStateFlow<Rect?>(null)
    private var surfaceSize = Rect()

    private val callback = object : SurfaceCallback {
        override fun onSurfaceAvailable(c: SurfaceContainer) { main.post { attach(c) } }
        override fun onSurfaceDestroyed(c: SurfaceContainer) { main.post { detach() } }
        override fun onVisibleAreaChanged(r: Rect) { visibleArea.value = Rect(r) }
        override fun onStableAreaChanged(r: Rect) {}
    }

    init {
        TrackSessionController.restoreSource(carContext)
        runCatching { carContext.getCarService(AppManager::class.java).setSurfaceCallback(callback) }
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { TrackSessionController.show(); invalidate() }
            override fun onStop(owner: LifecycleOwner) { TrackSessionController.hide() }
            override fun onDestroy(owner: LifecycleOwner) { detach() }
        })
    }

    override fun onGetTemplate(): Template {
        val running = TrackSessionController.running
        val source = TrackSessionController.settings.source
        val startLabel = when (source) {
            Source.GPS -> R.string.gps_start
            Source.GPS_IMU -> R.string.car_start_imu
            Source.SIM -> R.string.car_start_sim
        }
        val action = Action.Builder()
            .setTitle(carContext.getString(if (running) R.string.car_stop else startLabel))
            .setOnClickListener {
                if (running && TrackSessionController.running) TrackSessionController.stop()
                else if (!running && !TrackSessionController.running && source == TrackSessionController.settings.source) {
                    TrackSessionController.startSelected(carContext)?.let { reason ->
                        androidx.car.app.CarToast.makeText(carContext, carContext.getString(reason),
                            androidx.car.app.CarToast.LENGTH_LONG).show()
                    }
                }
                invalidate()
            }
            .build()
        return NavigationTemplate.Builder()
            .setActionStrip(ActionStrip.Builder().addAction(action).build())
            .build()
    }

    private fun attach(c: SurfaceContainer) {
        detach()
        val surface = c.surface ?: return
        if (c.width <= 0 || c.height <= 0) return
        try {
            val ctx: Context = carContext
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val display = dm.createVirtualDisplay(
                "ex30-track-hud", c.width, c.height, c.dpi, surface, DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
            )
            vd = display
            surfaceSize = Rect(0, 0, c.width, c.height)
            val p = Presentation(ctx, display.display)
            p.window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
            val o = ViewTreeOwner().also { owner = it }
            val view = ComposeView(p.context).apply {
                setViewTreeLifecycleOwner(o)
                setViewTreeSavedStateRegistryOwner(o)
                setContent { SurfaceContent(visibleArea, surfaceSize) }
            }
            p.setContentView(view)
            p.show()
            pres = p
            o.resume()
        } catch (t: Throwable) {
            detach()
        }
    }

    private fun detach() {
        owner?.destroy()
        owner = null
        runCatching { pres?.dismiss() }
        runCatching { vd?.release() }
        pres = null
        vd = null
    }
}

@Composable
private fun SurfaceContent(visibleArea: MutableStateFlow<Rect?>, full: Rect) {
    val hud by TrackSessionController.hud.collectAsState()
    val area by visibleArea.collectAsState()
    val density = LocalDensity.current
    // Şablonun eylem çubuğu ve sistem öğeleri görünür alanın dışında kalır: HUD yalnızca görünür alana çizilir
    val pad = area?.let { a ->
        with(density) {
            Modifier.padding(
                start = a.left.toDp(), top = a.top.toDp(),
                end = (full.width() - a.right).coerceAtLeast(0).toDp(),
                bottom = (full.height() - a.bottom).coerceAtLeast(0).toDp(),
            )
        }
    } ?: Modifier
    Box(Modifier.fillMaxSize().background(Color.Black).then(pad)) {
        val current = hud
        if (current != null) {
            SessionHud(current)
        } else {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.car_track_mode_off), color = Color.White, fontSize = 32.sp)
                Text(stringResource(R.string.car_track_mode_off_hint), color = Color(0xFF8E8E93), fontSize = 18.sp)
            }
        }
    }
}

/** Presentation içindeki ComposeView için yaşam döngüsü ve durum kaydı sahibi. */
private class ViewTreeOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    init { saved.performRestore(null) }
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    fun resume() { registry.currentState = Lifecycle.State.RESUMED }
    fun destroy() {
        if (registry.currentState.isAtLeast(Lifecycle.State.CREATED)) registry.currentState = Lifecycle.State.DESTROYED
    }
}
