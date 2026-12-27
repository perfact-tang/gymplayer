package com.vibecodingjapan.gymplayer

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.vibecodingjapan.gymplayer.ui.localizeUiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/** Bridges MediaSession media-button and transport events from the service to the active UI/ViewModel. */
object GymMediaBridge {
  @Volatile var mediaButtonHandler: ((Intent) -> Boolean)? = null
  @Volatile var onSkipNext: (() -> Boolean)? = null
  @Volatile var onSkipPrevious: (() -> Boolean)? = null
}

/** Bridges background rest-timer completion events from [GymMediaPlaybackService] back to [AppViewModel]. */
object GymRestTimerBridge {
  @Volatile var onRestExpired: (() -> Unit)? = null
}

/** Android implementation of [RestTimerHost] backed by [GymMediaPlaybackService]. */
class AndroidRestTimerHost(private val context: Context) : RestTimerHost {
  private val appContext = context.applicationContext

  override fun scheduleBackgroundRest(
    deadlineElapsedMs: Long,
    totalSeconds: Int,
    language: AppLanguage,
    voiceVolume: Float,
    alarmVolume: Float,
  ) {
    runCatching {
      ContextCompat.startForegroundService(
        appContext,
        GymMediaPlaybackService.startRestTimerIntent(
          context = appContext,
          deadlineElapsedMs = deadlineElapsedMs,
          totalSeconds = totalSeconds,
          language = language,
          voiceVolume = voiceVolume,
          alarmVolume = alarmVolume,
        ),
      )
    }
  }

  override fun cancelBackgroundRest() {
    runCatching {
      appContext.startService(GymMediaPlaybackService.cancelRestTimerIntent(appContext))
    }
  }

  override fun triggerRestEndInterruption(
    triggerKey: Long,
    language: AppLanguage,
    voiceVolume: Float,
    alarmVolume: Float,
  ) {
    runCatching {
      ContextCompat.startForegroundService(
        appContext,
        GymMediaPlaybackService.restExpiredIntent(
          context = appContext,
          triggerKey = triggerKey,
          language = language,
          voiceVolume = voiceVolume,
          alarmVolume = alarmVolume,
        ),
      )
    }
  }

  override fun dismissRestEndInterruption() {
    runCatching {
      appContext.startService(GymMediaPlaybackService.dismissRestAlertIntent(appContext))
    }
  }
}

/** Provides a cached looping silent WAV MediaItem for No-Music Bluetooth workout control. */
object SilentAudioTrack {
  const val MEDIA_ID = "gymplayer_silent_keepalive"
  private const val FILE_NAME = "gymplayer_silent_keepalive.wav"

  fun ensureFile(context: Context): File {
    val file = File(context.cacheDir, FILE_NAME)
    val expectedSize =
      SilentWavGenerator.WAV_HEADER_BYTES +
        SilentWavGenerator.DEFAULT_DURATION_SECONDS * SilentWavGenerator.DEFAULT_SAMPLE_RATE * 2
    if (!file.exists() || file.length() != expectedSize.toLong()) {
      file.writeBytes(SilentWavGenerator.buildSilentWavBytes())
    }
    return file
  }

  fun mediaItem(context: Context, title: String): MediaItem {
    val file = ensureFile(context)
    val metadata =
      MediaMetadata.Builder()
        .setTitle(title)
        .setArtist("GymPlayer")
        .build()
    return MediaItem.Builder()
      .setMediaId(MEDIA_ID)
      .setUri(Uri.fromFile(file))
      .setMediaMetadata(metadata)
      .build()
  }
}

@UnstableApi
private class GymForwardingPlayer(player: Player) : ForwardingPlayer(player) {
  override fun getAvailableCommands(): Player.Commands =
    super.getAvailableCommands()
      .buildUpon()
      .addAll(
        COMMAND_PLAY_PAUSE,
        COMMAND_SEEK_TO_NEXT,
        COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        COMMAND_SEEK_TO_PREVIOUS,
        COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
      )
      .build()

  override fun isCommandAvailable(command: Int): Boolean =
    when (command) {
      COMMAND_PLAY_PAUSE,
      COMMAND_SEEK_TO_NEXT,
      COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
      COMMAND_SEEK_TO_PREVIOUS,
      COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
      -> true
      else -> super.isCommandAvailable(command)
    }

