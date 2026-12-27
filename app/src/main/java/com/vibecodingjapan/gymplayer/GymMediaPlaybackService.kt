package com.vibecodingjapan.gymplayer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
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
import java.io.File

/** Bridges MediaSession media-button and transport events from the service to the active UI/ViewModel. */
object GymMediaBridge {
  @Volatile var mediaButtonHandler: ((Intent) -> Boolean)? = null
  @Volatile var onSkipNext: (() -> Boolean)? = null
  @Volatile var onSkipPrevious: (() -> Boolean)? = null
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

  @OptIn(UnstableApi::class)
  override fun onCreate() {
    super.onCreate()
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
    val sessionActivityIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val sessionActivityPendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        sessionActivityIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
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

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  override fun onTaskRemoved(rootIntent: Intent?) {
    val player = mediaSession?.player
    val isSilentKeepAlive = player?.currentMediaItem?.mediaId == SilentAudioTrack.MEDIA_ID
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
    mediaSession?.run {
      player.release()
      release()
    }
    mediaSession = null
    super.onDestroy()
  }
}
