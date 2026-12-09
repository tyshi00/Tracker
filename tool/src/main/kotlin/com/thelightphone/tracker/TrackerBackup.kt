package com.thelightphone.tracker

import com.thelightphone.sdk.LightFileShare
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A full snapshot of everything Tracker stores, written to the shared directory LightOS's
 * Tool Manager backs up (see ToolEntryPoint.getToolManagerManifest). Rewritten on every
 * background (LightActivity.onPause -> LightEntryPoint.onToolBackground), and read back once,
 * on first launch, if the local database is empty — which is the case right after a fresh
 * install (a normal update keeps the existing database; only a reinstall, e.g. after the
 * planned package rename, needs this).
 */
@Serializable
data class TrackerBackupData(
    val backupVersion: Int = 1,
    val exportedAt: String = "",
    val water: List<WaterEntry> = emptyList(),
    val steps: List<StepEntry> = emptyList(),
    val laps: List<LapEntry> = emptyList(),
    val distance: List<DistanceEntry> = emptyList(),
    val time: List<TimeEntry> = emptyList(),
    val sleep: List<SleepEntry> = emptyList(),
    val cycles: List<CycleEntry> = emptyList(),
    val cycleDaily: List<CycleDailyEntry> = emptyList(),
    val weight: List<WeightEntry> = emptyList(),
    val startingWeight: StartingWeightEntry? = null,
    val moods: List<MoodEntry> = emptyList(),
    val notes: List<NoteEntry> = emptyList(),
    val preferences: List<PreferenceEntry> = emptyList(),
)

private const val BACKUP_RELATIVE_PATH = "backup/tracker_data.json"
private val backupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Serializes the whole database to the shared backup file. Safe to call often — cheap. */
suspend fun TrackerRepository.exportBackup(fileShare: LightFileShare, force: Boolean = false) {
    // An empty database never overwrites an existing backup (e.g. right after "Reset all
    // data"), so the backup stays restorable. Manual "Export now" passes force = true.
    if (!force && !hasAnyData()) return
    val stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    val snapshot = snapshotForBackup().copy(exportedAt = stamp)
    fileShare.write(BACKUP_RELATIVE_PATH) { it.write(backupJson.encodeToString(snapshot)) }
}

/**
 * Restores a backup file left behind by a previous install of this tool, but only if the
 * database is currently empty — so this never overwrites data someone is already using, it
 * only recovers data after a fresh install (such as the one-time move to a renamed package).
 */
suspend fun TrackerRepository.importBackupIfNeeded(fileShare: LightFileShare) {
    if (!fileShare.exists(BACKUP_RELATIVE_PATH)) return
    if (hasAnyData()) return

    val snapshot = fileShare.read(BACKUP_RELATIVE_PATH) {
        backupJson.decodeFromString<TrackerBackupData>(it.readText())
    } ?: return

    restoreFromBackup(snapshot)
}

/** Timestamp of the last export, or null if no readable backup file exists. */
fun readBackupTimestamp(fileShare: LightFileShare): String? {
    if (!fileShare.exists(BACKUP_RELATIVE_PATH)) return null
    return try {
        fileShare.read(BACKUP_RELATIVE_PATH) {
            backupJson.decodeFromString<TrackerBackupData>(it.readText())
        }?.exportedAt?.ifEmpty { "unknown time" }
    } catch (e: Exception) {
        null
    }
}

/**
 * Manual restore: replaces ALL current data with the backup file's contents. Returns false
 * (leaving current data untouched) if the file is missing or unreadable.
 */
suspend fun TrackerRepository.restoreBackupReplacing(fileShare: LightFileShare): Boolean {
    if (!fileShare.exists(BACKUP_RELATIVE_PATH)) return false
    val snapshot = try {
        fileShare.read(BACKUP_RELATIVE_PATH) {
            backupJson.decodeFromString<TrackerBackupData>(it.readText())
        }
    } catch (e: Exception) {
        null
    } ?: return false
    resetAll()
    restoreFromBackup(snapshot)
    return true
}
