package com.vibecodingjapan.gymplayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat

/**
 * Wakeup receiver for [android.app.AlarmManager] backup triggers so Doze or background throttling
 * cannot freeze the rest countdown when the user switches apps or locks the screen.
 */
class RestTimerAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ACTION_REST_ALARM_WAKEUP) return
    val deadlineElapsedMs = intent.getLongExtra(GymMediaPlaybackService.EXTRA_DEADLINE_ELAPSED_MS, 0L)
    val languageCode = intent.getStringExtra(GymMediaPlaybackService.EXTRA_LANGUAGE_CODE)
    val voiceVolume = intent.getFloatExtra(GymMediaPlaybackService.EXTRA_VOICE_VOLUME, 1f)
    val alarmVolume = intent.getFloatExtra(GymMediaPlaybackService.EXTRA_ALARM_VOLUME, 100f)

    // Brief partial WakeLock to guarantee service startup completes while screen is locked.
    val powerManager = context.getSystemService(PowerManager::class.java)
    val wakeLock =
      runCatching {
        powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GymPlayer:RestTimerWakeup")?.apply {
          acquire(10_000L)
        }
      }.getOrNull()

    try {
      val serviceIntent =
        GymMediaPlaybackService.restExpiredIntent(
          context = context,
          triggerKey = deadlineElapsedMs,
          language = AppLanguage.fromCode(languageCode),
          voiceVolume = voiceVolume,
          alarmVolume = alarmVolume,
        )
      runCatching {
        ContextCompat.startForegroundService(context, serviceIntent)
      }.onFailure {
        runCatching { context.startService(serviceIntent) }
      }
    } finally {
      runCatching {
        if (wakeLock?.isHeld == true) {
          wakeLock.release()
        }
      }
    }
  }

  companion object {
    const val ACTION_REST_ALARM_WAKEUP = "com.vibecodingjapan.gymplayer.action.REST_ALARM_WAKEUP"
  }
}
