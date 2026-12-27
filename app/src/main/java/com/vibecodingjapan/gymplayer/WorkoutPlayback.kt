package com.vibecodingjapan.gymplayer

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal enum class MediaControlAction {
  NONE,
  COMPLETE_SET,
  EXIT_REST_AND_START_WORKOUT,
  TOGGLE_OR_SET_MUSIC,
  PLAY_NEXT_TRACK,
  PLAY_PREVIOUS_TRACK,
}

/** Platform bridge for scheduling background rest countdowns and media-interrupting rest alerts. */
interface RestTimerHost {
  fun scheduleBackgroundRest(
    deadlineElapsedMs: Long,
    totalSeconds: Int,
    language: AppLanguage,
    voiceVolume: Float,
    alarmVolume: Float,
  )

  fun cancelBackgroundRest()

  fun triggerRestEndInterruption(
    triggerKey: Long,
    language: AppLanguage,
    voiceVolume: Float,
    alarmVolume: Float,
  )

  fun dismissRestEndInterruption()
}

/** Platform abstraction for requesting/abandoning exclusive transient AudioFocus to pause other apps. */
interface AudioFocusInterrupter {
  fun requestExclusiveTransientFocus(): Boolean
  fun abandonExclusiveTransientFocus()
}

/**
 * Coordinates idempotent rest-end media interruption (AudioFocus + alarm/TTS) and clean release.
 * Safe to invoke from both the ViewModel timer and AlarmManager wakeup without double-firing.
 */
class RestInterruptionController(
  private val audioFocus: AudioFocusInterrupter,
  private val onPlayAlert: () -> Unit,
  private val onStopAlert: () -> Unit,
) {
  var isInterruptionActive: Boolean = false
    private set

  private var lastTriggeredKey: Long = Long.MIN_VALUE

  @Synchronized
  fun onRestEnded(triggerKey: Long): Boolean {
    if (triggerKey <= 0L || triggerKey == lastTriggeredKey) return false
    lastTriggeredKey = triggerKey
    isInterruptionActive = true
    audioFocus.requestExclusiveTransientFocus()
    onPlayAlert()
    return true
  }

  @Synchronized
  fun dismiss(cancelledTriggerKey: Long? = null): Boolean {
    if (cancelledTriggerKey != null && cancelledTriggerKey > 0L) {
      lastTriggeredKey = cancelledTriggerKey
    }
    if (!isInterruptionActive) return false
    isInterruptionActive = false
    onStopAlert()
    audioFocus.abandonExclusiveTransientFocus()
    return true
  }
}

internal fun calculateRemainingRestSeconds(deadlineElapsedMs: Long?, nowElapsedMs: Long): Int {
  if (deadlineElapsedMs == null) return 0
  val remainingMs = deadlineElapsedMs - nowElapsedMs
  if (remainingMs <= 0L) return 0
  return ((remainingMs + 999L) / 1000L).toInt()
}

internal fun restEndVoiceMessage(language: AppLanguage): String =
  when (language) {
    AppLanguage.JAPANESE -> "休憩終了。次のセットを始めましょう。"
    AppLanguage.CHINESE -> "休息结束，开始下一组。"
    AppLanguage.ENGLISH -> "Rest finished. Start your next set."
    AppLanguage.KOREAN -> "휴식 종료. 다음 세트를 시작하세요."
  }

internal val AppState.isResting: Boolean
  get() = restRemaining > 0 || restEndElapsedRealtimeMs != null || isRestAlarmRinging

/**
 * True when the app should keep an active looping silent audio track running inside
 * [GymMediaPlaybackService] so Android reliably routes Bluetooth AVRCP buttons to the app
 * even when the user is exercising without music.
 */
internal val AppState.isSilentBluetoothKeepAliveActive: Boolean
  get() = noMusicWorkoutMode || (screen == Screen.Training && currentTrack == null)

internal fun AppState.canCompleteSetFromMediaButton(): Boolean {
  if (screen != Screen.Training) return false
  if (isResting) return false
  if (selectedMachine.targetSets <= 0) return false
  if (workoutSets.count { it.machineId == selectedMachine.id } >= selectedMachine.targetSets) return false
  return isSilentBluetoothKeepAliveActive || (currentTrack != null && isPlaying)
}

internal fun AppState.startRestTimer(restSeconds: Int, nowElapsedMs: Long): AppState {
  val restDuration = restSeconds.coerceIn(1, 999)
  return copy(
    restRemaining = restDuration,
    restDurationSeconds = restDuration,
    restEndElapsedRealtimeMs = nowElapsedMs + restDuration * 1000L,
    isRestAlarmRinging = false,
  )
}

internal fun AppState.syncRestTimerWithClock(nowElapsedMs: Long): AppState {
  val deadline = restEndElapsedRealtimeMs ?: return this
  if (isRestAlarmRinging) return copy(restRemaining = 0, restEndElapsedRealtimeMs = null)
  val remaining = calculateRemainingRestSeconds(deadline, nowElapsedMs)
  return if (remaining <= 0) {
    copy(
      restRemaining = 0,
      restEndElapsedRealtimeMs = null,
      isRestAlarmRinging = true,
      restEndAnnouncementId = restEndAnnouncementId + 1,
      resumeMusicAfterAlarm = resumeMusicAfterAlarm,
      isPlaying = false,
    )
  } else if (remaining != restRemaining) {
    copy(restRemaining = remaining)
  } else {
    this
  }
}

