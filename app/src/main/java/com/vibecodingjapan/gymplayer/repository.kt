package com.vibecodingjapan.gymplayer

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.text.Normalizer

private val Context.sessionStore by preferencesDataStore("session")
private const val ACTIVE_WORKOUT_DRAFT_ID = "active"

class GymRepository(private val context: Context) {
  private val auth = FirebaseAuth.getInstance()
  private val firestore = FirebaseFirestore.getInstance()
  private val storage = FirebaseStorage.getInstance()
  private val db =
    Room.databaseBuilder(context, GymPlayerDatabase::class.java, "gymplayer.db")
      .fallbackToDestructiveMigration(false)
      .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
      .build()
  private val dao = db.dao()
  private val syncMutex = Mutex()
  private val uidKey = stringPreferencesKey("uid")
  private val emailKey = stringPreferencesKey("email")
  private val loggedInKey = booleanPreferencesKey("logged_in")
  private val lastSyncKey = longPreferencesKey("last_sync")
  private val machinesSyncWatermarkKey = longPreferencesKey("machines_sync_watermark")
  private val weightUnitKey = stringPreferencesKey("weight_unit")
  private val restVoiceVolumeKey = floatPreferencesKey("rest_voice_volume")
  private val restAlarmVolumeKey = floatPreferencesKey("rest_alarm_volume")
  private val languageCodeKey = stringPreferencesKey("language_code")
  private val languageDirtyKey = booleanPreferencesKey("language_dirty")

  val session: Flow<UserSession> =
    context.sessionStore.data.map { prefs ->
      UserSession(prefs[uidKey].orEmpty(), prefs[emailKey].orEmpty(), prefs[loggedInKey] == true, prefs[lastSyncKey] ?: 0)
    }

  val weightUnit: Flow<WeightUnit> =
    context.sessionStore.data.map { prefs ->
      runCatching { WeightUnit.valueOf(prefs[weightUnitKey] ?: WeightUnit.LB.name) }.getOrDefault(WeightUnit.LB)
    }

  val restVoiceVolume: Flow<Float> =
    context.sessionStore.data.map { prefs -> (prefs[restVoiceVolumeKey] ?: 1f).coerceIn(0.5f, 1f) }

  val restAlarmVolume: Flow<Float> =
    context.sessionStore.data.map { prefs -> (prefs[restAlarmVolumeKey] ?: 100f).coerceIn(50f, 100f) }

  val language: Flow<AppLanguage> =
    context.sessionStore.data.map { prefs -> AppLanguage.fromCode(prefs[languageCodeKey]) }

  val machines: Flow<List<Machine>> =
    dao.machines().map { rows ->
      rows.map {
        Machine(
          id = it.id,
          number = it.number,
          name = it.name,
          bodyPart = it.bodyPart,
          icon = it.icon,
          targetSets = it.targetSets,
          defaultWeight = it.defaultWeight,
          imageStorageUrl = it.imageStorageUrl,
          localImagePath = it.localImagePath,
          updatedAt = it.updatedAt,
          nameZh = it.nameZh,
          nameEn = it.nameEn,
          nameKo = it.nameKo,
          bodyPartZh = it.bodyPartZh,
          bodyPartEn = it.bodyPartEn,
          bodyPartKo = it.bodyPartKo,
          category = MachineCategory.fromCode(it.category),
          description = it.description,
          descriptionZh = it.descriptionZh,
          descriptionEn = it.descriptionEn,
          descriptionKo = it.descriptionKo,
        )
      }
    }

  val sessions: Flow<List<WorkoutSession>> =
    dao.workoutSessions().map { rows ->
      rows.map {
        WorkoutSession(
          id = it.id,
          uid = it.uid,
          date = LocalDate.parse(it.date),
          startedAt = LocalDateTime.parse(it.startedAt),
          endedAt = it.endedAt?.let(LocalDateTime::parse),
          systolic = it.systolic,
          diastolic = it.diastolic,
          pulse = it.pulse,
          bodyFatPercent = it.bodyFatPercent,
          muscleMassKg = it.muscleMassKg,
          bodyWaterPercent = it.bodyWaterPercent,
          weightKg = it.weightKg,
          bmi = it.bmi,
          basalMetabolism = it.basalMetabolism,
          visceralFat = it.visceralFat,
          synced = it.synced,
        )
      }
    }

  val savedSets: Flow<List<WorkoutSet>> =
    dao.allWorkoutSets().map { rows ->
      rows.map { WorkoutSet(it.id, it.sessionId, it.machineId, it.machineNumber, it.machineName, it.setIndex, it.weightKg, it.reps, LocalDateTime.parse(it.completedAt)) }
    }

  val activeWorkoutDraft: Flow<ActiveWorkoutDraft?> =
    dao.activeWorkoutDraft(ACTIVE_WORKOUT_DRAFT_ID).map { row ->
      row?.let {
        ActiveWorkoutDraft(
          selectedMachineIds = it.selectedMachineIds.split(",").filter(String::isNotBlank),
          selectedMachineId = it.selectedMachineId,
          bodyCheck = BodyCheck(it.systolic, it.diastolic, it.pulse),
          restDurationSeconds = it.restDurationSeconds,
        )
      }
    }

  val activeWorkoutDraftSets: Flow<List<WorkoutSet>> =
    dao.workoutSets(ACTIVE_WORKOUT_DRAFT_ID).map { rows ->
      rows.map { WorkoutSet(it.id, it.sessionId, it.machineId, it.machineNumber, it.machineName, it.setIndex, it.weightKg, it.reps, LocalDateTime.parse(it.completedAt)) }
    }

  val playlists: Flow<List<Playlist>> =
    dao.playlists().map { rows ->
      rows.map { Playlist(it.id, it.name, it.folderUri, it.createdAt) }
    }

  val allTracks: Flow<List<Track>> =
    dao.allTracks().map { rows ->
      rows.map { Track(it.id, it.playlistId, it.uri, it.title, it.artist, it.durationMs, it.orderIndex) }
    }

  fun tracks(playlistId: String): Flow<List<Track>> =
    dao.tracks(playlistId).map { rows ->
      rows.map { Track(it.id, it.playlistId, it.uri, it.title, it.artist, it.durationMs, it.orderIndex) }
    }

  suspend fun login(email: String, password: String): Result<UserSession> =
    runCatching {
      val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
      val uid = result.user?.uid ?: error("uid is empty")
      context.sessionStore.edit {
        it[uidKey] = uid
        it[emailKey] = email.trim()
        it[loggedInKey] = true
      }
      UserSession(uid, email.trim(), true)
    }

  suspend fun logout() {
    auth.signOut()
    context.sessionStore.edit {
      it[loggedInKey] = false
      it.remove(uidKey)
      it.remove(emailKey)
    }
  }

  suspend fun saveWorkout(session: WorkoutSession, sets: List<WorkoutSet>) {
    dao.upsertSession(session.toEntity())
    dao.upsertSets(sets.map { it.toEntity() })
  }

  suspend fun saveActiveWorkoutDraft(draft: ActiveWorkoutDraft, sets: List<WorkoutSet>) {
    dao.upsertActiveWorkoutDraft(draft.toEntity())
    dao.deleteWorkoutSetsForSession(ACTIVE_WORKOUT_DRAFT_ID)
    dao.upsertSets(sets.map { it.copy(sessionId = ACTIVE_WORKOUT_DRAFT_ID).toEntity() })
  }

  suspend fun clearActiveWorkoutDraft() {
    dao.deleteWorkoutSetsForSession(ACTIVE_WORKOUT_DRAFT_ID)
    dao.deleteActiveWorkoutDraft(ACTIVE_WORKOUT_DRAFT_ID)
  }

