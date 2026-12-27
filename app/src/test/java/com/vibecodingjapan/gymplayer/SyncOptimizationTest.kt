package com.vibecodingjapan.gymplayer

import com.vibecodingjapan.gymplayer.ui.localizeUiText
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncOptimizationTest {
  private fun sampleLocalMachine(
    id: String = "m1",
    updatedAt: Long = 1_700_000_000_000L,
    imageStorageUrl: String? = "gs://bucket/machines/m1.png",
    localImagePath: String? = "/data/files/machine-images/m1.png",
    imageMetadataHash: String = "abc123|1700000000000|4096",
    name: String = "チェストプレス",
  ) =
    MachineEntity(
      id = id,
      number = "1",
      name = name,
      bodyPart = "胸",
      icon = "🏋",
      targetSets = 3,
      defaultWeight = 40,
      imageStorageUrl = imageStorageUrl,
      localImagePath = localImagePath,
      updatedAt = updatedAt,
      nameZh = "坐姿推胸",
      nameEn = "Chest Press",
      nameKo = "체스트 프레스",
      bodyPartZh = "胸",
      bodyPartEn = "Chest",
      bodyPartKo = "가슴",
      category = "gym",
      description = "胸のマシン",
      descriptionZh = "胸部器械",
      descriptionEn = "Chest machine",
      descriptionKo = "가슴 머신",
      imageMetadataHash = imageMetadataHash,
    )

  private fun sampleRemoteMachine(
    id: String = "m1",
    updatedAt: Long = 1_700_000_000_000L,
    imageStorageUrl: String? = "gs://bucket/machines/m1.png",
    name: String = "チェストプレス",
  ) =
    RemoteMachineRecord(
      id = id,
      number = "1",
      name = name,
      bodyPart = "胸",
      icon = "🏋",
      targetSets = 3,
      defaultWeight = 40,
      imageStorageUrl = imageStorageUrl,
      updatedAt = updatedAt,
      nameZh = "坐姿推胸",
      nameEn = "Chest Press",
      nameKo = "체스트 프레스",
      bodyPartZh = "胸",
      bodyPartEn = "Chest",
      bodyPartKo = "가슴",
      category = "gym",
      description = "胸のマシン",
      descriptionZh = "胸部器械",
      descriptionEn = "Chest machine",
      descriptionKo = "가슴 머신",
    )

  @Test
  fun hasValidatedInternetRequiresBothInternetAndValidatedCapabilities() {
    assertTrue(hasValidatedInternet(hasInternet = true, hasValidated = true))
    assertFalse(hasValidatedInternet(hasInternet = true, hasValidated = false))
    assertFalse(hasValidatedInternet(hasInternet = false, hasValidated = true))
    assertFalse(hasValidatedInternet(hasInternet = false, hasValidated = false))
  }

  @Test
  fun planMachineSyncSkipsEverythingWhenLocalDataAndImageAreUpToDate() {
    val local = listOf(sampleLocalMachine())
    val remote = listOf(sampleRemoteMachine())

    val plan = planMachineSync(local, remote) { path -> path == "/data/files/machine-images/m1.png" }

    assertTrue(plan.isUpToDate)
    assertEquals(0, plan.downloadsNeeded)
    assertEquals(0, plan.metadataChecksNeeded)
    assertTrue(plan.deletedMachines.isEmpty())
    assertEquals(ImageSyncDecision.SKIP, plan.entries.single().imageDecision)
    assertFalse(plan.entries.single().needsPersistence)
  }

  @Test
  fun planMachineSyncDownloadsImageWhenLocalFileIsMissingOrEmpty() {
    val local = listOf(sampleLocalMachine())
    val remote = listOf(sampleRemoteMachine())

    val plan = planMachineSync(local, remote) { false }

    assertFalse(plan.isUpToDate)
    assertEquals(1, plan.downloadsNeeded)
    assertEquals(ImageSyncDecision.DOWNLOAD, plan.entries.single().imageDecision)
    assertTrue(plan.entries.single().needsPersistence)
  }

  @Test
  fun planMachineSyncDownloadsImageWhenStorageUrlChangesOrMachineIsNew() {
    val local = listOf(sampleLocalMachine(id = "m1", imageStorageUrl = "gs://bucket/old.png"))
    val remote =
      listOf(
        sampleRemoteMachine(id = "m1", imageStorageUrl = "gs://bucket/new.png"),
        sampleRemoteMachine(id = "m2", imageStorageUrl = "gs://bucket/m2.png"),
      )

    val plan = planMachineSync(local, remote) { true }

    assertFalse(plan.isUpToDate)
    assertEquals(2, plan.downloadsNeeded)
    assertEquals(ImageSyncDecision.DOWNLOAD, plan.entries[0].imageDecision)
    assertEquals(ImageSyncDecision.DOWNLOAD, plan.entries[1].imageDecision)
  }

  @Test
  fun planMachineSyncChecksMetadataOnlyWhenUpdatedAtIncreasesWithSameUrl() {
    val local = listOf(sampleLocalMachine(updatedAt = 1_700_000_000_000L))
    val remote = listOf(sampleRemoteMachine(updatedAt = 1_700_000_050_000L, name = "チェストプレス改"))

    val plan = planMachineSync(local, remote) { true }

    assertFalse(plan.isUpToDate)
    assertEquals(0, plan.downloadsNeeded)
    assertEquals(1, plan.metadataChecksNeeded)
    assertEquals(ImageSyncDecision.CHECK_METADATA, plan.entries.single().imageDecision)
    assertTrue(plan.entries.single().metadataChanged)
  }

  @Test
  fun metadataHashCheckSkipsImageDownloadWhenRemoteMetadataUnchanged() {
    val hash = buildImageMetadataHash("md5-xyz", 1_700_000_000_000L, 12_345L)
    assertFalse(shouldDownloadAfterMetadataCheck(localMetadataHash = hash, remoteMetadataHash = hash))
    assertTrue(
      shouldDownloadAfterMetadataCheck(
        localMetadataHash = hash,
        remoteMetadataHash = buildImageMetadataHash("md5-new", 1_700_000_099_000L, 12_500L),
      ),
    )
    assertTrue(shouldDownloadAfterMetadataCheck(localMetadataHash = "", remoteMetadataHash = hash))
  }

  @Test
  fun planMachineSyncClearsRemovedImagesAndDetectsDeletedMachines() {
    val local =
      listOf(
        sampleLocalMachine(id = "m1", imageStorageUrl = "gs://bucket/m1.png"),
        sampleLocalMachine(id = "m_deleted"),
      )
    val remote = listOf(sampleRemoteMachine(id = "m1", imageStorageUrl = null))

    val plan = planMachineSync(local, remote) { true }

    assertFalse(plan.isUpToDate)
    assertEquals(ImageSyncDecision.CLEAR, plan.entries.single().imageDecision)
    assertEquals(listOf("m_deleted"), plan.deletedMachines.map { it.id })
  }

  @Test
  fun planMachineSyncSkipsLegacyMachinesWithoutUpdatedAtWhenContentUnchanged() {
    val local = listOf(sampleLocalMachine(updatedAt = 0L))
    val remote = listOf(sampleRemoteMachine(updatedAt = 0L))

    val plan = planMachineSync(local, remote) { true }

    assertTrue(plan.isUpToDate)
    assertEquals(ImageSyncDecision.SKIP, plan.entries.single().imageDecision)
  }

  @Test
  fun autoUploadUploadsAllPendingWorkoutsWhenOnlineAndSignedIn() = runTest {
    val uploaded = mutableListOf<Pair<String, String>>()
    val synced = mutableListOf<String>()

    val outcome =
      executeAutoUploadPendingWorkouts(
        isOnline = { true },
        readSession = { UserSession(uid = "user-123", email = "a@b.com", loggedIn = true) },
        loadUnsyncedSessionIds = { listOf("s1", "s2") },
        uploadSession = { uid, id -> uploaded += uid to id },
        markSessionSynced = { id -> synced += id },
      )

    assertEquals(AutoUploadStatus.UPLOADED, outcome.status)
    assertEquals(2, outcome.uploadedCount)
    assertEquals(listOf("user-123" to "s1", "user-123" to "s2"), uploaded)
    assertEquals(listOf("s1", "s2"), synced)
  }

  @Test
  fun autoUploadSkipsGracefullyWhenOffline() = runTest {
    var uploadCalled = false

    val outcome =
      executeAutoUploadPendingWorkouts(
        isOnline = { false },
        readSession = { UserSession(uid = "user-123", loggedIn = true) },
        loadUnsyncedSessionIds = { listOf("s1") },
        uploadSession = { _, _ -> uploadCalled = true },
        markSessionSynced = {},
      )

    assertEquals(AutoUploadStatus.SKIPPED_OFFLINE, outcome.status)
    assertEquals(0, outcome.uploadedCount)
    assertFalse(uploadCalled)
  }

  @Test
  fun autoUploadSkipsWhenUserNotLoggedIn() = runTest {
    val outcome =
      executeAutoUploadPendingWorkouts(
        isOnline = { true },
        readSession = { UserSession(uid = "", loggedIn = false) },
        loadUnsyncedSessionIds = { listOf("s1") },
        uploadSession = { _, _ -> error("should not upload") },
        markSessionSynced = {},
      )

    assertEquals(AutoUploadStatus.SKIPPED_NOT_LOGGED_IN, outcome.status)
    assertEquals(0, outcome.uploadedCount)
  }

  @Test
  fun autoUploadHandlesFailureGracefullyAndLeavesFailedRecordPending() = runTest {
    val synced = mutableListOf<String>()
    val errors = mutableListOf<String>()

    val outcome =
      executeAutoUploadPendingWorkouts(
        isOnline = { true },
        readSession = { UserSession(uid = "user-123", loggedIn = true) },
        loadUnsyncedSessionIds = { listOf("s1", "s2") },
        uploadSession = { _, id ->
          if (id == "s2") throw RuntimeException("network timeout")
        },
        markSessionSynced = { id -> synced += id },
        onError = { id, _ -> errors += id },
      )

    assertEquals(AutoUploadStatus.FAILED, outcome.status)
    assertEquals(1, outcome.uploadedCount)
    assertEquals("network timeout", outcome.errorMessage)
    assertEquals(listOf("s1"), synced)
    assertEquals(listOf("s2"), errors)
  }

  @Test
  fun syncAndAutoUploadFeedbackStringsAreLocalized() {
    assertEquals("Data is already up to date.", localizeUiText("データは最新です。", AppLanguage.ENGLISH))
    assertEquals("数据已是最新。", localizeUiText("データは最新です。", AppLanguage.CHINESE))
    assertEquals("데이터가 이미 최신 상태입니다.", localizeUiText("データは最新です。", AppLanguage.KOREAN))
    assertEquals(
      "Workout saved and uploaded to cloud",
      localizeUiText("今日のトレーニングを保存しました（クラウド同期済み）", AppLanguage.ENGLISH),
    )
    assertEquals(
      "已保存今天的训练（当前离线，待联网后同步）",
      localizeUiText("今日のトレーニングを保存しました（オフラインのため未同期）", AppLanguage.CHINESE),
    )
  }
}
