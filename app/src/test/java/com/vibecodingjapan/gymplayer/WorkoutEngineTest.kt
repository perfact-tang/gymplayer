package com.vibecodingjapan.gymplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class WorkoutEngineTest {
  @Test
  fun machineDefaultsToThreeSets() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋")
    val state = TrainingMachineState(machine)

    assertEquals(3, state.machine.targetSets)
    assertEquals(1, state.activeSet)
  }

  @Test
  fun completedSetAdvancesHistory() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋")
    val set = WorkoutSet(sessionId = "s1", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 1, weightKg = 40, reps = 10)
    val state = TrainingMachineState(machine, completedSets = listOf(set), activeSet = 2)

    assertEquals(1, state.completedSets.size)
    assertEquals(2, state.activeSet)
  }

  @Test
  fun machineWeightDisplayFollowsSelectedUnit() {
    assertEquals(100, displayWeightFromLb(100, WeightUnit.LB))
    assertEquals(45, displayWeightFromLb(100, WeightUnit.KG))
  }

  @Test
  fun bodyWeightDisplayRemainsKilograms() {
    val session = WorkoutSession(uid = "local", weightKg = 72.5, muscleMassKg = 31.2)

    assertEquals("72.5 kg", session.weightKg?.let { "%.1f kg".format(it) })
    assertEquals("31.2 kg", session.muscleMassKg?.let { "%.1f kg".format(it) })
  }

  @Test
  fun smartDefaultWeightUsesMaxWeightFromMostRecentMachineSession() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋", defaultWeight = 40)
    val oldSession = WorkoutSession(id = "old", uid = "local", startedAt = LocalDateTime.parse("2026-01-01T10:00:00"))
    val recentSession = WorkoutSession(id = "recent", uid = "local", startedAt = LocalDateTime.parse("2026-01-08T10:00:00"))
    val sets =
      listOf(
        WorkoutSet(sessionId = "old", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 1, weightKg = 210, reps = 8),
        WorkoutSet(sessionId = "recent", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 1, weightKg = 190, reps = 10),
        WorkoutSet(sessionId = "recent", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 2, weightKg = 170, reps = 10),
        WorkoutSet(sessionId = "recent", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 3, weightKg = 150, reps = 10),
      )

    assertEquals(190, defaultWeightLbForMachine(machine, listOf(oldSession, recentSession), sets))
  }

  @Test
  fun smartDefaultWeightFallsBackToMachineDefaultWithoutHistory() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋", defaultWeight = 40)

    assertEquals(40, defaultWeightLbForMachine(machine, emptyList(), emptyList()))
  }

  @Test
  fun currentTrainingWeightUsesManualPanelValueInsteadOfMachineHistory() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋", defaultWeight = 40)
    val recentSession = WorkoutSession(id = "recent", uid = "local", startedAt = LocalDateTime.parse("2026-01-08T10:00:00"))
    val historicalSet =
      WorkoutSet(
        sessionId = recentSession.id,
        machineId = machine.id,
        machineNumber = machine.number,
        machineName = machine.name,
        setIndex = 1,
        weightKg = 190,
        reps = 10,
      )
    val state =
      AppState(
        selectedMachine = machine,
        sessions = listOf(recentSession),
        savedSets = listOf(historicalSet),
        trainingWeightInput = "200",
      )

    assertEquals(200, state.currentTrainingWeight())
  }

  @Test
  fun activeCategoryFiltersGymAndHomeMachinesSeparately() {
    val gymMachine = Machine("m1", "8", "チェストプレス", "胸", "🦅", category = MachineCategory.GYM)
    val homeMachine = Machine("h1", "101", "ダンベルフロアプレス", "胸", "🏠", category = MachineCategory.HOME)
    val gymState = AppState(machines = listOf(gymMachine, homeMachine), trainingMenuCategory = MachineCategory.GYM)
    val homeState = gymState.copy(trainingMenuCategory = MachineCategory.HOME)

    assertEquals(listOf(gymMachine), gymState.machinesForActiveCategory)
    assertEquals(listOf(homeMachine), homeState.machinesForActiveCategory)
    assertEquals(MachineCategory.HOME, MachineCategory.fromCode("home"))
    assertEquals(MachineCategory.GYM, MachineCategory.fromCode(null))
  }

  @Test
  fun singlePlayPauseAfterRestFinishesImmediatelyStartsWorkout() {
    val track = Track(playlistId = "p1", uri = "content://track/1", title = "Gym Beat")
    val restingAtLastSecond =
      AppState(
        screen = Screen.Training,
        currentTrack = track,
        restRemaining = 1,
        isRestAlarmRinging = false,
        resumeMusicAfterAlarm = true,
        isPlaying = true,
      )

    val restFinished = restingAtLastSecond.applyRestTick()
    assertEquals(0, restFinished.restRemaining)
    assertTrue(restFinished.isRestAlarmRinging)
    assertTrue(restFinished.isResting)
    assertFalse(restFinished.isPlaying)

    // Single press via Play/Pause toggle (UI or Bluetooth KEYCODE_MEDIA_PLAY_PAUSE)
    val afterToggle = restFinished.applyPlayPauseCommand()
    assertFalse(afterToggle.isResting)
    assertFalse(afterToggle.isRestAlarmRinging)
    assertEquals(0, afterToggle.restRemaining)
    assertTrue(afterToggle.isPlaying)

    // Single press via Bluetooth KEYCODE_MEDIA_PLAY
    val afterPlay = restFinished.applyPlayPauseCommand(playingWhenNotResting = true)
    assertFalse(afterPlay.isResting)
    assertFalse(afterPlay.isRestAlarmRinging)
    assertTrue(afterPlay.isPlaying)

    // Single press via Bluetooth KEYCODE_MEDIA_PAUSE (headsets often send PAUSE while alarm/TTS plays)
    val afterPause = restFinished.applyPlayPauseCommand(playingWhenNotResting = false)
    assertFalse(afterPause.isResting)
    assertFalse(afterPause.isRestAlarmRinging)
    assertTrue(afterPause.isPlaying)
  }

  @Test
  fun singlePlayPauseDuringRestCountdownImmediatelyExitsRest() {
    val track = Track(playlistId = "p1", uri = "content://track/1", title = "Gym Beat")
    val resting =
      AppState(
        screen = Screen.Training,
        currentTrack = track,
        restRemaining = 35,
        isRestAlarmRinging = false,
        resumeMusicAfterAlarm = true,
        isPlaying = true,
      )

    val resumed = resting.applyPlayPauseCommand(playingWhenNotResting = false)
    assertEquals(0, resumed.restRemaining)
    assertFalse(resumed.isRestAlarmRinging)
    assertFalse(resumed.isResting)
    assertTrue(resumed.isPlaying)
  }

  @Test
  fun noMusicTrainingAutomaticallyEnablesSilentBluetoothKeepAliveAndMediaControls() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋", targetSets = 3)
    val homeWithoutMusic = AppState(screen = Screen.Home, currentTrack = null)
    assertFalse(homeWithoutMusic.isSilentBluetoothKeepAliveActive)

    val trainingWithoutMusic =
      AppState(
        screen = Screen.Training,
        selectedMachine = machine,
        currentTrack = null,
        isPlaying = false,
      )
    assertTrue(trainingWithoutMusic.isSilentBluetoothKeepAliveActive)
    assertTrue(trainingWithoutMusic.canCompleteSetFromMediaButton())

    // Exercising without music: Previous, Next, Play/Pause, or Pause complete set & start rest
    assertEquals(MediaControlAction.COMPLETE_SET, trainingWithoutMusic.resolveMediaPreviousAction())
    assertEquals(MediaControlAction.COMPLETE_SET, trainingWithoutMusic.resolveMediaNextAction())
    assertEquals(MediaControlAction.COMPLETE_SET, trainingWithoutMusic.resolveMediaPlayPauseAction())
    assertEquals(MediaControlAction.COMPLETE_SET, trainingWithoutMusic.resolveMediaPlayPauseAction(playingWhenNotResting = false))
    assertEquals(MediaControlAction.NONE, trainingWithoutMusic.resolveMediaPlayPauseAction(playingWhenNotResting = true))

    // Rest finished without music: single press on Previous, Next, or Play/Pause immediately starts exercising
    val restFinishedNoMusic = trainingWithoutMusic.copy(restRemaining = 1).applyRestTick()
    assertTrue(restFinishedNoMusic.isRestAlarmRinging)
    assertEquals(MediaControlAction.EXIT_REST_AND_START_WORKOUT, restFinishedNoMusic.resolveMediaPlayPauseAction())
    assertEquals(MediaControlAction.EXIT_REST_AND_START_WORKOUT, restFinishedNoMusic.resolveMediaPlayPauseAction(playingWhenNotResting = false))
    assertEquals(MediaControlAction.EXIT_REST_AND_START_WORKOUT, restFinishedNoMusic.resolveMediaPreviousAction())
    assertEquals(MediaControlAction.EXIT_REST_AND_START_WORKOUT, restFinishedNoMusic.resolveMediaNextAction())

    val exercisingAgain = restFinishedNoMusic.applyPlayPauseCommand()
    assertFalse(exercisingAgain.isResting)
    assertFalse(exercisingAgain.isRestAlarmRinging)
    assertFalse(exercisingAgain.isPlaying)
  }

  @Test
  fun explicitNoMusicWorkoutModeSwitchesCleanlyWithMusicMode() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋", targetSets = 3)
    val track = Track(playlistId = "p1", uri = "content://track/1", title = "Gym Beat")
    val musicPlaying =
      AppState(
        screen = Screen.Training,
        selectedMachine = machine,
        currentTrack = track,
        isPlaying = true,
      )
    assertFalse(musicPlaying.isSilentBluetoothKeepAliveActive)
    assertEquals(MediaControlAction.PLAY_NEXT_TRACK, musicPlaying.resolveMediaNextAction())
    assertEquals(MediaControlAction.COMPLETE_SET, musicPlaying.resolveMediaPreviousAction())

    val noMusicEnabled = musicPlaying.applyNoMusicWorkoutMode(true)
    assertTrue(noMusicEnabled.noMusicWorkoutMode)
    assertTrue(noMusicEnabled.isSilentBluetoothKeepAliveActive)
    assertFalse(noMusicEnabled.isPlaying)
    assertEquals(MediaControlAction.COMPLETE_SET, noMusicEnabled.resolveMediaNextAction())
    assertEquals(MediaControlAction.COMPLETE_SET, noMusicEnabled.resolveMediaPlayPauseAction())

    val noMusicDisabled = noMusicEnabled.applyNoMusicWorkoutMode(false)
    assertFalse(noMusicDisabled.noMusicWorkoutMode)
    assertFalse(noMusicDisabled.isSilentBluetoothKeepAliveActive)
    assertEquals(MediaControlAction.PLAY_NEXT_TRACK, noMusicDisabled.resolveMediaNextAction())
  }

  @Test
  fun silentWavGeneratorProducesValidSilentPcmWavHeaderAndPayload() {
    val bytes = SilentWavGenerator.buildSilentWavBytes(durationSeconds = 1, sampleRate = 8000)
    assertEquals(44 + 16000, bytes.size)
    assertEquals("RIFF", String(bytes, 0, 4))
    assertEquals("WAVE", String(bytes, 8, 4))
    assertEquals("fmt ", String(bytes, 12, 4))
    assertEquals("data", String(bytes, 36, 4))
    assertTrue(bytes.drop(44).all { it == 0.toByte() })
  }

  @Test
  fun monotonicDeadlineBackgroundCountdownProgressesAccuratelyAndCompletes() {
    val track = Track(playlistId = "p1", uri = "content://track/1", title = "Gym Beat")
    val t0 = 100_000L
    val started =
      AppState(
        screen = Screen.Training,
        currentTrack = track,
        isPlaying = true,
        resumeMusicAfterAlarm = true,
      ).startRestTimer(restSeconds = 50, nowElapsedMs = t0)

    assertEquals(50, started.restRemaining)
    assertEquals(t0 + 50_000L, started.restEndElapsedRealtimeMs)
    assertTrue(started.isResting)
    assertFalse(started.isRestAlarmRinging)

    // Simulate switching to another app for 22.3 seconds and checking clock
    val midRest = started.syncRestTimerWithClock(t0 + 22_300L)
    assertEquals(28, midRest.restRemaining)
    assertTrue(midRest.isResting)
    assertFalse(midRest.isRestAlarmRinging)

    // 1ms before deadline still has 1 second remaining
    val lastMillisecond = midRest.syncRestTimerWithClock(t0 + 49_999L)
    assertEquals(1, lastMillisecond.restRemaining)
    assertFalse(lastMillisecond.isRestAlarmRinging)

    // At or past deadline transitions cleanly to rest-ended alarm state
    val finished = lastMillisecond.syncRestTimerWithClock(t0 + 50_000L)
    assertEquals(0, finished.restRemaining)
    assertEquals(null, finished.restEndElapsedRealtimeMs)
    assertTrue(finished.isRestAlarmRinging)
    assertTrue(finished.isResting)
    assertEquals(1, finished.restEndAnnouncementId)
    assertFalse(finished.isPlaying)
    assertTrue(finished.resumeMusicAfterAlarm)
  }

  @Test
  fun externalAudioFocusLossDuringRestDoesNotCancelOrResetCountdown() {
    val track = Track(playlistId = "p1", uri = "content://track/1", title = "Gym Beat")
    val t0 = 50_000L
    val resting =
      AppState(
        screen = Screen.Training,
        currentTrack = track,
        isPlaying = true,
        resumeMusicAfterAlarm = true,
      ).startRestTimer(restSeconds = 45, nowElapsedMs = t0)

    // Another app (e.g. YouTube/Bilibili/Spotify) takes AudioFocus at +10s
    val afterExternalAppStarted =
      resting
        .syncRestTimerWithClock(t0 + 10_000L)
        .handleExternalAudioFocusLoss()

    assertFalse(afterExternalAppStarted.isPlaying)
    assertEquals(35, afterExternalAppStarted.restRemaining)
    assertEquals(t0 + 45_000L, afterExternalAppStarted.restEndElapsedRealtimeMs)
    assertTrue(afterExternalAppStarted.isResting)
    assertTrue(afterExternalAppStarted.resumeMusicAfterAlarm)

    // Countdown continues accurately to 0 in background while external app plays
    val finishedInBackground = afterExternalAppStarted.syncRestTimerWithClock(t0 + 45_000L)
    assertEquals(0, finishedInBackground.restRemaining)
    assertEquals(null, finishedInBackground.restEndElapsedRealtimeMs)
    assertTrue(finishedInBackground.isRestAlarmRinging)
    assertTrue(finishedInBackground.resumeMusicAfterAlarm)

    // Returning to workout with single Play/Pause press immediately clears alarm and resumes music
    val resumed = finishedInBackground.applyPlayPauseCommand()
    assertFalse(resumed.isResting)
    assertFalse(resumed.isRestAlarmRinging)
    assertEquals(null, resumed.restEndElapsedRealtimeMs)
    assertTrue(resumed.isPlaying)
  }

  @Test
  fun restInterruptionControllerRequestsExclusiveFocusOnceAndAbandonsCleanlyOnDismiss() {
    var focusRequestCount = 0
    var focusAbandonCount = 0
    var alertPlayCount = 0
    var alertStopCount = 0

    val controller =
      RestInterruptionController(
        audioFocus =
          object : AudioFocusInterrupter {
            override fun requestExclusiveTransientFocus(): Boolean {
              focusRequestCount++
              return true
            }

            override fun abandonExclusiveTransientFocus() {
              focusAbandonCount++
            }
          },
        onPlayAlert = { alertPlayCount++ },
        onStopAlert = { alertStopCount++ },
      )

    // First trigger at deadline D requests exclusive transient focus and plays alarm/TTS
    val deadlineKey = 150_000L
    assertTrue(controller.onRestEnded(deadlineKey))
    assertTrue(controller.isInterruptionActive)
    assertEquals(1, focusRequestCount)
    assertEquals(1, alertPlayCount)
    assertEquals(0, focusAbandonCount)

    // Duplicate trigger from AlarmManager / ViewModel for the same deadline is ignored (idempotent)
    assertFalse(controller.onRestEnded(deadlineKey))
    assertEquals(1, focusRequestCount)
    assertEquals(1, alertPlayCount)

    // Dismissing alarm (e.g. Play/Pause press or timeout) stops alert and abandons focus cleanly
    assertTrue(controller.dismiss())
    assertFalse(controller.isInterruptionActive)
    assertEquals(1, alertStopCount)
    assertEquals(1, focusAbandonCount)

    // Second dismiss is a safe no-op
    assertFalse(controller.dismiss())
    assertEquals(1, alertStopCount)
    assertEquals(1, focusAbandonCount)

    // Delayed AlarmManager wakeup for a cancelled rest period is also ignored
    val cancelledDeadlineKey = 250_000L
    assertFalse(controller.dismiss(cancelledTriggerKey = cancelledDeadlineKey))
    assertFalse(controller.onRestEnded(cancelledDeadlineKey))
    assertFalse(controller.isInterruptionActive)
    assertEquals(1, focusRequestCount)
    assertEquals(1, alertPlayCount)
  }

  @Test
  fun restEndVoiceMessagesAreLocalizedAcrossAllLanguages() {
    assertEquals("休憩終了。次のセットを始めましょう。", restEndVoiceMessage(AppLanguage.JAPANESE))
    assertEquals("休息结束，开始下一组。", restEndVoiceMessage(AppLanguage.CHINESE))
    assertEquals("Rest finished. Start your next set.", restEndVoiceMessage(AppLanguage.ENGLISH))
    assertEquals("휴식 종료. 다음 세트를 시작하세요.", restEndVoiceMessage(AppLanguage.KOREAN))
  }
}