  suspend fun deleteWorkoutSet(setId: String) {
    dao.deleteWorkoutSet(setId)
  }

  suspend fun deleteWorkoutSession(sessionId: String) {
    val row = dao.workoutSessionById(sessionId)
    dao.upsertDeletedWorkoutSession(DeletedWorkoutSessionEntity(sessionId, row?.uid.orEmpty(), System.currentTimeMillis()))
    dao.deleteWorkoutSetsForSession(sessionId)
    dao.deleteWorkoutSession(sessionId)
  }

  suspend fun createPlaylist(name: String, folderUri: String, tracks: List<Track>) {
    val playlist = Playlist(name = name.ifBlank { "新しいプレイリスト" }, folderUri = folderUri)
    dao.upsertPlaylist(playlist.toEntity())
    dao.upsertTracks(tracks.mapIndexed { index, track -> track.copy(playlistId = playlist.id, orderIndex = index).toEntity() })
  }

  suspend fun reorderTracks(tracks: List<Track>) {
    dao.upsertTracks(tracks.mapIndexed { index, track -> track.copy(orderIndex = index).toEntity() })
  }

  suspend fun deletePlaylist(playlistId: String) {
    dao.deleteTracksForPlaylist(playlistId)
    dao.deletePlaylist(playlistId)
  }

  suspend fun setWeightUnit(unit: WeightUnit) {
    context.sessionStore.edit { it[weightUnitKey] = unit.name }
  }

  suspend fun setRestVoiceVolume(volume: Float) {
    context.sessionStore.edit { it[restVoiceVolumeKey] = volume.coerceIn(0.5f, 1f) }
  }

  suspend fun setRestAlarmVolume(volume: Float) {
    context.sessionStore.edit { it[restAlarmVolumeKey] = volume.coerceIn(50f, 100f) }
  }

  suspend fun setLanguage(language: AppLanguage, markDirty: Boolean = true) {
    context.sessionStore.edit {
      it[languageCodeKey] = language.code
      if (markDirty) it[languageDirtyKey] = true
    }
  }

  suspend fun sync(onProgress: (SyncProgress) -> Unit = {}): Result<String> =
    withContext(Dispatchers.IO) {
      syncMutex.withLock {
        runCatching {
          val tasks = listOf("通信確認", "ログイン確認", "言語設定同期", "クラウド削除", "未同期データ送信", "マシン情報取得", "マシン画像取得", "完了")
          fun progress(index: Int, task: String) = onProgress(SyncProgress((index + 1) / tasks.size.toFloat(), task, tasks.take(index + 1)))
          progress(0, "通信確認")
          if (!isOnline()) return@runCatching "オフラインです。ネットワークがありません。"
          progress(1, "ログイン確認")
          val current = session.first()
          require(current.loggedIn && current.uid.isNotBlank()) { "ログインしてください" }
          progress(2, "言語設定同期")
          val languageChanged = syncLanguagePreference(current.uid)
          progress(3, "クラウド削除")
          val deleted = dao.deletedWorkoutSessions()
          var deletedSessionsCount = 0
          for (row in deleted) {
            val uid = row.uid.ifBlank { current.uid }
            firestore.collection("users").document(uid).collection("workoutSessions").document(row.id).delete().await()
            dao.clearDeletedWorkoutSession(row.id)
            deletedSessionsCount++
          }
          progress(4, "未同期データ送信")
          val unsynced = dao.unsyncedSessions()
          var uploadedSessionsCount = 0
          for (row in unsynced) {
            val sets = dao.setsForSession(row.id)
            firestore.collection("users").document(current.uid).collection("workoutSessions").document(row.id)
              .set(row.toFirestoreMap() + mapOf("sets" to sets.map { it.toFirestoreMap() }))
              .await()
            dao.markSessionSynced(row.id)
            uploadedSessionsCount++
          }
          progress(5, "マシン情報取得")
          val machineSnapshot = firestore.collection("machines").get().await()
          val remoteMachines =
            machineSnapshot.documents.mapNotNull { doc ->
              val number = doc.machineNumberString() ?: return@mapNotNull null
              val name = doc.getString("name") ?: return@mapNotNull null
              RemoteMachineRecord(
                id = doc.id,
                number = number,
                name = name,
                bodyPart = doc.getString("bodyPart") ?: "",
                icon = doc.getString("icon") ?: "🏋",
                targetSets = (doc.getLong("targetSets") ?: 3).toInt(),
                defaultWeight = (doc.getLong("defaultWeight") ?: 40).toInt(),
                imageStorageUrl = doc.getString("imageStorageUrl")?.trim()?.ifBlank { null },
                updatedAt = doc.machineUpdatedAtMillis(),
                nameZh = doc.translation("zh-CN", "name"),
                nameEn = doc.translation("en", "name"),
                nameKo = doc.translation("ko", "name"),
                bodyPartZh = doc.translation("zh-CN", "bodyPart"),
                bodyPartEn = doc.translation("en", "bodyPart"),
                bodyPartKo = doc.translation("ko", "bodyPart"),
                category = MachineCategory.fromCode(doc.getString("category")).code,
                description = doc.translation("ja", "description").ifBlank { (doc.getString("description") ?: "").trim() },
                descriptionZh = doc.translation("zh-CN", "description"),
                descriptionEn = doc.translation("en", "description"),
                descriptionKo = doc.translation("ko", "description"),
              )
            }
          val localMachines = dao.allMachinesOnce()
          val plan = planMachineSync(localMachines, remoteMachines, ::isLocalImageFileValid)

          var downloadedImagesCount = 0
          val entitiesToUpsert =
            if (plan.downloadsNeeded > 0 || plan.metadataChecksNeeded > 0) {
              progress(6, "マシン画像取得")
              val semaphore = Semaphore(IMAGE_DOWNLOAD_CONCURRENCY)
              coroutineScope {
                plan.entries
                  .filter { it.needsPersistence }
                  .map { entry ->
                    async {
                      when (entry.imageDecision) {
                        ImageSyncDecision.SKIP -> {
                          entry.remote.toMachineEntity(
                            localImagePath = entry.existing?.localImagePath,
                            imageMetadataHash = entry.existing?.imageMetadataHash.orEmpty(),
                          )
                        }
                        ImageSyncDecision.CLEAR -> {
                          deleteLocalImageIfPresent(entry.existing?.localImagePath)
                          entry.remote.toMachineEntity(localImagePath = null, imageMetadataHash = "")
                        }
                        ImageSyncDecision.DOWNLOAD, ImageSyncDecision.CHECK_METADATA -> {
                          val remoteUrl = entry.remote.imageStorageUrl
                          if (remoteUrl.isNullOrBlank()) {
                            entry.remote.toMachineEntity(localImagePath = null, imageMetadataHash = "")
                          } else {
                            semaphore.withPermit {
                              val result =
                                syncMachineImage(
                                  machineId = entry.remote.id,
                                  imageStorageUrl = remoteUrl,
                                  existingLocalPath = entry.existing?.localImagePath,
                                  existingMetadataHash = entry.existing?.imageMetadataHash.orEmpty(),
                                  checkMetadataOnlyIfUnchanged = entry.imageDecision == ImageSyncDecision.CHECK_METADATA,
                                )
                              if (result.downloaded) downloadedImagesCount++
                              entry.remote.toMachineEntity(
                                localImagePath = result.localPath,
                                imageMetadataHash = result.metadataHash,
                              )
                            }
                          }
                        }
                      }
                    }
                  }
                  .awaitAll()
              }
            } else {
              plan.entries
                .filter { it.needsPersistence }
                .map { entry ->
                  when (entry.imageDecision) {
                    ImageSyncDecision.CLEAR -> {
                      deleteLocalImageIfPresent(entry.existing?.localImagePath)
                      entry.remote.toMachineEntity(localImagePath = null, imageMetadataHash = "")
                    }
                    else -> {
                      entry.remote.toMachineEntity(
                        localImagePath = entry.existing?.localImagePath,
                        imageMetadataHash = entry.existing?.imageMetadataHash.orEmpty(),
                      )
                    }
                  }
                }
            }

          if (plan.deletedMachines.isNotEmpty()) {
            plan.deletedMachines.forEach { deleteLocalImageIfPresent(it.localImagePath) }
            dao.deleteMachinesByIds(plan.deletedMachines.map { it.id })
          }
          if (entitiesToUpsert.isNotEmpty()) {
            dao.upsertMachines(entitiesToUpsert)
          }

          val maxRemoteUpdatedAt = remoteMachines.maxOfOrNull { it.updatedAt } ?: 0L
          context.sessionStore.edit {
            it[lastSyncKey] = System.currentTimeMillis()
            if (maxRemoteUpdatedAt > 0L) {
              it[machinesSyncWatermarkKey] = maxRemoteUpdatedAt
            }
          }
          progress(7, "完了")

          val hadAnyChanges =
            languageChanged ||
              deletedSessionsCount > 0 ||
              uploadedSessionsCount > 0 ||
              entitiesToUpsert.isNotEmpty() ||
              plan.deletedMachines.isNotEmpty() ||
              downloadedImagesCount > 0
          if (hadAnyChanges) {
            "同期しました。アップロードに成功しました。"
          } else {
            "データは最新です。"
          }
        }
      }
    }

