package com.aura.aod.data

import android.app.Application
import com.aura.aod.shared.AuraLog
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VectorStatus(
    val connected: Boolean = false,
    val frameworkName: String = "",
    val frameworkVersion: String = "",
    val apiVersion: Int = 0,
    val hasSystemUiScope: Boolean = false,
    val hasRemoteCap: Boolean = false
)

class AuraApp : Application(), XposedServiceHelper.OnServiceListener {

    companion object {
        @Volatile
        var xposedService: XposedService? = null
            private set

        private val _vectorStatus = MutableStateFlow(VectorStatus())
        val vectorStatus: StateFlow<VectorStatus> = _vectorStatus.asStateFlow()

        fun refreshVectorStatus() {
            val svc = xposedService
            if (svc == null) {
                _vectorStatus.value = VectorStatus()
                return
            }
            val scopeList = try {
                svc.scope
            } catch (_: Throwable) {
                emptyList()
            }
            val hasRemote = try {
                (svc.frameworkProperties and XposedService.PROP_CAP_REMOTE) != 0L
            } catch (_: Throwable) {
                false
            }
            _vectorStatus.value = VectorStatus(
                connected = true,
                frameworkName = svc.frameworkName.orEmpty(),
                frameworkVersion = svc.frameworkVersion.orEmpty(),
                apiVersion = svc.apiVersion,
                hasSystemUiScope = scopeList.contains("com.android.systemui"),
                hasRemoteCap = hasRemote
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            XposedServiceHelper.registerListener(this)
        } catch (t: Throwable) {
            AuraLog.w("Failed registering XposedServiceHelper listener", t)
        }
    }

    override fun onServiceBind(service: XposedService) {
        xposedService = service
        refreshVectorStatus()
        AuraLog.i("Connected to ${service.frameworkName} v${service.frameworkVersion} (API ${service.apiVersion})")
        try {
            AuraPreferencesRepo.get(this).syncLocalToRemote(service)
        } catch (t: Throwable) {
            AuraLog.w("Failed syncing local preferences to remote store", t)
        }
    }

    override fun onServiceDied(service: XposedService) {
        if (xposedService === service) {
            xposedService = null
            refreshVectorStatus()
            AuraLog.w("Vector/XposedService binder disconnected")
        }
    }
}
