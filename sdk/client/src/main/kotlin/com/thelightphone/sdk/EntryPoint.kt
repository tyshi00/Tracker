package com.thelightphone.sdk

import androidx.annotation.Keep
import com.thelightphone.sdk.shared.LightServerData
import com.thelightphone.toolmanager.ClientToolManifest
import kotlinx.coroutines.flow.StateFlow

@Keep
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class EntryPoint

interface LightEntryPoint {
    suspend fun onToolCreate(serverData: StateFlow<LightServerData?>)

    suspend fun onPushNotification(data: ByteArray): Unit = Unit

    /** Declares which of this tool's files LightOS's Tool Manager may read for backups. */
    fun getToolManagerManifest(): ClientToolManifest? = null

    /**
     * Called when the tool is backgrounded (LightActivity.onPause), with a SealedLightContext
     * for building a database/file-share handle. Not part of the upstream SDK — added here as
     * a lightweight hook for writing the backup snapshot without needing to call it from every
     * individual save site.
     */
    fun onToolBackground(context: SealedLightContext): Unit = Unit

    val enablePushNotifications: Boolean
        get() = false
}