  suspend fun autoUploadPendingWorkouts(): AutoUploadOutcome =
    withContext(Dispatchers.IO) {
      syncMutex.withLock {
        val outcome =
          executeAutoUploadPendingWorkouts(
            isOnline = ::isOnline,
            readSession = { session.first() },
            loadUnsyncedSessionIds = { dao.unsyncedSessions().map { it.id } },
            uploadSession = { uid, sessionId ->
              val row = dao.workoutSessionById(sessionId) ?: return@executeAutoUploadPendingWorkouts
              val sets = dao.setsForSession(sessionId)
              firestore.collection("users").document(uid).collection("workoutSessions").document(row.id)
                .set(row.toFirestoreMap() + mapOf("sets" to sets.map { it.toFirestoreMap() }))
                .await()
            },
            markSessionSynced = { sessionId -> dao.markSessionSynced(sessionId) },
            onError = { sessionId, error ->
              Log.w(TAG, "Auto-upload failed for workout session $sessionId; keeping local record pending", error)
            },
          )
        if (outcome.status == AutoUploadStatus.UPLOADED && outcome.uploadedCount > 0) {
          context.sessionStore.edit { prefs ->
            if ((prefs[lastSyncKey] ?: 0L) > 0L) {
              prefs[lastSyncKey] = System.currentTimeMillis()
            }
          }
          Log.d(TAG, "Auto-uploaded ${outcome.uploadedCount} workout session(s)")
        } else if (outcome.status == AutoUploadStatus.SKIPPED_OFFLINE) {
          Log.d(TAG, "Device offline; keeping saved workout pending for next sync")
        }
        outcome
      }
    }

  private suspend fun syncLanguagePreference(uid: String): Boolean {
    val prefs = context.sessionStore.data.first()
    val localLanguage = AppLanguage.fromCode(prefs[languageCodeKey])
    val localDirty = prefs[languageDirtyKey] == true
    val ref = firestore.collection("users").document(uid).collection("settings").document("app")
    val remote = ref.get().await()
    val remoteCode = remote.getString("languageCode")
    return if (shouldUploadLanguage(localDirty, remote.exists(), remoteCode)) {
      ref.set(mapOf("languageCode" to localLanguage.code, "updatedAt" to FieldValue.serverTimestamp())).await()
      context.sessionStore.edit { it[languageDirtyKey] = false }
      true
    } else {
      val resolvedRemote = AppLanguage.fromCode(remoteCode)
      val changed = resolvedRemote != localLanguage
      if (changed) {
        setLanguage(resolvedRemote, markDirty = false)
      }
      if (localDirty) {
        context.sessionStore.edit { it[languageDirtyKey] = false }
      }
      changed
    }
  }

  internal fun isOnline(): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network) ?: return false
    return hasValidatedInternet(
      hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
      hasValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
    )
  }

  private fun isLocalImageFileValid(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    val file = File(path)
    return file.exists() && file.isFile && file.length() > 0L
  }

  private fun deleteLocalImageIfPresent(path: String?) {
    if (path.isNullOrBlank()) return
    runCatching { File(path).takeIf { it.exists() }?.delete() }
  }

  private data class CachedImageResult(
    val localPath: String?,
    val metadataHash: String,
    val downloaded: Boolean,
  )

  private suspend fun syncMachineImage(
    machineId: String,
    imageStorageUrl: String,
    existingLocalPath: String?,
    existingMetadataHash: String,
    checkMetadataOnlyIfUnchanged: Boolean,
  ): CachedImageResult {
    for (ref in storageReferencesFromUrl(imageStorageUrl)) {
      val resolved =
        runCatching {
          val metadata = ref.metadata.await()
          val remoteHash = buildImageMetadataHash(metadata.md5Hash, metadata.updatedTimeMillis, metadata.sizeBytes)
          if (
            checkMetadataOnlyIfUnchanged &&
            isLocalImageFileValid(existingLocalPath) &&
            !shouldDownloadAfterMetadataCheck(existingMetadataHash, remoteHash)
          ) {
            return@runCatching CachedImageResult(
              localPath = existingLocalPath,
              metadataHash = remoteHash,
              downloaded = false,
            )
          }
          val extension = ref.name.substringAfterLast('.', "png").ifBlank { "png" }
          val imageDir = File(context.filesDir, "machine-images").apply { mkdirs() }
          val imageFile = File(imageDir, "$machineId.$extension")
          ref.getFile(imageFile).await()
          if (!existingLocalPath.isNullOrBlank() && existingLocalPath != imageFile.absolutePath) {
            deleteLocalImageIfPresent(existingLocalPath)
          }
          CachedImageResult(
            localPath = imageFile.absolutePath,
            metadataHash = remoteHash,
            downloaded = true,
          )
        }.getOrNull()
      if (resolved != null) return resolved
    }
    return CachedImageResult(
      localPath = existingLocalPath?.takeIf { isLocalImageFileValid(it) },
      metadataHash = existingMetadataHash,
      downloaded = false,
    )
  }

  private companion object {
    const val TAG = "GymRepository"
    const val IMAGE_DOWNLOAD_CONCURRENCY = 4
  }

  private fun storageReferencesFromUrl(imageStorageUrl: String): List<StorageReference> {
    val trimmed = imageStorageUrl.trim()
    if (!trimmed.startsWith("gs://")) return listOf(storage.getReferenceFromUrl(trimmed))
    val withoutScheme = trimmed.removePrefix("gs://")
    val slashIndex = withoutScheme.indexOf('/')
    require(slashIndex > 0 && slashIndex < withoutScheme.lastIndex) { "Invalid Firebase Storage URL: $imageStorageUrl" }
    val bucket = withoutScheme.substring(0, slashIndex)
    val rawPath = withoutScheme.substring(slashIndex + 1)
    val objectPath = Uri.decode(rawPath)
    val bucketRef = FirebaseStorage.getInstance("gs://$bucket").reference
    return listOf(
      objectPath,
      Normalizer.normalize(objectPath, Normalizer.Form.NFC),
      Normalizer.normalize(objectPath, Normalizer.Form.NFD),
    ).distinct().map { path -> bucketRef.child(path) }
  }
}

