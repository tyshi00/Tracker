package com.thelightphone.tracker

import com.thelightphone.sdk.EntryPoint
import com.thelightphone.sdk.LightEntryPoint
import com.thelightphone.sdk.SealedLightContext
import com.thelightphone.sdk.buildDatabase
import com.thelightphone.sdk.shared.LightServerData
import com.thelightphone.toolmanager.ClientLeafNode
import com.thelightphone.toolmanager.ClientToolManifest
import com.thelightphone.toolmanager.FileBrowserSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@EntryPoint
object ToolEntryPoint : LightEntryPoint {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun onToolCreate(serverData: StateFlow<LightServerData?>) {}

    override suspend fun onPushNotification(data: ByteArray) {}

    // Declares the one backup file LightOS's Tool Manager may read, so it gets included in the
    // device's normal backups. See docs/ for how this and onToolBackground work together.
    override fun getToolManagerManifest(): ClientToolManifest = ClientToolManifest(
        title = "Tracker",
        roots = listOf(
            ClientLeafNode(
                FileBrowserSpec(label = "Tracker backup", path = "backup"),
                canBeBackedUp = true,
            ),
        ),
    )

    override fun onToolBackground(context: SealedLightContext) {
        val sealedContext = context
        val repo = TrackerRepository.getInstance {
            sealedContext.buildDatabase(TrackerDatabase::class.java, "tracker.db")
        }
        backgroundScope.launch {
            repo.exportBackup(sealedContext.fileShare)
        }
    }
}