  override fun seekToNext() {
    if (GymMediaBridge.onSkipNext?.invoke() != true) {
      super.seekToNext()
    }
  }

  override fun seekToNextMediaItem() {
    if (GymMediaBridge.onSkipNext?.invoke() != true) {
      super.seekToNextMediaItem()
    }
  }

  override fun seekToPrevious() {
    if (GymMediaBridge.onSkipPrevious?.invoke() != true) {
      super.seekToPrevious()
    }
  }

  override fun seekToPreviousMediaItem() {
    if (GymMediaBridge.onSkipPrevious?.invoke() != true) {
      super.seekToPreviousMediaItem()
    }
  }
}

class GymMediaPlaybackService : MediaSessionService() {
  private var mediaSession: MediaSession? = null
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private var restCountdownJob: Job? = null
  private var alarmToneJob: Job? = null
  private var activeDeadlineElapsedMs: Long? = null
  private var activeLanguage: AppLanguage = AppLanguage.JAPANESE
  private var activeVoiceVolume: Float = 1f
  private var activeAlarmVolume: Float = 100f

  private var restTts: TextToSpeech? = null
  private var restTtsReady: Boolean = false
  private var pendingTtsAnnouncement: Triple<String, AppLanguage, Float>? = null

  private var activeAudioFocusRequest: AudioFocusRequest? = null
  private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { }

  private lateinit var interruptionController: RestInterruptionController

  @OptIn(UnstableApi::class)
  override fun onCreate() {
    super.onCreate()
    ensureNotificationChannels()
    initTextToSpeech()
    interruptionController =
      RestInterruptionController(
        audioFocus =
          object : AudioFocusInterrupter {
            override fun requestExclusiveTransientFocus(): Boolean = requestRestInterruptionAudioFocus()
            override fun abandonExclusiveTransientFocus() = abandonRestInterruptionAudioFocus()
          },
        onPlayAlert = { playRestEndVoiceAndAlarm() },
        onStopAlert = { stopRestEndVoiceAndAlarm() },
      )

    val audioAttributes =
      AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()
    val exoPlayer =
      ExoPlayer.Builder(this)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .build()
    val sessionPlayer = GymForwardingPlayer(exoPlayer)
    val sessionActivityPendingIntent = buildLaunchMainActivityPendingIntent()
    mediaSession =
      MediaSession.Builder(this, sessionPlayer)
        .setSessionActivity(sessionActivityPendingIntent)
        .setCallback(
          object : MediaSession.Callback {
            override fun onMediaButtonEvent(
              session: MediaSession,
              controllerInfo: MediaSession.ControllerInfo,
              intent: Intent,
            ): Boolean {
              val handled = GymMediaBridge.mediaButtonHandler?.invoke(intent) == true
              return if (handled) true else super.onMediaButtonEvent(session, controllerInfo, intent)
            }
          },
        )
        .build()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START_REST_TIMER -> {
        val deadlineMs = intent.getLongExtra(EXTRA_DEADLINE_ELAPSED_MS, 0L)
        val language = AppLanguage.fromCode(intent.getStringExtra(EXTRA_LANGUAGE_CODE))
        val voiceVolume = intent.getFloatExtra(EXTRA_VOICE_VOLUME, 1f).coerceIn(0.5f, 1f)
        val alarmVolume = intent.getFloatExtra(EXTRA_ALARM_VOLUME, 100f).coerceIn(50f, 100f)
        if (deadlineMs > 0L) {
          startRestCountdown(deadlineMs, language, voiceVolume, alarmVolume)
        }
        return START_NOT_STICKY
      }
      ACTION_REST_TIMER_EXPIRED -> {
        val triggerKey = intent.getLongExtra(EXTRA_DEADLINE_ELAPSED_MS, SystemClock.elapsedRealtime())
        val language = AppLanguage.fromCode(intent.getStringExtra(EXTRA_LANGUAGE_CODE))
        val voiceVolume = intent.getFloatExtra(EXTRA_VOICE_VOLUME, 1f).coerceIn(0.5f, 1f)
        val alarmVolume = intent.getFloatExtra(EXTRA_ALARM_VOLUME, 100f).coerceIn(50f, 100f)
        handleRestExpired(triggerKey, language, voiceVolume, alarmVolume, fromForegroundServiceIntent = true)
        return START_NOT_STICKY
      }
      ACTION_CANCEL_REST_TIMER -> {
        cancelRestCountdown(stopForegroundIfIdle = true)
        return START_NOT_STICKY
      }
      ACTION_DISMISS_REST_ALERT -> {
        dismissRestAlertAndCleanup()
        return START_NOT_STICKY
      }
    }
    return super.onStartCommand(intent, flags, startId)
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  override fun onTaskRemoved(rootIntent: Intent?) {
    val player = mediaSession?.player
    val isSilentKeepAlive = player?.currentMediaItem?.mediaId == SilentAudioTrack.MEDIA_ID
    val hasActiveRest = activeDeadlineElapsedMs != null || interruptionController.isInterruptionActive
    if (hasActiveRest) {
      return
    }
    if (
      player == null ||
      isSilentKeepAlive ||
      !player.playWhenReady ||
      player.mediaItemCount == 0 ||
      player.playbackState == Player.STATE_ENDED
    ) {
      stopSelf()
    }
  }