class AppViewModel(
  private val repository: GymRepository,
  private val elapsedRealtimeClock: () -> Long = { SystemClock.elapsedRealtime() },
  private val restTimerHost: RestTimerHost? = null,
) : androidx.lifecycle.ViewModel() {
  private val _state = MutableStateFlow(AppState())
  val state: StateFlow<AppState> = _state
  private var restTimerJob: Job? = null

  override fun onCleared() {
    restTimerJob?.cancel()
    super.onCleared()
  }

  init {
    viewModelScope.launch { repository.session.collect { session -> _state.update { it.copy(session = session, sessionLoaded = true) } } }
    viewModelScope.launch {
      repository.machines.collect { machines ->
        _state.update {
          it.copy(
            machines = machines,
            selectedMachine =
              machines.firstOrNull { machine -> machine.id == it.selectedMachine.id }
                ?: machines.firstOrNull { machine -> it.selectedWorkoutMachineIds.contains(machine.id) }
                ?: machines.firstOrNull()
                ?: it.selectedMachine,
          ).withPreviousMenuDefault()
        }
      }
    }
    viewModelScope.launch { repository.sessions.collect { sessions -> _state.update { it.copy(sessions = sessions).withPreviousMenuDefault() } } }
    viewModelScope.launch { repository.savedSets.collect { sets -> _state.update { it.copy(savedSets = sets).withPreviousMenuDefault() } } }
    viewModelScope.launch { repository.playlists.collect { playlists -> _state.update { it.copy(playlists = playlists) } } }
    viewModelScope.launch { repository.allTracks.collect { tracks -> _state.update { it.copy(tracks = tracks) } } }
    viewModelScope.launch {
      repository.weightUnit.collect { unit ->
        _state.update { current ->
          if (current.weightUnit == unit) current else current.copy(weightUnit = unit, trainingWeightInput = null)
        }
      }
    }
    viewModelScope.launch { repository.restVoiceVolume.collect { volume -> _state.update { it.copy(restVoiceVolume = volume) } } }
    viewModelScope.launch { repository.restAlarmVolume.collect { volume -> _state.update { it.copy(restAlarmVolume = volume) } } }
    viewModelScope.launch { repository.language.collect { language -> _state.update { it.copy(language = language) } } }
    viewModelScope.launch {
      combine(repository.activeWorkoutDraft, repository.activeWorkoutDraftSets) { draft, sets -> draft to sets }
        .collect { (draft, sets) -> restoreActiveWorkoutIfReady(draft, sets) }
    }
  }

  fun navigate(screen: Screen) {
    _state.update { current ->
      if (screen == Screen.TrainingMenu && current.hasActiveWorkout) {
        current.copy(screen = Screen.Training)
      } else {
        current.copy(screen = screen).withPreviousMenuDefault()
      }
    }
  }

  fun isNetworkAvailable(): Boolean = repository.isOnline()

  fun openWebStudio() {
    if (!repository.isOnline()) {
      _state.update {
        it.copy(
          offlineNoticeVisible = true,
          message = "この機能にはインターネット接続が必要です。ネットワーク環境のある場所でご利用ください。",
        )
      }
      return
    }
    _state.update { it.copy(offlineNoticeVisible = false, screen = Screen.WebStudio) }
  }

  fun dismissOfflineNotice() {
    _state.update { it.copy(offlineNoticeVisible = false) }
  }

  fun openTrainingMenu(category: MachineCategory) {
    _state.update { current ->
      if (!current.session.loggedIn) {
        current.copy(trainingMenuCategory = category, screen = Screen.Settings)
      } else if (current.hasActiveWorkout && current.trainingMenuCategory == category) {
        current.copy(screen = Screen.Training)
      } else {
        val keepSelection = current.workoutSets.isNotEmpty()
        current
          .copy(
            trainingMenuCategory = category,
            selectedWorkoutMachineIds = if (keepSelection) current.selectedWorkoutMachineIds else emptyList(),
            screen = Screen.TrainingMenu,
          )
          .withPreviousMenuDefault()
      }
    }
  }

  fun selectTrainingMenuCategory(category: MachineCategory) {
    _state.update { current ->
      if (current.trainingMenuCategory == category) {
        current
      } else {
        val keepSelection = current.workoutSets.isNotEmpty()
        current
          .copy(
            trainingMenuCategory = category,
            selectedWorkoutMachineIds = if (keepSelection) current.selectedWorkoutMachineIds else emptyList(),
          )
          .withPreviousMenuDefault()
      }
    }
  }

  fun prepareTrainingMenuDefaults() {
    _state.update { current ->
      if (current.screen == Screen.TrainingMenu) current.withPreviousMenuDefault() else current
    }
  }

  fun setBodyCheck(check: BodyCheck) {
    _state.update { it.copy(bodyCheck = check) }
    persistActiveWorkoutDraft()
  }

  fun setRestDurationSeconds(seconds: Int) {
    val restDuration = seconds.coerceIn(1, 999)
    _state.update { it.copy(restDurationSeconds = restDuration) }
    persistActiveWorkoutDraft()
  }

  fun selectMachine(machine: Machine) {
    _state.update { current ->
      if (current.selectedMachine.id == machine.id) {
        current
      } else {
        current.copy(
          selectedMachine = machine,
          trainingWeightInput = null,
          trainingRepsInput = "10",
        )
      }
    }
    persistActiveWorkoutDraft()
  }

  fun setTrainingWeightInput(weight: String) {
    _state.update { it.copy(trainingWeightInput = weight) }
  }

  fun setTrainingRepsInput(reps: String) {
    _state.update { it.copy(trainingRepsInput = reps) }
  }

  fun toggleWorkoutMachine(machine: Machine, checked: Boolean) {
    _state.update { current ->
      val selectedIds =
        if (checked) {
          (current.selectedWorkoutMachineIds + machine.id).distinct()
        } else {
          current.selectedWorkoutMachineIds - machine.id
        }
      current.copy(selectedWorkoutMachineIds = selectedIds)
    }
    persistActiveWorkoutDraft()
  }

  fun addWorkoutMachine(machine: Machine) {
    _state.update { current ->
      current.copy(
        selectedWorkoutMachineIds = (current.selectedWorkoutMachineIds + machine.id).distinct(),
        selectedMachine = machine,
        trainingWeightInput = null,
        trainingRepsInput = "10",
      )
    }
    persistActiveWorkoutDraft()
  }

  private fun restoreActiveWorkoutIfReady(draft: ActiveWorkoutDraft?, sets: List<WorkoutSet>) {
    if (draft == null || sets.isEmpty()) return
    _state.update { current ->
      if (current.hasActiveWorkout) {
        current
      } else {
        val selectedIds =
          draft.selectedMachineIds.ifEmpty { sets.map { it.machineId }.distinct() }
        if (selectedIds.isEmpty()) {
          current
        } else {
          val selectedMachine =
            current.machines.firstOrNull { it.id == draft.selectedMachineId }
              ?: current.machines.firstOrNull { it.id == selectedIds.first() }
              ?: current.selectedMachine
          current.copy(
            workoutSets = sets.map { it.copy(sessionId = ACTIVE_WORKOUT_DRAFT_ID) },
            selectedWorkoutMachineIds = selectedIds,
            selectedMachine = selectedMachine,
            bodyCheck = draft.bodyCheck,
            workoutStartedAt = sets.minOfOrNull { it.completedAt },
            restRemaining = 0,
            restEndElapsedRealtimeMs = null,
            restDurationSeconds = draft.restDurationSeconds,
            isRestAlarmRinging = false,
            resumeMusicAfterAlarm = false,
            screen = Screen.Training,
            message = "中断したトレーニングを復元しました",
          )
        }
      }
    }
  }

  private fun persistActiveWorkoutDraft(state: AppState = _state.value) {
    if (state.workoutSets.isEmpty()) return
    launchSafe {
      repository.saveActiveWorkoutDraft(
        ActiveWorkoutDraft(
          selectedMachineIds = state.selectedWorkoutMachineIds,
          selectedMachineId = state.selectedMachine.id,
          bodyCheck = state.bodyCheck,
          restDurationSeconds = state.restDurationSeconds,
        ),
        state.workoutSets,
      )
    }
  }

  fun startSelectedWorkout() {
    val current = _state.value
    val workoutMachines = current.workoutMachines
    if (workoutMachines.isEmpty()) {
      _state.update { it.copy(message = "今日トレーニングするマシンを選択してください") }
      return
    }
    stopRestTimerAndDismissHost(dismissAlert = true)
    _state.update {
      it.copy(
        workoutSets = emptyList(),
        workoutStartedAt = LocalDateTime.now(),
        selectedMachine = workoutMachines.first(),
        trainingWeightInput = null,
        trainingRepsInput = "10",
        restRemaining = 0,
        restEndElapsedRealtimeMs = null,
        restDurationSeconds = 50,
        isRestAlarmRinging = false,
        resumeMusicAfterAlarm = false,
        screen = Screen.BodyCheck,
      )
    }
  }

  fun togglePlay() {
    val wasResting = _state.value.isResting
    _state.update { it.applyPlayPauseCommand() }
    if (wasResting) {
      stopRestTimerAndDismissHost(dismissAlert = true)
    }
  }

  fun toggleNoMusicWorkoutMode() {
    setNoMusicWorkoutMode(!_state.value.noMusicWorkoutMode)
  }

  fun setNoMusicWorkoutMode(enabled: Boolean) {
    _state.update { it.applyNoMusicWorkoutMode(enabled) }
  }

  fun handleMediaPlayPauseCommand(playingWhenNotResting: Boolean? = null) {
    when (_state.value.resolveMediaPlayPauseAction(playingWhenNotResting)) {
      MediaControlAction.EXIT_REST_AND_START_WORKOUT -> {
        _state.update { it.applyPlayPauseCommand(playingWhenNotResting) }
        stopRestTimerAndDismissHost(dismissAlert = true)
      }
      MediaControlAction.COMPLETE_SET -> {
        completeSelectedSetFromMediaControl()
      }
      MediaControlAction.TOGGLE_OR_SET_MUSIC -> {
        _state.update { it.applyPlayPauseCommand(playingWhenNotResting) }
      }
      else -> Unit
    }
  }

  fun onExternalAudioFocusLoss() {
    _state.update { it.handleExternalAudioFocusLoss() }
  }

  fun setPlaying(playing: Boolean) {
    _state.update { current ->
      if (current.noMusicWorkoutMode || current.currentTrack == null) {
        current.copy(isPlaying = false)
      } else {
        current.copy(
          isPlaying = playing,
          resumeMusicAfterAlarm = if (current.restRemaining > 0 && !playing) false else current.resumeMusicAfterAlarm,
        )
      }
    }
  }

  fun cyclePlaybackMode() {
    _state.update { current ->
      val nextMode =
        when (current.playbackMode) {
          PlaybackMode.PlaylistLoop -> PlaybackMode.SingleLoop
          PlaybackMode.SingleLoop -> PlaybackMode.Shuffle
          PlaybackMode.Shuffle -> PlaybackMode.PlaylistLoop
        }
      val currentTrack = current.currentTrack
      if (nextMode == PlaybackMode.Shuffle && currentTrack != null) {
        val playlistTracks = current.tracks.filter { it.playlistId == currentTrack.playlistId }.sortedBy { it.orderIndex }
        current.copy(playbackMode = nextMode, playbackQueue = shuffledPlaylistTracks(playlistTracks, firstTrack = currentTrack))
      } else {
        current.copy(playbackMode = nextMode)
      }
    }
  }

  fun playTrack(track: Track) {
    _state.update { current ->
      val playlistTracks = current.tracks.filter { it.playlistId == track.playlistId }.sortedBy { it.orderIndex }
      val queue =
        if (current.playbackMode == PlaybackMode.Shuffle) {
          shuffledPlaylistTracks(playlistTracks, firstTrack = track)
        } else {
          playlistTracks
        }
      current.copy(currentTrack = track, currentPlaylistId = track.playlistId, playbackQueue = queue, noMusicWorkoutMode = false, isPlaying = true, playbackPositionMs = 0, playbackRequestId = current.playbackRequestId + 1, message = "再生中: ${track.title}")
    }
  }

  fun playPlaylist(playlistId: String, orderedTracks: List<Track> = emptyList()) {
    val playlistTracks = orderedTracks.ifEmpty { _state.value.tracks.filter { it.playlistId == playlistId }.sortedBy { it.orderIndex } }
    val queue = if (_state.value.playbackMode == PlaybackMode.Shuffle) shuffledPlaylistTracks(playlistTracks) else playlistTracks
    val first = queue.firstOrNull()
    if (first == null) {
      _state.update { it.copy(message = "プレイリストに曲がありません") }
      return
    }
    _state.update { it.copy(currentPlaylistId = playlistId, playbackQueue = queue, currentTrack = first, noMusicWorkoutMode = false, isPlaying = true, playbackPositionMs = 0, playbackRequestId = it.playbackRequestId + 1, message = "プレイリストを再生中") }
  }

  fun playNextTrack() {
    moveTrack(1)
  }

  fun playPreviousTrack() {
    moveTrack(-1)
  }

  fun handleMediaPreviousCommand() {
    when (_state.value.resolveMediaPreviousAction()) {
      MediaControlAction.EXIT_REST_AND_START_WORKOUT -> {
        _state.update { it.applyPlayPauseCommand(playingWhenNotResting = true) }
        stopRestTimerAndDismissHost(dismissAlert = true)
      }
      MediaControlAction.COMPLETE_SET -> {
        completeSelectedSetFromMediaControl()
      }
      MediaControlAction.PLAY_PREVIOUS_TRACK -> {
        playPreviousTrack()
      }
      else -> Unit
    }
  }

  fun handleMediaNextCommand() {
    when (_state.value.resolveMediaNextAction()) {
      MediaControlAction.EXIT_REST_AND_START_WORKOUT -> {
        _state.update { it.applyPlayPauseCommand(playingWhenNotResting = true) }
        stopRestTimerAndDismissHost(dismissAlert = true)
      }
      MediaControlAction.COMPLETE_SET -> {
        completeSelectedSetFromMediaControl()
      }
      MediaControlAction.PLAY_NEXT_TRACK -> {
        playNextTrack()
      }
      else -> Unit
    }
  }

  fun onTrackEnded() {
    _state.update { current ->
      when (current.playbackMode) {
        PlaybackMode.SingleLoop -> current.copy(isPlaying = true, playbackPositionMs = 0, playbackRequestId = current.playbackRequestId + 1)
        PlaybackMode.PlaylistLoop -> current.nextTrackState(offset = 1)
        PlaybackMode.Shuffle -> current.nextTrackState(offset = 1, reshuffleOnForwardWrap = true)
      }
    }
  }

  private fun moveTrack(offset: Int) {
    _state.update { current ->
      current.nextTrackState(offset = offset, reshuffleOnForwardWrap = current.playbackMode == PlaybackMode.Shuffle && offset > 0)
    }
  }

  private fun AppState.nextTrackState(offset: Int, reshuffleOnForwardWrap: Boolean = false): AppState {
    val playlistId = currentPlaylistId.ifBlank { currentTrack?.playlistId.orEmpty() }
    val playlistTracks = playbackQueue.takeIf { it.isNotEmpty() && it.all { track -> track.playlistId == playlistId } } ?: tracks.filter { it.playlistId == playlistId }.sortedBy { it.orderIndex }
    if (playlistTracks.isEmpty()) return this
    val currentIndex = playlistTracks.indexOfFirst { it.id == currentTrack?.id }.takeIf { it >= 0 } ?: 0
    val forwardWrap = offset > 0 && currentIndex + offset >= playlistTracks.size
    val shouldReshuffle = reshuffleOnForwardWrap && forwardWrap
    val queue =
      if (shouldReshuffle) {
        shuffledPlaylistTracks(tracks.filter { it.playlistId == playlistId }.sortedBy { it.orderIndex }, avoidFirstTrackId = currentTrack?.id)
      } else {
        playlistTracks
      }
    val nextIndex = if (shouldReshuffle) 0 else (currentIndex + offset + queue.size) % queue.size
    return copy(currentPlaylistId = playlistId, playbackQueue = queue, currentTrack = queue[nextIndex], isPlaying = true, playbackPositionMs = 0, playbackRequestId = playbackRequestId + 1)
  }

  private fun shuffledPlaylistTracks(tracks: List<Track>, firstTrack: Track? = null, avoidFirstTrackId: String? = null): List<Track> {
    if (tracks.size <= 1) return tracks
    if (firstTrack != null) return listOf(firstTrack) + tracks.filterNot { it.id == firstTrack.id }.shuffled()
    val shuffled = tracks.shuffled().toMutableList()
    if (avoidFirstTrackId != null && shuffled.firstOrNull()?.id == avoidFirstTrackId) {
      val swapIndex = shuffled.indexOfFirst { it.id != avoidFirstTrackId }
      if (swapIndex > 0) java.util.Collections.swap(shuffled, 0, swapIndex)
    }
    return shuffled
  }

  fun updatePlaybackProgress(positionMs: Long, durationMs: Long) {
    _state.update {
      it.copy(
        playbackPositionMs = positionMs.coerceAtLeast(0),
        playbackDurationMs = durationMs.takeIf { duration -> duration > 0 } ?: it.currentTrack?.durationMs ?: 0,
      )
    }
  }

  fun deletePlaylist(playlistId: String) {
    launchSafe {
      repository.deletePlaylist(playlistId)
      _state.update { current ->
        if (current.currentPlaylistId == playlistId) {
          current.copy(currentPlaylistId = "", playbackQueue = emptyList(), currentTrack = null, isPlaying = false, playbackPositionMs = 0, playbackDurationMs = 0, message = "プレイリストを削除しました")
        } else {
          current.copy(message = "プレイリストを削除しました")
        }
      }
    }
  }

  fun completeSet(weight: Int, reps: Int, restSeconds: Int = 50) {
    val machine = _state.value.selectedMachine
    val nextSet = _state.value.workoutSets.count { it.machineId == machine.id } + 1
    if (nextSet > machine.targetSets) return
    val set = WorkoutSet(sessionId = ACTIVE_WORKOUT_DRAFT_ID, machineId = machine.id, machineNumber = machine.number, machineName = machine.name, setIndex = nextSet, weightKg = displayWeightToLb(weight, _state.value.weightUnit), reps = reps)
    val restDuration = restSeconds.coerceIn(1, 999)
    val startsRest = nextSet < machine.targetSets
    val deadlineMs = if (startsRest) elapsedRealtimeClock() + restDuration * 1000L else null
    var updatedState = _state.value
    _state.update {
      val updatedSets = it.workoutSets + set
      it.copy(
        workoutSets = updatedSets,
        restRemaining = if (startsRest) restDuration else 0,
        restEndElapsedRealtimeMs = deadlineMs,
        restDurationSeconds = restDuration,
        isRestAlarmRinging = false,
        resumeMusicAfterAlarm = startsRest && it.isPlaying,
        isPlaying = it.isPlaying,
        restStartAnnouncementId = if (startsRest) it.restStartAnnouncementId + 1 else it.restStartAnnouncementId,
        workoutCompleteAnnouncementId = if (startsRest) it.workoutCompleteAnnouncementId else it.workoutCompleteAnnouncementId + 1,
        workoutCompleteSetCount = if (startsRest) it.workoutCompleteSetCount else updatedSets.size,
      ).also { next -> updatedState = next }
    }
    if (startsRest && deadlineMs != null) {
      startRestTicker()
      restTimerHost?.scheduleBackgroundRest(
        deadlineElapsedMs = deadlineMs,
        totalSeconds = restDuration,
        language = updatedState.language,
        voiceVolume = updatedState.restVoiceVolume,
        alarmVolume = updatedState.restAlarmVolume,
      )
    } else {
      stopRestTimerAndDismissHost(dismissAlert = true)
    }
    persistActiveWorkoutDraft()
  }

  fun updateWorkoutSet(setId: String, weight: Int, reps: Int) {
    var updatedState: AppState? = null
    _state.update { current ->
      val updatedSets =
        current.workoutSets.map { set ->
          if (set.id == setId) {
            set.copy(weightKg = displayWeightToLb(weight, current.weightUnit), reps = reps)
          } else {
            set
          }
        }
      current.copy(workoutSets = updatedSets).also { updatedState = it }
    }
    updatedState?.let(::persistActiveWorkoutDraft)
  }

  private fun completeSelectedSetFromMediaControl(): Boolean {
    val current = _state.value
    if (!current.canCompleteSetFromMediaButton()) return false

    completeSet(
      weight = current.currentTrainingWeight(),
      reps = current.currentTrainingReps(),
      restSeconds = current.restDurationSeconds,
    )
    return true
  }

  fun tickRest() {
    _state.update { it.applyRestTick() }
  }

  fun syncRestTimerNow(notifyHost: Boolean = true) {
    var expiredTriggerKey: Long? = null
    var expiredState: AppState? = null
    _state.update { current ->
      val deadlineBefore = current.restEndElapsedRealtimeMs ?: return@update current
      val updated = current.syncRestTimerWithClock(elapsedRealtimeClock())
      if (!current.isRestAlarmRinging && updated.isRestAlarmRinging) {
        expiredTriggerKey = deadlineBefore
        expiredState = updated
      }
      updated
    }
    val triggerKey = expiredTriggerKey
    val finalState = expiredState
    if (triggerKey != null && finalState != null) {
      restTimerJob?.cancel()
      restTimerJob = null
      if (notifyHost) {
        restTimerHost?.triggerRestEndInterruption(
          triggerKey = triggerKey,
          language = finalState.language,
          voiceVolume = finalState.restVoiceVolume,
          alarmVolume = finalState.restAlarmVolume,
        )
      }
    }
  }

  private fun startRestTicker() {
    restTimerJob?.cancel()
    restTimerJob =
      viewModelScope.launch {
        while (isActive && _state.value.restEndElapsedRealtimeMs != null) {
          syncRestTimerNow()
          if (_state.value.restEndElapsedRealtimeMs == null) break
          delay(250L)
        }
      }
  }

  private fun stopRestTimerAndDismissHost(dismissAlert: Boolean) {
    restTimerJob?.cancel()
    restTimerJob = null
    if (dismissAlert) {
      restTimerHost?.dismissRestEndInterruption()
    } else {
      restTimerHost?.cancelBackgroundRest()
    }
  }

  fun endRestOrStopAlarm() {
    _state.update {
      if (it.isRestAlarmRinging) {
        it.copy(
          restRemaining = 0,
          restEndElapsedRealtimeMs = null,
          isRestAlarmRinging = false,
          isPlaying = it.resumeMusicAfterAlarm,
          resumeMusicAfterAlarm = false,
        )
      } else {
        it.copy(restRemaining = 0, restEndElapsedRealtimeMs = null, resumeMusicAfterAlarm = false)
      }
    }
    stopRestTimerAndDismissHost(dismissAlert = true)
  }

  fun saveFinishedWorkout(result: BodyResult) {
    launchSafe {
      val current = state.value
      val endedAt = LocalDateTime.now()
      val startedAt = current.workoutStartedAt ?: current.workoutSets.minOfOrNull { it.completedAt } ?: endedAt
      val session =
        WorkoutSession(
          uid = current.session.uid.ifBlank { "local" },
          date = startedAt.toLocalDate(),
          startedAt = startedAt,
          systolic = current.bodyCheck.systolic,
          diastolic = current.bodyCheck.diastolic,
          pulse = current.bodyCheck.pulse,
          endedAt = endedAt,
          weightKg = result.weightKg.toDoubleOrNull(),
          bodyFatPercent = result.bodyFatPercent.toDoubleOrNull(),
          muscleMassKg = result.muscleMassKg.toDoubleOrNull(),
          bodyWaterPercent = result.bodyWaterPercent.toDoubleOrNull(),
          bmi = result.bmi.toDoubleOrNull(),
          basalMetabolism = result.basalMetabolism.toDoubleOrNull(),
          visceralFat = result.visceralFat.toDoubleOrNull(),
      )
      repository.saveWorkout(session, current.workoutSets.map { it.copy(sessionId = session.id) })
      repository.clearActiveWorkoutDraft()
      stopRestTimerAndDismissHost(dismissAlert = true)
      _state.update { it.copy(workoutSets = emptyList(), workoutStartedAt = null, selectedWorkoutMachineIds = emptyList(), restRemaining = 0, restEndElapsedRealtimeMs = null, isRestAlarmRinging = false, resumeMusicAfterAlarm = false, noMusicWorkoutMode = false, message = "今日のトレーニングを保存しました", screen = Screen.History) }
      triggerAutoUploadWorkout(isEdit = false)
    }
  }

  private fun triggerAutoUploadWorkout(isEdit: Boolean) {
    launchSafe {
      val outcome = repository.autoUploadPendingWorkouts()
      val feedback =
        when (outcome.status) {
          AutoUploadStatus.UPLOADED ->
            if (isEdit) "履歴を更新しました（クラウド同期済み）" else "今日のトレーニングを保存しました（クラウド同期済み）"
          AutoUploadStatus.SKIPPED_OFFLINE ->
            if (isEdit) null else "今日のトレーニングを保存しました（オフラインのため未同期）"
          AutoUploadStatus.FAILED ->
            if (isEdit) null else "今日のトレーニングを保存しました（自動アップロード保留中）"
          AutoUploadStatus.SKIPPED_NOT_LOGGED_IN, AutoUploadStatus.NO_PENDING_RECORDS -> null
        }
      if (feedback != null) {
        _state.update { it.copy(message = feedback) }
      }
    }
  }

  fun login(email: String, password: String) {
    launchSafe {
      repository.login(email, password)
        .onSuccess {
          _state.update { it.copy(message = "ログインしました", screen = Screen.Home) }
        }
        .onFailure { _state.update { it.copy(message = "ログインできませんでした") } }
    }
  }

  fun logout() {
    launchSafe {
      repository.logout()
      _state.update { it.copy(message = "ログアウトしました") }
    }
  }

  fun sync() {
    launchSafe {
      val allTasks = listOf("通信確認", "ログイン確認", "言語設定同期", "クラウド削除", "未同期データ送信", "マシン情報取得", "マシン画像取得", "完了")
      _state.update {
        it.copy(
          syncDialog = SyncDialogState(visible = true, processing = true, title = "処理中", message = "同期を開始しました", progress = 0f, tasks = allTasks, currentTask = allTasks.first()),
        )
      }
      repository.sync { progress ->
        _state.update {
          it.copy(
            syncDialog =
              SyncDialogState(
                visible = true,
                processing = true,
                title = "処理中",
                message = progress.currentTask,
                progress = progress.progress,
                tasks = progress.tasks,
                currentTask = progress.currentTask,
              ),
          )
        }
      }.onSuccess { message ->
        _state.update {
          it.copy(syncDialog = SyncDialogState(visible = true, processing = false, title = "同期完了", message = message, progress = 1f, tasks = allTasks, currentTask = "完了"))
        }
      }.onFailure {
        _state.update {
          it.copy(syncDialog = SyncDialogState(visible = true, processing = false, title = "同期失敗", message = "同期できませんでした", progress = 1f, tasks = allTasks, currentTask = "失敗"))
        }
      }
    }
  }

  fun dismissSyncDialog() {
    _state.update { it.copy(syncDialog = null) }
  }

  fun setWeightUnit(unit: WeightUnit) {
    launchSafe { repository.setWeightUnit(unit) }
  }

  fun setRestVoiceVolume(volume: Float) {
    launchSafe { repository.setRestVoiceVolume(volume) }
  }

  fun setRestAlarmVolume(volume: Float) {
    launchSafe { repository.setRestAlarmVolume(volume) }
  }

  fun setLanguage(language: AppLanguage) {
    launchSafe { repository.setLanguage(language) }
  }

  fun deleteWorkoutSet(setId: String) {
    launchSafe {
      repository.deleteWorkoutSet(setId)
      _state.update { it.copy(message = "運動記録を削除しました") }
    }
  }

  fun deleteWorkoutSession(sessionId: String) {
    launchSafe {
      repository.deleteWorkoutSession(sessionId)
      _state.update { it.copy(message = "ワークアウトを削除しました") }
    }
  }

  fun editWorkoutSession(sessionId: String) {
    _state.update { it.copy(historyEditSessionId = sessionId, screen = Screen.HistoryEdit) }
  }

  fun cancelHistoryEdit() {
    _state.update { it.copy(historyEditSessionId = "", screen = Screen.History) }
  }

  fun saveHistoryEdit(session: WorkoutSession, sets: List<WorkoutSet>) {
    launchSafe {
      repository.saveWorkout(session.copy(synced = false), sets)
      _state.update { it.copy(historyEditSessionId = "", message = "履歴を更新しました", screen = Screen.History) }
      triggerAutoUploadWorkout(isEdit = true)
    }
  }

  fun createPlaylistFromFolder(name: String, folderUri: String, tracks: List<Track>) {
    launchSafe {
      repository.createPlaylist(name, folderUri, tracks)
      _state.update { it.copy(message = "${tracks.size}曲を読み込みました") }
    }
  }

  fun saveTrackOrder(tracks: List<Track>) {
    launchSafe {
      repository.reorderTracks(tracks)
      _state.update { it.copy(message = "曲順を保存しました") }
    }
  }
}

