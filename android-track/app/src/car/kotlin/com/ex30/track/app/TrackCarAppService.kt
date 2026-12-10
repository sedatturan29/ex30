package com.ex30.track.app

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/** Orta ekran şablon girişi. Kişisel kullanım: EX30 Reader'daki gibi tüm sunuculara izin verir. */
class TrackCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = HudSurfaceScreen(carContext)
    }
}