  override fun onDestroy() {
    cancelAlarmManagerWakeup()
    restCountdownJob?.cancel()
    interruptionController.dismiss()
    serviceScope.cancel()
    restTts?.stop()
    restTts?.shutdown()
    restTts = null
    mediaSession?.run {
      player.release()
      release()
    }
    mediaSession = null
    super.onDestroy()
  }

  private fun startRestCountdown(
    deadlineElapsedMs: Long,
    language: AppLanguage,
    voiceVolume: Float,
    alarmVolume: Float,
  ) {
    activeDeadlineElapsedMs = deadlineElapsedMs
    activeLanguage = language
    activeVoiceVolume = voiceVolume
    activeAlarmVolume = alarmVolume
    interruptionController.dismiss()
    cancelRestAlertNotification()

    val initialRemaining = calculateRemainingRestSeconds(deadlineElapsedMs, SystemClock.elapsedRealtime())
    if (initialRemaining <= 0) {
      handleRestExpired(deadlineElapsedMs, language, voiceVolume, alarmVolume)
      return
    }

    startForegroundCompat(
      REST_TIMER_NOTIFICATION_ID,
      buildCountdownNotification(initialRemaining, language),
    )
    scheduleAlarmManagerWakeup(deadlineElapsedMs, language, voiceVolume, alarmVolume)

    restCountdownJob?.cancel()
    restCountdownJob =
      serviceScope.launch {
        var lastShownSeconds = initialRemaining
        while (isActive) {
          val remaining = calculateRemainingRestSeconds(deadlineElapsedMs, SystemClock.elapsedRealtime())
          if (remaining <= 0) {
            handleRestExpired(deadlineElapsedMs, language, voiceVolume, alarmVolume)
            break
          }
          if (remaining != lastShownSeconds) {
            lastShownSeconds = remaining
            updateNotification(REST_TIMER_NOTIFICATION_ID, buildCountdownNotification(remaining, language))
          }
          delay(250L)
        }
      }
  }

  private fun handleRestExpired(
    triggerKey: Long,
    language: AppLanguage,
    voiceVolume: Float,
    alarmVolume: Float,
    fromForegroundServiceIntent: Boolean = false,
  ) {
    restCountdownJob?.cancel()
    restCountdownJob = null
    activeDeadlineElapsedMs = null
    activeLanguage = language
    activeVoiceVolume = voiceVolume
    activeAlarmVolume = alarmVolume
    cancelAlarmManagerWakeup()

    // Idempotently request exclusive transient AudioFocus and play TTS + alarm ring.
    val newlyTriggered = interruptionController.onRestEnded(triggerKey)
    if (newlyTriggered) {
      val alertNotification = buildRestEndedNotification(language)
      startForegroundCompat(REST_ALERT_NOTIFICATION_ID, alertNotification)
      cancelCountdownNotification()
      // Sync ViewModel state without bouncing a redundant triggerRestEndInterruption intent back.
      GymRestTimerBridge.onRestExpired?.invoke()
    } else if (fromForegroundServiceIntent && !interruptionController.isInterruptionActive) {
      // Satisfy Android's startForegroundService contract silently without re-posting a vibrating alert.
      startForegroundCompat(REST_TIMER_NOTIFICATION_ID, buildCountdownNotification(0, language))
      stopForegroundIfMediaIdle()
    }
  }