data class AppState(
  val session: UserSession = UserSession(),
  val sessionLoaded: Boolean = false,
  val machines: List<Machine> = emptyList(),
  val sessions: List<WorkoutSession> = emptyList(),
  val savedSets: List<WorkoutSet> = emptyList(),
  val playlists: List<Playlist> = emptyList(),
  val tracks: List<Track> = emptyList(),
  val currentPlaylistId: String = "",
  val playbackQueue: List<Track> = emptyList(),
  val currentTrack: Track? = null,
  val playbackRequestId: Int = 0,
  val playbackPositionMs: Long = 0,
  val playbackDurationMs: Long = 0,
  val playbackMode: PlaybackMode = PlaybackMode.PlaylistLoop,
  val screen: Screen = Screen.Home,
  val trainingMenuCategory: MachineCategory = MachineCategory.GYM,
  val historyEditSessionId: String = "",
  val bodyCheck: BodyCheck = BodyCheck(),
  val message: String = "",
  val offlineNoticeVisible: Boolean = false,
  val syncDialog: SyncDialogState? = null,
  val weightUnit: WeightUnit = WeightUnit.LB,
  val restVoiceVolume: Float = 1f,
  val restAlarmVolume: Float = 100f,
  val language: AppLanguage = AppLanguage.JAPANESE,
  val workoutSets: List<WorkoutSet> = emptyList(),
  val workoutStartedAt: LocalDateTime? = null,
  val selectedWorkoutMachineIds: List<String> = emptyList(),
  val selectedMachine: Machine = Machine("none", "", "", "", "", 0, 0),
  val trainingWeightInput: String? = null,
  val trainingRepsInput: String = "10",
  val restRemaining: Int = 0,
  val restEndElapsedRealtimeMs: Long? = null,
  val restDurationSeconds: Int = 50,
  val restStartAnnouncementId: Int = 0,
  val restEndAnnouncementId: Int = 0,
  val workoutCompleteAnnouncementId: Int = 0,
  val workoutCompleteSetCount: Int = 0,
  val isRestAlarmRinging: Boolean = false,
  val resumeMusicAfterAlarm: Boolean = false,
  val noMusicWorkoutMode: Boolean = false,
  val isPlaying: Boolean = false,
) {
  val workoutMachines: List<Machine>
    get() = machines.filter { selectedWorkoutMachineIds.contains(it.id) }

  val machinesForActiveCategory: List<Machine>
    get() = machines.filter { it.category == trainingMenuCategory }

  val gymMachinesCount: Int
    get() = machines.count { it.category == MachineCategory.GYM }

  val homeMachinesCount: Int
    get() = machines.count { it.category == MachineCategory.HOME }

  val hasActiveWorkout: Boolean
    get() = selectedWorkoutMachineIds.isNotEmpty() || workoutSets.isNotEmpty()

  val hasCompletedWorkoutToday: Boolean
    get() = sessions.any { it.date == LocalDate.now() }
}

