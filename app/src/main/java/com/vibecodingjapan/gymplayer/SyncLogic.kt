package com.vibecodingjapan.gymplayer

import kotlinx.coroutines.CancellationException

enum class AutoUploadStatus {
  UPLOADED,
  SKIPPED_OFFLINE,
  SKIPPED_NOT_LOGGED_IN,
  NO_PENDING_RECORDS,
  FAILED,
}

data class AutoUploadOutcome(
  val status: AutoUploadStatus,
  val uploadedCount: Int = 0,
  val errorMessage: String? = null,
)

enum class ImageSyncDecision {
  SKIP,
  CHECK_METADATA,
  DOWNLOAD,
  CLEAR,
}

data class RemoteMachineRecord(
  val id: String,
  val number: String,
  val name: String,
  val bodyPart: String,
  val icon: String,
  val targetSets: Int,
  val defaultWeight: Int,
  val imageStorageUrl: String?,
  val updatedAt: Long,
  val nameZh: String = "",
  val nameEn: String = "",
  val nameKo: String = "",
  val bodyPartZh: String = "",
  val bodyPartEn: String = "",
  val bodyPartKo: String = "",
  val category: String = MachineCategory.GYM.code,
  val description: String = "",
  val descriptionZh: String = "",
  val descriptionEn: String = "",
  val descriptionKo: String = "",
) {
  fun toMachineEntity(localImagePath: String?, imageMetadataHash: String): MachineEntity =
    MachineEntity(
      id = id,
      number = number,
      name = name,
      bodyPart = bodyPart,
      icon = icon,
      targetSets = targetSets,
      defaultWeight = defaultWeight,
      imageStorageUrl = imageStorageUrl,
      localImagePath = localImagePath,
      updatedAt = updatedAt,
      nameZh = nameZh,
      nameEn = nameEn,
      nameKo = nameKo,
      bodyPartZh = bodyPartZh,
      bodyPartEn = bodyPartEn,
      bodyPartKo = bodyPartKo,
      category = category,
      description = description,
      descriptionZh = descriptionZh,
      descriptionEn = descriptionEn,
      descriptionKo = descriptionKo,
      imageMetadataHash = imageMetadataHash,
    )
}

data class MachineSyncEntry(
  val remote: RemoteMachineRecord,
  val existing: MachineEntity?,
  val metadataChanged: Boolean,
  val imageDecision: ImageSyncDecision,
) {
  val needsPersistence: Boolean
    get() =
      existing == null ||
        metadataChanged ||
        imageDecision == ImageSyncDecision.DOWNLOAD ||
        imageDecision == ImageSyncDecision.CHECK_METADATA ||
        (imageDecision == ImageSyncDecision.CLEAR && (!existing.localImagePath.isNullOrBlank() || existing.imageMetadataHash.isNotBlank()))
}

data class MachineSyncPlan(
  val entries: List<MachineSyncEntry>,
  val deletedMachines: List<MachineEntity>,
) {
  val isUpToDate: Boolean
    get() = deletedMachines.isEmpty() && entries.none { it.needsPersistence }

  val downloadsNeeded: Int
    get() = entries.count { it.imageDecision == ImageSyncDecision.DOWNLOAD }

  val metadataChecksNeeded: Int
    get() = entries.count { it.imageDecision == ImageSyncDecision.CHECK_METADATA }
}

internal fun hasValidatedInternet(hasInternet: Boolean, hasValidated: Boolean): Boolean =
  hasInternet && hasValidated

internal fun shouldAutoUploadWorkout(isOnline: Boolean, loggedIn: Boolean, uid: String): Boolean =
  isOnline && loggedIn && uid.isNotBlank()

internal fun buildImageMetadataHash(md5Hash: String?, updatedTimeMillis: Long, sizeBytes: Long): String =
  "${md5Hash.orEmpty()}|$updatedTimeMillis|$sizeBytes"

internal fun shouldDownloadAfterMetadataCheck(localMetadataHash: String, remoteMetadataHash: String): Boolean =
  localMetadataHash.isBlank() || remoteMetadataHash.isBlank() || localMetadataHash != remoteMetadataHash