internal fun AppState.applyRestTick(): AppState =
  if (restRemaining <= 1) {
    copy(
      restRemaining = 0,
      restEndElapsedRealtimeMs = null,
      isRestAlarmRinging = true,
      restEndAnnouncementId = restEndAnnouncementId + 1,
      resumeMusicAfterAlarm = resumeMusicAfterAlarm,
      isPlaying = false,
    )
  } else {
    copy(restRemaining = restRemaining - 1)
  }

/**
 * Handles external audio focus loss (e.g., user opens YouTube/Bilibili/Spotify during rest).
 * Critically, this MUST NOT cancel or reset an active rest countdown or alarm.
 */
internal fun AppState.handleExternalAudioFocusLoss(): AppState =
  copy(isPlaying = false)

/**
 * Single-press Play/Pause state transition.
 *
 * When resting or when the rest-end alarm is ringing, ANY Play/Pause/Play/Pause-toggle command
 * immediately dismisses rest/alarm and enters the exercising state in a single press.
 */
internal fun AppState.applyPlayPauseCommand(playingWhenNotResting: Boolean? = null): AppState {
  if (isResting) {
    val shouldResumeMusic = !noMusicWorkoutMode && currentTrack != null
    return copy(
      restRemaining = 0,
      restEndElapsedRealtimeMs = null,
      isRestAlarmRinging = false,
      isPlaying = shouldResumeMusic,
      resumeMusicAfterAlarm = false,
    )
  }
  if (noMusicWorkoutMode || currentTrack == null) {
    return copy(isPlaying = false)
  }
  return copy(isPlaying = playingWhenNotResting ?: !isPlaying)
}

internal fun AppState.applyNoMusicWorkoutMode(enabled: Boolean): AppState =
  if (enabled) {
    copy(
      noMusicWorkoutMode = true,
      isPlaying = false,
      resumeMusicAfterAlarm = false,
    )
  } else {
    copy(noMusicWorkoutMode = false)
  }

internal fun AppState.resolveMediaPlayPauseAction(playingWhenNotResting: Boolean? = null): MediaControlAction {
  if (isResting) return MediaControlAction.EXIT_REST_AND_START_WORKOUT
  if (isSilentBluetoothKeepAliveActive) {
    return if (playingWhenNotResting != true && canCompleteSetFromMediaButton()) {
      MediaControlAction.COMPLETE_SET
    } else {
      MediaControlAction.NONE
    }
  }
  return if (currentTrack != null) MediaControlAction.TOGGLE_OR_SET_MUSIC else MediaControlAction.NONE
}

internal fun AppState.resolveMediaPreviousAction(): MediaControlAction {
  if (isSilentBluetoothKeepAliveActive && isResting) {
    return MediaControlAction.EXIT_REST_AND_START_WORKOUT
  }
  if (canCompleteSetFromMediaButton()) {
    return MediaControlAction.COMPLETE_SET
  }
  return if (!noMusicWorkoutMode && currentTrack != null) {
    MediaControlAction.PLAY_PREVIOUS_TRACK
  } else {
    MediaControlAction.NONE
  }
}

internal fun AppState.resolveMediaNextAction(): MediaControlAction {
  if (isSilentBluetoothKeepAliveActive) {
    return when {
      isResting -> MediaControlAction.EXIT_REST_AND_START_WORKOUT
      canCompleteSetFromMediaButton() -> MediaControlAction.COMPLETE_SET
      else -> MediaControlAction.NONE
    }
  }
  return if (currentTrack != null) MediaControlAction.PLAY_NEXT_TRACK else MediaControlAction.NONE
}

/** Generates a valid silent 16-bit mono PCM WAV payload for background MediaSession keep-alive. */
internal object SilentWavGenerator {
  const val DEFAULT_SAMPLE_RATE = 8000
  const val DEFAULT_DURATION_SECONDS = 2
  const val WAV_HEADER_BYTES = 44

  fun buildSilentWavBytes(
    durationSeconds: Int = DEFAULT_DURATION_SECONDS,
    sampleRate: Int = DEFAULT_SAMPLE_RATE,
  ): ByteArray {
    val safeDuration = durationSeconds.coerceAtLeast(1)
    val safeRate = sampleRate.coerceAtLeast(8000)
    val channels = 1
    val bitsPerSample = 16
    val bytesPerSample = bitsPerSample / 8
    val dataSize = safeDuration * safeRate * channels * bytesPerSample
    val byteRate = safeRate * channels * bytesPerSample
    val blockAlign = channels * bytesPerSample

    val buffer = ByteBuffer.allocate(WAV_HEADER_BYTES + dataSize).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put('R'.code.toByte())
    buffer.put('I'.code.toByte())
    buffer.put('F'.code.toByte())
    buffer.put('F'.code.toByte())
    buffer.putInt(36 + dataSize)
    buffer.put('W'.code.toByte())
    buffer.put('A'.code.toByte())
    buffer.put('V'.code.toByte())
    buffer.put('E'.code.toByte())
    buffer.put('f'.code.toByte())
    buffer.put('m'.code.toByte())
    buffer.put('t'.code.toByte())
    buffer.put(' '.code.toByte())
    buffer.putInt(16)
    buffer.putShort(1)
    buffer.putShort(channels.toShort())
    buffer.putInt(safeRate)
    buffer.putInt(byteRate)
    buffer.putShort(blockAlign.toShort())
    buffer.putShort(bitsPerSample.toShort())
    buffer.put('d'.code.toByte())
    buffer.put('a'.code.toByte())
    buffer.put('t'.code.toByte())
    buffer.put('a'.code.toByte())
    buffer.putInt(dataSize)
    // Remaining bytes in newly allocated ByteBuffer are zero-initialized (silence).
    return buffer.array()
  }
}