internal fun AppState.currentTrainingWeight(): Int =
  trainingWeightInput?.let { it.toIntOrNull() ?: 0 }
    ?: displayWeightFromLb(defaultWeightLbForMachine(selectedMachine, sessions, savedSets), weightUnit)

internal fun AppState.currentTrainingReps(): Int = trainingRepsInput.toIntOrNull() ?: 0

private fun AppState.withPreviousMenuDefault(): AppState {
  if (screen != Screen.TrainingMenu) return this
  if (selectedWorkoutMachineIds.isNotEmpty() || workoutSets.isNotEmpty()) return this
  val categoryMachines = machinesForActiveCategory
  if (categoryMachines.isEmpty()) return this
  val categoryIds = categoryMachines.map { it.id }.toSet()
  val lastSession =
    sessions
      .sortedByDescending { it.startedAt }
      .firstOrNull { session -> savedSets.any { it.sessionId == session.id && it.machineId in categoryIds } }
      ?: return this
  val previousMachineIds =
    savedSets
      .filter { it.sessionId == lastSession.id && it.machineId in categoryIds }
      .map { it.machineId }
      .distinct()
  if (previousMachineIds.isEmpty()) return this
  val firstMachine = categoryMachines.firstOrNull { it.id == previousMachineIds.first() } ?: selectedMachine
  return copy(selectedWorkoutMachineIds = previousMachineIds, selectedMachine = firstMachine)
}