  private fun cancelRestCountdown(stopForegroundIfIdle: Boolean) {
    val cancelledDeadline = activeDeadlineElapsedMs
    restCountdownJob?.cancel()
    restCountdownJob = null
    activeDeadlineElapsedMs = null
    cancelAlarmManagerWakeup()
    cancelCountdownNotification()
    if (cancelledDeadline != null && !interruptionController.isInterruptionActive) {
      interruptionController.dismiss(cancelledTriggerKey = cancelledDeadline)
    }
    if (stopForegroundIfIdle && !interruptionController.isInterruptionActive) {
      stopForegroundIfMediaIdle()
    }
  }

  private fun dismissRestAlertAndCleanup() {
    val cancelledDeadline = activeDeadlineElapsedMs
    cancelRestCountdown(stopForegroundIfIdle = false)
    interruptionController.dismiss(cancelledTriggerKey = cancelledDeadline)
    cancelRestAlertNotification()
    stopForegroundIfMediaIdle()
  }

  private fun stopForegroundIfMediaIdle() {
    val player = mediaSession?.player
    val mediaActive = player != null && player.playWhenReady && player.mediaItemCount > 0
    if (!mediaActive) {
      stopForeground(STOP_FOREGROUND_REMOVE)
    }
  }

  private fun requestRestInterruptionAudioFocus(): Boolean {
    val audioManager = getSystemService(AudioManager::class.java) ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val focusAttributes =
        android.media.AudioAttributes.Builder()
          .setUsage(android.media.AudioAttributes.USAGE_ALARM)
          .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
      val request =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
          .setAudioAttributes(focusAttributes)
          .setAcceptsDelayedFocusGain(false)
          .setWillPauseWhenDucked(false)
          .setOnAudioFocusChangeListener(audioFocusChangeListener)
          .build()
      activeAudioFocusRequest = request
      audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    } else {
      @Suppress("DEPRECATION")
      audioManager.requestAudioFocus(
        audioFocusChangeListener,
        AudioManager.STREAM_ALARM,
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
      ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
  }

  private fun abandonRestInterruptionAudioFocus() {
    val audioManager = getSystemService(AudioManager::class.java) ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      activeAudioFocusRequest?.let { request ->
        runCatching { audioManager.abandonAudioFocusRequest(request) }
      }
      activeAudioFocusRequest = null
    } else {
      @Suppress("DEPRECATION")
      runCatching { audioManager.abandonAudioFocus(audioFocusChangeListener) }
    }
  }