internal fun hasMachineContentChanged(existing: MachineEntity, remote: RemoteMachineRecord): Boolean =
  existing.number != remote.number ||
    existing.name != remote.name ||
    existing.bodyPart != remote.bodyPart ||
    existing.icon != remote.icon ||
    existing.targetSets != remote.targetSets ||
    existing.defaultWeight != remote.defaultWeight ||
    existing.imageStorageUrl != remote.imageStorageUrl ||
    existing.updatedAt != remote.updatedAt ||
    existing.nameZh != remote.nameZh ||
    existing.nameEn != remote.nameEn ||
    existing.nameKo != remote.nameKo ||
    existing.bodyPartZh != remote.bodyPartZh ||
    existing.bodyPartEn != remote.bodyPartEn ||
    existing.bodyPartKo != remote.bodyPartKo ||
    existing.category != remote.category ||
    existing.description != remote.description ||
    existing.descriptionZh != remote.descriptionZh ||
    existing.descriptionEn != remote.descriptionEn ||
    existing.descriptionKo != remote.descriptionKo

internal fun decideImageSyncAction(
  existing: MachineEntity?,
  remote: RemoteMachineRecord,
  isLocalFileValid: (String) -> Boolean,
): ImageSyncDecision {
  val remoteUrl = remote.imageStorageUrl?.trim()?.ifBlank { null }
  if (remoteUrl == null) return ImageSyncDecision.CLEAR
  if (existing == null) return ImageSyncDecision.DOWNLOAD
  val localUrl = existing.imageStorageUrl?.trim()?.ifBlank { null }
  if (localUrl != remoteUrl) return ImageSyncDecision.DOWNLOAD
  val localPath = existing.localImagePath?.trim()?.ifBlank { null }
  if (localPath == null || !isLocalFileValid(localPath)) return ImageSyncDecision.DOWNLOAD

  if (remote.updatedAt > 0L && existing.updatedAt > 0L && remote.updatedAt <= existing.updatedAt) {
    return ImageSyncDecision.SKIP
  }
  if (remote.updatedAt == 0L && existing.updatedAt == 0L && !hasMachineContentChanged(existing, remote)) {
    return ImageSyncDecision.SKIP
  }
  return ImageSyncDecision.CHECK_METADATA
}

internal fun planMachineSync(
  localMachines: List<MachineEntity>,
  remoteMachines: List<RemoteMachineRecord>,
  isLocalFileValid: (String) -> Boolean,
): MachineSyncPlan {
  val localById = localMachines.associateBy { it.id }
  val remoteIds = remoteMachines.map { it.id }.toSet()
  val entries =
    remoteMachines.map { remote ->
      val existing = localById[remote.id]
      val metadataChanged = existing == null || hasMachineContentChanged(existing, remote)
      val imageDecision = decideImageSyncAction(existing, remote, isLocalFileValid)
      MachineSyncEntry(
        remote = remote,
        existing = existing,
        metadataChanged = metadataChanged,
        imageDecision = imageDecision,
      )
    }
  val deletedMachines = localMachines.filter { it.id !in remoteIds }
  return MachineSyncPlan(entries = entries, deletedMachines = deletedMachines)
}

internal suspend fun executeAutoUploadPendingWorkouts(
  isOnline: () -> Boolean,
  readSession: suspend () -> UserSession,
  loadUnsyncedSessionIds: suspend () -> List<String>,
  uploadSession: suspend (uid: String, sessionId: String) -> Unit,
  markSessionSynced: suspend (sessionId: String) -> Unit,
  onError: (sessionId: String, Throwable) -> Unit = { _, _ -> },
): AutoUploadOutcome {
  if (!isOnline()) {
    return AutoUploadOutcome(AutoUploadStatus.SKIPPED_OFFLINE)
  }
  val current = readSession()
  if (!shouldAutoUploadWorkout(isOnline = true, loggedIn = current.loggedIn, uid = current.uid)) {
    return AutoUploadOutcome(AutoUploadStatus.SKIPPED_NOT_LOGGED_IN)
  }
  val pendingIds = loadUnsyncedSessionIds()
  if (pendingIds.isEmpty()) {
    return AutoUploadOutcome(AutoUploadStatus.NO_PENDING_RECORDS)
  }

  var uploadedCount = 0
  for (sessionId in pendingIds) {
    try {
      uploadSession(current.uid, sessionId)
      markSessionSynced(sessionId)
      uploadedCount++
    } catch (t: Throwable) {
      if (t is CancellationException) throw t
      onError(sessionId, t)
      return AutoUploadOutcome(
        status = AutoUploadStatus.FAILED,
        uploadedCount = uploadedCount,
        errorMessage = t.message ?: t.javaClass.simpleName,
      )
    }
  }
  return AutoUploadOutcome(status = AutoUploadStatus.UPLOADED, uploadedCount = uploadedCount)
}