private fun androidx.lifecycle.ViewModel.launchSafe(block: suspend () -> Unit) {
  viewModelScope.launch { block() }
}

private fun Machine.toEntity() =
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
    category = category.code,
    description = description,
    descriptionZh = descriptionZh,
    descriptionEn = descriptionEn,
    descriptionKo = descriptionKo,
  )
private fun Playlist.toEntity() = PlaylistEntity(id, name, folderUri, createdAt)
private fun Track.toEntity() = TrackEntity(id, playlistId, uri, title, artist, durationMs, orderIndex)
private fun ActiveWorkoutDraft.toEntity() =
  ActiveWorkoutDraftEntity(
    id = ACTIVE_WORKOUT_DRAFT_ID,
    selectedMachineIds = selectedMachineIds.joinToString(","),
    selectedMachineId = selectedMachineId,
    systolic = bodyCheck.systolic,
    diastolic = bodyCheck.diastolic,
    pulse = bodyCheck.pulse,
    restDurationSeconds = restDurationSeconds,
    updatedAt = System.currentTimeMillis(),
  )
private fun WorkoutSession.toEntity() =
  WorkoutSessionEntity(
    id,
    uid,
    date.toString(),
    startedAt.toString(),
    endedAt?.toString(),
    systolic,
    diastolic,
    pulse,
    bodyFatPercent,
    muscleMassKg,
    bodyWaterPercent,
    weightKg,
    bmi,
    basalMetabolism,
    visceralFat,
    synced,
  )