  private fun initTextToSpeech() {
    var createdTts: TextToSpeech? = null
    createdTts =
      TextToSpeech(applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
          restTtsReady = true
          createdTts?.setAudioAttributes(
            android.media.AudioAttributes.Builder()
              .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
              .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
              .build(),
          )
          pendingTtsAnnouncement?.let { (message, language, volume) ->
            pendingTtsAnnouncement = null
            speakRestEndMessage(message, language, volume)
          }
        }
      }
    restTts = createdTts
  }

  private fun speakRestEndMessage(message: String, language: AppLanguage, volume: Float) {
    val engine = restTts
    if (!restTtsReady || engine == null) {
      pendingTtsAnnouncement = Triple(message, language, volume)
      return
    }
    engine.language = language.locale
    val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f)) }
    engine.speak(message, TextToSpeech.QUEUE_FLUSH, params, "rest-end-${SystemClock.elapsedRealtime()}")
  }

  private fun playRestEndVoiceAndAlarm() {
    speakRestEndMessage(restEndVoiceMessage(activeLanguage), activeLanguage, activeVoiceVolume)
    alarmToneJob?.cancel()
    alarmToneJob =
      serviceScope.launch {
        val tone =
          runCatching {
            ToneGenerator(AudioManager.STREAM_MUSIC, activeAlarmVolume.roundToInt().coerceIn(50, 100))
          }.getOrNull()
        val timeoutAt = SystemClock.elapsedRealtime() + ALARM_AUTO_RELEASE_TIMEOUT_MS
        try {
          delay(1200L)
          while (isActive && SystemClock.elapsedRealtime() < timeoutAt) {
            repeat(2) { groupIndex ->
              repeat(3) { beepIndex ->
                tone?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 110)
                if (beepIndex < 2) delay(150L)
              }
              if (groupIndex == 0) delay(360L)
            }
            delay(850L)
          }
        } finally {
          runCatching {
            tone?.stopTone()
            tone?.release()
          }
          // Safety auto-release so transient exclusive AudioFocus is never leaked permanently.
          if (interruptionController.isInterruptionActive && SystemClock.elapsedRealtime() >= timeoutAt) {
            interruptionController.dismiss()
            stopForegroundIfMediaIdle()
          }
        }
      }
  }

  private fun stopRestEndVoiceAndAlarm() {
    alarmToneJob?.cancel()
    alarmToneJob = null
    pendingTtsAnnouncement = null
    runCatching { restTts?.stop() }
  }

  private fun scheduleAlarmManagerWakeup(
    deadlineElapsedMs: Long,
    language: AppLanguage,
    voiceVolume: Float,
    alarmVolume: Float,
  ) {
    val alarmManager = getSystemService(AlarmManager::class.java) ?: return
    val pendingIntent = buildAlarmPendingIntent(deadlineElapsedMs, language, voiceVolume, alarmVolume)
    val canScheduleExact =
      Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
    if (canScheduleExact) {
      runCatching {
        alarmManager.setExactAndAllowWhileIdle(
          AlarmManager.ELAPSED_REALTIME_WAKEUP,
          deadlineElapsedMs,
          pendingIntent,
        )
      }.onFailure {
        runCatching {
          alarmManager.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            deadlineElapsedMs,
            pendingIntent,
          )
        }
      }
    } else {
      runCatching {
        alarmManager.setAndAllowWhileIdle(
          AlarmManager.ELAPSED_REALTIME_WAKEUP,
          deadlineElapsedMs,
          pendingIntent,
        )
      }
    }
  }

  private fun cancelAlarmManagerWakeup() {
    val alarmManager = getSystemService(AlarmManager::class.java) ?: return
    val pendingIntent = buildAlarmPendingIntent(0L, activeLanguage, activeVoiceVolume, activeAlarmVolume)
    runCatching { alarmManager.cancel(pendingIntent) }
  }

  private fun buildAlarmPendingIntent(
    deadlineElapsedMs: Long,
    language: AppLanguage,
    voiceVolume: Float,
    alarmVolume: Float,
  ): PendingIntent {
    val intent =
      Intent(this, RestTimerAlarmReceiver::class.java).apply {
        action = RestTimerAlarmReceiver.ACTION_REST_ALARM_WAKEUP
        putExtra(EXTRA_DEADLINE_ELAPSED_MS, deadlineElapsedMs)
        putExtra(EXTRA_LANGUAGE_CODE, language.code)
        putExtra(EXTRA_VOICE_VOLUME, voiceVolume)
        putExtra(EXTRA_ALARM_VOLUME, alarmVolume)
      }
    return PendingIntent.getBroadcast(
      this,
      REST_ALARM_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun ensureNotificationChannels() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = getSystemService(NotificationManager::class.java) ?: return

    val countdownChannel =
      NotificationChannel(
        CHANNEL_REST_COUNTDOWN,
        "Rest Timer",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        setShowBadge(false)
        setSound(null, null)
        enableVibration(false)
      }

    val alertChannel =
      NotificationChannel(
        CHANNEL_REST_ALERT,
        "Rest Finished Alert",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        enableVibration(true)
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
      }

    manager.createNotificationChannel(countdownChannel)
    manager.createNotificationChannel(alertChannel)
  }

  private fun buildLaunchMainActivityPendingIntent(): PendingIntent {
    val launchIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
      }
    return PendingIntent.getActivity(
      this,
      0,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun buildCountdownNotification(remainingSeconds: Int, language: AppLanguage): Notification {
    val title = localizeUiText("休憩中", language)
    val content = "${localizeUiText("残り", language)} ${remainingSeconds}${localizeUiText("秒", language)}"
    return NotificationCompat.Builder(this, CHANNEL_REST_COUNTDOWN)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(content)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_PROGRESS)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setContentIntent(buildLaunchMainActivityPendingIntent())
      .build()
  }

  private fun buildRestEndedNotification(language: AppLanguage): Notification {
    val title = localizeUiText("休憩終了", language)
    val content = restEndVoiceMessage(language)
    return NotificationCompat.Builder(this, CHANNEL_REST_ALERT)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(content)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setAutoCancel(true)
      .setContentIntent(buildLaunchMainActivityPendingIntent())
      .build()
  }

  private fun startForegroundCompat(notificationId: Int, notification: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        notificationId,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
      )
    } else {
      startForeground(notificationId, notification)
    }
  }

  private fun updateNotification(notificationId: Int, notification: Notification) {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    runCatching { manager.notify(notificationId, notification) }
  }

  private fun cancelCountdownNotification() {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    runCatching { manager.cancel(REST_TIMER_NOTIFICATION_ID) }
  }

  private fun cancelRestAlertNotification() {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    runCatching { manager.cancel(REST_ALERT_NOTIFICATION_ID) }
  }

  companion object {
    const val ACTION_START_REST_TIMER = "com.vibecodingjapan.gymplayer.action.START_REST_TIMER"
    const val ACTION_REST_TIMER_EXPIRED = "com.vibecodingjapan.gymplayer.action.REST_TIMER_EXPIRED"
    const val ACTION_CANCEL_REST_TIMER = "com.vibecodingjapan.gymplayer.action.CANCEL_REST_TIMER"
    const val ACTION_DISMISS_REST_ALERT = "com.vibecodingjapan.gymplayer.action.DISMISS_REST_ALERT"

    const val EXTRA_DEADLINE_ELAPSED_MS = "extra_deadline_elapsed_ms"
    const val EXTRA_TOTAL_SECONDS = "extra_total_seconds"
    const val EXTRA_LANGUAGE_CODE = "extra_language_code"
    const val EXTRA_VOICE_VOLUME = "extra_voice_volume"
    const val EXTRA_ALARM_VOLUME = "extra_alarm_volume"

    private const val CHANNEL_REST_COUNTDOWN = "gymplayer_rest_countdown"
    private const val CHANNEL_REST_ALERT = "gymplayer_rest_alert"
    private const val REST_TIMER_NOTIFICATION_ID = 2001
    private const val REST_ALERT_NOTIFICATION_ID = 2002
    private const val REST_ALARM_REQUEST_CODE = 3001
    private const val ALARM_AUTO_RELEASE_TIMEOUT_MS = 30_000L

    fun startRestTimerIntent(
      context: Context,
      deadlineElapsedMs: Long,
      totalSeconds: Int,
      language: AppLanguage,
      voiceVolume: Float,
      alarmVolume: Float,
    ): Intent =
      Intent(context, GymMediaPlaybackService::class.java).apply {
        action = ACTION_START_REST_TIMER
        putExtra(EXTRA_DEADLINE_ELAPSED_MS, deadlineElapsedMs)
        putExtra(EXTRA_TOTAL_SECONDS, totalSeconds)
        putExtra(EXTRA_LANGUAGE_CODE, language.code)
        putExtra(EXTRA_VOICE_VOLUME, voiceVolume)
        putExtra(EXTRA_ALARM_VOLUME, alarmVolume)
      }

    fun restExpiredIntent(
      context: Context,
      triggerKey: Long,
      language: AppLanguage,
      voiceVolume: Float,
      alarmVolume: Float,
    ): Intent =
      Intent(context, GymMediaPlaybackService::class.java).apply {
        action = ACTION_REST_TIMER_EXPIRED
        putExtra(EXTRA_DEADLINE_ELAPSED_MS, triggerKey)
        putExtra(EXTRA_LANGUAGE_CODE, language.code)
        putExtra(EXTRA_VOICE_VOLUME, voiceVolume)
        putExtra(EXTRA_ALARM_VOLUME, alarmVolume)
      }

    fun cancelRestTimerIntent(context: Context): Intent =
      Intent(context, GymMediaPlaybackService::class.java).apply {
        action = ACTION_CANCEL_REST_TIMER
      }

    fun dismissRestAlertIntent(context: Context): Intent =
      Intent(context, GymMediaPlaybackService::class.java).apply {
        action = ACTION_DISMISS_REST_ALERT
      }
  }
}