private fun WorkoutSet.toEntity() = WorkoutSetEntity(id, sessionId, machineId, machineNumber, machineName, setIndex, weightKg, reps, completedAt.toString())

private fun WorkoutSessionEntity.toFirestoreMap() =
  mapOf(
    "uid" to uid,
    "date" to date,
    "startedAt" to startedAt,
    "endedAt" to endedAt,
    "systolic" to systolic,
    "diastolic" to diastolic,
    "pulse" to pulse,
    "weightKg" to weightKg,
    "bodyFatPercent" to bodyFatPercent,
    "muscleMassKg" to muscleMassKg,
    "bodyWaterPercent" to bodyWaterPercent,
    "bmi" to bmi,
    "basalMetabolism" to basalMetabolism,
    "visceralFat" to visceralFat,
    "syncedAt" to System.currentTimeMillis(),
  )

private fun WorkoutSetEntity.toFirestoreMap() =
  mapOf("machineId" to machineId, "machineNumber" to machineNumber, "machineName" to machineName, "setIndex" to setIndex, "weightLb" to weightKg, "storedWeightUnit" to WeightUnit.LB.label, "reps" to reps, "completedAt" to completedAt)

private fun com.google.firebase.firestore.DocumentSnapshot.machineNumberString(): String? =
  when (val value = get("number")) {
    is String -> value.trim().ifBlank { null }
    is Number -> value.toLong().toString()
    else -> null
  }

private fun com.google.firebase.firestore.DocumentSnapshot.machineUpdatedAtMillis(): Long =
  when (val value = get("updatedAt")) {
    is Number -> value.toLong()
    is com.google.firebase.Timestamp -> value.toDate().time
    else -> 0L
  }

private fun com.google.firebase.firestore.DocumentSnapshot.translation(languageCode: String, field: String): String {
  val translations = get("translations") as? Map<*, *> ?: return ""
  val language = translations[languageCode] as? Map<*, *> ?: return ""
  return (language[field] as? String).orEmpty().trim()
}
