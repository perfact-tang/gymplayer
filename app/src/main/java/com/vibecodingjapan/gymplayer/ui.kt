package com.vibecodingjapan.gymplayer.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.vibecodingjapan.gymplayer.AppLanguage
import com.vibecodingjapan.gymplayer.AppState
import com.vibecodingjapan.gymplayer.AppUpdateDialogStage
import com.vibecodingjapan.gymplayer.AppUpdateManager
import com.vibecodingjapan.gymplayer.AppUpdateUiState
import com.vibecodingjapan.gymplayer.AppViewModel
import com.vibecodingjapan.gymplayer.BodyCheck
import com.vibecodingjapan.gymplayer.BodyResult
import com.vibecodingjapan.gymplayer.GymMediaBridge
import com.vibecodingjapan.gymplayer.GymMediaPlaybackService
import com.vibecodingjapan.gymplayer.GymRepository
import com.vibecodingjapan.gymplayer.Machine
import com.vibecodingjapan.gymplayer.MachineCategory
import com.vibecodingjapan.gymplayer.PlaybackMode
import com.vibecodingjapan.gymplayer.R
import com.vibecodingjapan.gymplayer.Screen
import com.vibecodingjapan.gymplayer.SilentAudioTrack
import com.vibecodingjapan.gymplayer.Track
import com.vibecodingjapan.gymplayer.WeightUnit
import com.vibecodingjapan.gymplayer.WorkoutSet
import com.vibecodingjapan.gymplayer.currentTrainingWeight
import com.vibecodingjapan.gymplayer.displayWeightFromLb
import com.vibecodingjapan.gymplayer.displayWeightToLb
import com.vibecodingjapan.gymplayer.isSilentBluetoothKeepAliveActive
import kotlinx.coroutines.delay
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

// ==================== MODERN ATHLETIC DESIGN TOKENS ====================

private val Ink = Color(0xFF060B14)
private val InkTop = Color(0xFF0D1729)
private val Panel = Color(0xFF0F1828)
private val Panel2 = Color(0xFF162236)
private val Panel3 = Color(0xFF1F2F49)
private val Line = Color(0xFF243550)
private val Blue = Color(0xFF5B7CFA)
private val BlueSoft = Color(0x335B7CFA)
private val Green = Color(0xFF34D399)
private val GreenSolid = Color(0xFF10B981)
private val GreenSoft = Color(0x2910B981)
private val Orange = Color(0xFFFB923C)
private val Cyan = Color(0xFF22D3EE)
private val Muted = Color(0xFF8FA0B8)
private val Gold = Color(0xFFFBBF24)
private val Danger = Color(0xFFF87171)

private const val WEB_STUDIO_URL = "https://gym.vibecodingjapan.com"

private val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.JAPANESE }
private val LocalIsCompact = staticCompositionLocalOf { false }

@Composable
private fun Text(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = Color.Unspecified,
  fontSize: TextUnit = TextUnit.Unspecified,
  fontWeight: FontWeight? = null,
  textAlign: TextAlign? = null,
  lineHeight: TextUnit = TextUnit.Unspecified,
  overflow: TextOverflow = TextOverflow.Clip,
  softWrap: Boolean = true,
  maxLines: Int = Int.MAX_VALUE,
  minLines: Int = 1,
  onTextLayout: ((TextLayoutResult) -> Unit)? = null,
  style: TextStyle = LocalTextStyle.current,
) {
  MaterialText(
    text = localizeUiText(text, LocalAppLanguage.current),
    modifier = modifier,
    color = color,
    fontSize = fontSize,
    fontWeight = fontWeight,
    textAlign = textAlign,
    lineHeight = lineHeight,
    overflow = overflow,
    softWrap = softWrap,
    maxLines = maxLines,
    minLines = minLines,
    onTextLayout = onTextLayout,
    style = style,
  )
}

@Composable
fun GymPlayerTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme =
      darkColorScheme(
        primary = Blue,
        secondary = Green,
        background = Ink,
        surface = Panel,
        onPrimary = Color.White,
        onSecondary = Color(0xFF04140D),
        onBackground = Color.White,
        onSurface = Color.White,
      ),
    content = { CompositionLocalProvider(LocalContentColor provides Color.White, content = content) },
  )
}

class GymPlayerAndroidViewModel(application: Application) : AndroidViewModel(application) {
  val inner = AppViewModel(GymRepository(application))
  val updateManager = AppUpdateManager(application)

  override fun onCleared() {
    updateManager.close()
    super.onCleared()
  }
}

// ==================== APP ROOT SHELL (RESPONSIVE PORTRAIT + LANDSCAPE) ====================

@Composable
fun GymPlayerApp(viewModel: GymPlayerAndroidViewModel = viewModel()) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var player by remember { mutableStateOf<MediaController?>(null) }
  var restAnnouncementTts by remember { mutableStateOf<TextToSpeech?>(null) }
  var currentTime by remember { mutableStateOf(LocalTime.now()) }
  val appViewModel = viewModel.inner
  val updateManager = viewModel.updateManager
  val state by appViewModel.state.collectAsStateWithLifecycleCompat()
  val updateState by updateManager.state.collectAsStateWithLifecycleCompat()

  LaunchedEffect(Unit) {
    updateManager.checkOnStartup()
  }
  DisposableEffect(lifecycleOwner, updateManager) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME &&
        updateManager.state.value.dialogStage is AppUpdateDialogStage.InstallPermissionRequired
      ) {
        updateManager.retryPendingInstall()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(state.language, restAnnouncementTts) {
    restAnnouncementTts?.language = state.language.locale
  }
  DisposableEffect(context) {
    var tts: TextToSpeech? = null
    tts =
      TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
          tts?.language = state.language.locale
          tts?.setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build(),
          )
          restAnnouncementTts = tts
        }
      }
    onDispose {
      restAnnouncementTts = null
      tts.stop()
      tts.shutdown()
    }
  }
  DisposableEffect(context, appViewModel) {
    GymMediaBridge.mediaButtonHandler = { intent ->
      val event = intent.mediaKeyEvent
      if (event == null) {
        false
      } else if (event.action != KeyEvent.ACTION_DOWN) {
        true
      } else if (event.repeatCount > 0) {
        true
      } else {
        when (event.keyCode) {
          KeyEvent.KEYCODE_MEDIA_PLAY -> {
            appViewModel.handleMediaPlayPauseCommand(playingWhenNotResting = true)
            true
          }
          KeyEvent.KEYCODE_MEDIA_PAUSE -> {
            appViewModel.handleMediaPlayPauseCommand(playingWhenNotResting = false)
            true
          }
          KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
          KeyEvent.KEYCODE_HEADSETHOOK -> {
            appViewModel.handleMediaPlayPauseCommand()
            true
          }
          KeyEvent.KEYCODE_MEDIA_NEXT -> {
            appViewModel.handleMediaNextCommand()
            true
          }
          KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
            appViewModel.handleMediaPreviousCommand()
            true
          }
          else -> false
        }
      }
    }
    GymMediaBridge.onSkipNext = {
      appViewModel.handleMediaNextCommand()
      true
    }
    GymMediaBridge.onSkipPrevious = {
      appViewModel.handleMediaPreviousCommand()
      true
    }
    val sessionToken = SessionToken(context, ComponentName(context, GymMediaPlaybackService::class.java))
    val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
    controllerFuture.addListener(
      {
        runCatching { controllerFuture.get() }.onSuccess { controller ->
          player = controller
        }
      },
      ContextCompat.getMainExecutor(context),
    )
    onDispose {
      GymMediaBridge.mediaButtonHandler = null
      GymMediaBridge.onSkipNext = null
      GymMediaBridge.onSkipPrevious = null
      player = null
      MediaController.releaseFuture(controllerFuture)
    }
  }
  DisposableEffect(player) {
    val activePlayer = player ?: return@DisposableEffect onDispose {}
    val listener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (
            playbackState == Player.STATE_ENDED &&
            activePlayer.currentMediaItem?.mediaId != SilentAudioTrack.MEDIA_ID
          ) {
            appViewModel.onTrackEnded()
          }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
          val current = appViewModel.state.value
          if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) return
          if (current.isSilentBluetoothKeepAliveActive) {
            if (!playWhenReady) {
              appViewModel.handleMediaPlayPauseCommand(playingWhenNotResting = false)
              activePlayer.play()
            }
          } else if (current.isPlaying != playWhenReady) {
            appViewModel.handleMediaPlayPauseCommand(playingWhenNotResting = playWhenReady)
          }
        }
      }
    activePlayer.addListener(listener)
    onDispose { activePlayer.removeListener(listener) }
  }
  LaunchedEffect(state.sessionLoaded, state.session.loggedIn, state.screen) {
    if (state.sessionLoaded && !state.session.loggedIn && state.screen != Screen.Settings && state.screen != Screen.WebStudio) {
      appViewModel.navigate(Screen.Settings)
    }
  }
  LaunchedEffect(Unit) {
    while (true) {
      currentTime = LocalTime.now()
      delay(1000)
    }
  }
  var lastLoadedTrackKey by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(state.isSilentBluetoothKeepAliveActive, state.currentTrack?.id, state.playbackRequestId, state.language, player) {
    val activePlayer = player ?: return@LaunchedEffect
    if (state.isSilentBluetoothKeepAliveActive) {
      val silentTitle = localizeUiText("無音楽トレーニング", state.language)
      if (activePlayer.currentMediaItem?.mediaId != SilentAudioTrack.MEDIA_ID) {
        activePlayer.setMediaItem(SilentAudioTrack.mediaItem(context.applicationContext, silentTitle))
        activePlayer.repeatMode = Player.REPEAT_MODE_ONE
        activePlayer.prepare()
      }
      lastLoadedTrackKey = SilentAudioTrack.MEDIA_ID
      activePlayer.playWhenReady = true
    } else {
      val track = state.currentTrack
      if (track != null) {
        val trackKey = "${track.id}#${state.playbackRequestId}"
        if (lastLoadedTrackKey != trackKey || activePlayer.currentMediaItem?.mediaId != track.id) {
          val metadata =
            MediaMetadata.Builder()
              .setTitle(track.title)
              .setArtist(track.artist.ifBlank { null })
              .build()
          val mediaItem =
            MediaItem.Builder()
              .setMediaId(track.id)
              .setUri(track.uri)
              .setMediaMetadata(metadata)
              .build()
          activePlayer.setMediaItem(mediaItem)
          activePlayer.repeatMode =
            if (state.playbackMode == PlaybackMode.SingleLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
          activePlayer.prepare()
          lastLoadedTrackKey = trackKey
        }
        activePlayer.playWhenReady = state.isPlaying
      } else if (activePlayer.currentMediaItem?.mediaId == SilentAudioTrack.MEDIA_ID) {
        activePlayer.stop()
        activePlayer.clearMediaItems()
        activePlayer.repeatMode = Player.REPEAT_MODE_OFF
        lastLoadedTrackKey = null
      }
    }
  }
  LaunchedEffect(state.isPlaying, state.isSilentBluetoothKeepAliveActive, player) {
    val activePlayer = player ?: return@LaunchedEffect
    val shouldPlay = state.isSilentBluetoothKeepAliveActive || state.isPlaying
    if (shouldPlay) activePlayer.play() else activePlayer.pause()
  }
  LaunchedEffect(state.playbackMode, state.isSilentBluetoothKeepAliveActive, player) {
    val activePlayer = player ?: return@LaunchedEffect
    activePlayer.repeatMode =
      if (state.isSilentBluetoothKeepAliveActive || state.playbackMode == PlaybackMode.SingleLoop) {
        Player.REPEAT_MODE_ONE
      } else {
        Player.REPEAT_MODE_OFF
      }
  }
  LaunchedEffect(state.currentTrack?.id, state.isPlaying, state.isSilentBluetoothKeepAliveActive, player) {
    val activePlayer = player ?: return@LaunchedEffect
    while (!state.isSilentBluetoothKeepAliveActive && state.currentTrack != null) {
      appViewModel.updatePlaybackProgress(activePlayer.currentPosition.coerceAtLeast(0L), activePlayer.duration.coerceAtLeast(0L))
      delay(500)
    }
  }
  LaunchedEffect(state.restRemaining) {
    if (state.restRemaining > 0) {
      delay(1000)
      appViewModel.tickRest()
    }
  }
  LaunchedEffect(state.restStartAnnouncementId) {
    if (state.restStartAnnouncementId > 0) {
      restAnnouncementTts?.speak(
        localizeUiText("休憩に入ります", state.language),
        TextToSpeech.QUEUE_FLUSH,
        ttsParams(state.restVoiceVolume),
        "rest-start-${state.restStartAnnouncementId}",
      )
    }
  }
  LaunchedEffect(state.restEndAnnouncementId) {
    if (state.restEndAnnouncementId > 0) {
      restAnnouncementTts?.speak(
        localizeUiText("休憩終了", state.language),
        TextToSpeech.QUEUE_FLUSH,
        ttsParams(state.restVoiceVolume),
        "rest-end-${state.restEndAnnouncementId}",
      )
    }
  }
  LaunchedEffect(state.workoutCompleteAnnouncementId) {
    if (state.workoutCompleteAnnouncementId > 0) {
      val completionText =
        when (state.language) {
          AppLanguage.JAPANESE -> "お疲れ様でした。この種目のセットを完了しました。"
          AppLanguage.CHINESE -> "辛苦了，已完成该组训练。"
          AppLanguage.ENGLISH -> "Great work. You have completed this set."
          AppLanguage.KOREAN -> "수고하셨습니다. 해당 세트 훈련을 완료했습니다."
        }
      restAnnouncementTts?.speak(
        completionText,
        TextToSpeech.QUEUE_FLUSH,
        ttsParams(state.restVoiceVolume),
        "workout-complete-${state.workoutCompleteAnnouncementId}",
      )
    }
  }
  LaunchedEffect(state.isRestAlarmRinging, state.restAlarmVolume) {
    if (state.isRestAlarmRinging) {
      val tone = ToneGenerator(AudioManager.STREAM_MUSIC, state.restAlarmVolume.roundToInt().coerceIn(50, 100))
      try {
        delay(900)
        while (true) {
          repeat(2) { groupIndex ->
            repeat(3) { beepIndex ->
              tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 110)
              if (beepIndex < 2) delay(150)
            }
            if (groupIndex == 0) delay(360)
          }
          delay(850)
        }
      } finally {
        tone.stopTone()
        tone.release()
      }
    }
  }

  CompositionLocalProvider(LocalAppLanguage provides state.language) {
    BoxWithConstraints(
      Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            0f to InkTop,
            0.35f to Ink,
            1f to Color(0xFF040810),
          ),
        ),
    ) {
      val isCompact = maxWidth < 740.dp

      CompositionLocalProvider(LocalIsCompact provides isCompact) {
        if (isCompact) {
          // ==================== PORTRAIT / COMPACT PHONE SHELL ====================
          Column(
            Modifier
              .fillMaxSize()
              .statusBarsPadding()
              .imePadding(),
          ) {
            MobileTopBar(state, appViewModel, currentTime)
            Box(
              Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
              MainContent(state, appViewModel, updateState, updateManager)
            }
            MobileBottomBar(state, appViewModel)
          }
        } else {
          // ==================== LANDSCAPE / TABLET SHELL ====================
          Row(
            Modifier
              .fillMaxSize()
              .statusBarsPadding()
              .navigationBarsPadding()
              .padding(12.dp),
          ) {
            TabletNavigationRail(
              current = state.screen,
              activeCategory = state.trainingMenuCategory,
              loggedIn = state.session.loggedIn,
              onNavigate = appViewModel::navigate,
              onOpenTrainingCategory = appViewModel::openTrainingMenu,
              onOpenWebStudio = appViewModel::openWebStudio,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
              TabletTopStatus(state, appViewModel, currentTime)
              Spacer(Modifier.height(10.dp))
              MainContent(state, appViewModel, updateState, updateManager)
            }
          }
        }
      }
    }

    if (state.offlineNoticeVisible) {
      AlertDialog(
        onDismissRequest = appViewModel::dismissOfflineNotice,
        title = { Text("インターネット接続が必要です", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Text(
            "この機能にはインターネット接続が必要です。ネットワーク環境のある場所でご利用ください。",
            fontSize = 14.sp,
            lineHeight = 20.sp,
          )
        },
        confirmButton = {
          Button(onClick = appViewModel::dismissOfflineNotice, shape = RoundedCornerShape(10.dp)) {
            Text("OK", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCE7),
      )
    }

    state.syncDialog?.takeIf { it.visible }?.let { dialog ->
      AlertDialog(
        onDismissRequest = { if (!dialog.processing) appViewModel.dismissSyncDialog() },
        title = { Text(dialog.title, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(dialog.message, fontSize = 13.sp)
            LinearProgressIndicator(progress = { dialog.progress }, modifier = Modifier.fillMaxWidth(), color = Green)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              dialog.tasks.forEach { task ->
                val prefix = if (task == dialog.currentTask && dialog.processing) "•" else "✓"
                Text("$prefix $task", fontSize = 12.sp, color = if (task == dialog.currentTask) Color.White else Muted)
              }
            }
          }
        },
        confirmButton = {
          if (!dialog.processing) {
            Button(onClick = { appViewModel.dismissSyncDialog() }, shape = RoundedCornerShape(10.dp)) {
              Text("OK", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color.White,
      )
    }

    AppUpdateDialog(updateState = updateState, updateManager = updateManager)
  }
}

private fun ttsParams(volume: Float): Bundle =
  Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f)) }

// ==================== NAVIGATION SHELLS ====================

@Composable
private fun MobileTopBar(state: AppState, vm: AppViewModel, currentTime: LocalTime) {
  val workoutMachines = state.workoutMachines
  val completed = workoutMachines.count { machine -> state.workoutSets.count { it.machineId == machine.id } >= machine.targetSets }
  val hasTrack = state.currentTrack != null
  val isResting = state.restRemaining > 0 || state.isRestAlarmRinging

  Row(
    Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 6.dp)
      .height(46.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(Color(0xE6101A2B))
      .border(1.dp, Line, RoundedCornerShape(14.dp))
      .padding(horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Brand / Active Progress Pill
    Row(
      Modifier
        .clip(RoundedCornerShape(10.dp))
        .background(if (state.hasActiveWorkout) GreenSoft else Panel2)
        .border(1.dp, if (state.hasActiveWorkout) Color(0x6634D399) else Line, RoundedCornerShape(10.dp))
        .clickable { if (state.hasActiveWorkout) vm.navigate(Screen.TrainingMenu) else vm.navigate(Screen.Home) }
        .padding(horizontal = 8.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (state.hasActiveWorkout) {
        Text("✓", fontSize = 11.sp, color = Green, fontWeight = FontWeight.Bold)
        Text("$completed/${workoutMachines.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
      } else {
        MaterialText("GP", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Orange)
      }
    }

    // Mini Music Strip
    Row(
      Modifier
        .weight(1f)
        .clip(RoundedCornerShape(10.dp))
        .background(Panel2)
        .clickable { vm.navigate(if (state.session.loggedIn) Screen.Music else Screen.Settings) }
        .padding(horizontal = 8.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      val canTogglePlay = hasTrack || isResting
      Text(
        if (state.isPlaying && !state.noMusicWorkoutMode) "⏸" else "▶",
        fontSize = 13.sp,
        color = if (canTogglePlay) Green else Muted,
        modifier = Modifier.clickable(enabled = canTogglePlay) { vm.togglePlay() },
      )
      if (state.isSilentBluetoothKeepAliveActive) {
        Text(
          "🎧 無音楽BT",
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = Color(0xFFA9BEFF),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      } else {
        MaterialText(
          state.currentTrack?.title ?: "GymPlayer",
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = if (hasTrack) Color.White else Muted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      }
      if (hasTrack && !state.noMusicWorkoutMode) {
        Text(
          "⏭",
          fontSize = 12.sp,
          color = Color.White,
          modifier = Modifier.clickable { vm.playNextTrack() },
        )
      }
    }

    // Live Rest Badge OR Quick Web Studio Button
    if (isResting) {
      Box(
        Modifier
          .clip(RoundedCornerShape(10.dp))
          .background(Color(0x33FBBF24))
          .border(1.dp, Color(0x88FBBF24), RoundedCornerShape(10.dp))
          .clickable { vm.navigate(Screen.Training) }
          .padding(horizontal = 7.dp, vertical = 4.dp),
      ) {
        Text("${state.restRemaining}s", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Gold)
      }
    } else {
      Box(
        Modifier
          .size(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (state.screen == Screen.WebStudio) BlueSoft else Panel2)
          .border(1.dp, if (state.screen == Screen.WebStudio) Blue else Line, RoundedCornerShape(10.dp))
          .clickable { vm.openWebStudio() },
        contentAlignment = Alignment.Center,
      ) {
        Text("🌐", fontSize = 14.sp)
      }
    }

    MaterialText(
      currentTime.format(DateTimeFormatter.ofPattern("HH:mm")),
      fontSize = 13.sp,
      fontWeight = FontWeight.Bold,
      color = Color(0xFFD5DCE7),
    )
  }
}

@Composable
private fun MobileBottomBar(state: AppState, vm: AppViewModel) {
  val isTrainingFlow =
    state.screen == Screen.TrainingMenu ||
      state.screen == Screen.BodyCheck ||
      state.screen == Screen.Training ||
      state.screen == Screen.FinishBody

  data class DockItem(val icon: String, val label: String, val selected: Boolean, val onClick: () -> Unit)
  val items =
    listOf(
      DockItem("⌂", "ホーム", state.screen == Screen.Home) { vm.navigate(if (!state.session.loggedIn) Screen.Settings else Screen.Home) },
      DockItem("🏋", "トレーニング", isTrainingFlow) { vm.openTrainingMenu(state.trainingMenuCategory) },
      DockItem("♫", "ミュージック", state.screen == Screen.Music) { vm.navigate(if (!state.session.loggedIn) Screen.Settings else Screen.Music) },
      DockItem("📅", "履歴", state.screen == Screen.History || state.screen == Screen.HistoryEdit) { vm.navigate(if (!state.session.loggedIn) Screen.Settings else Screen.History) },
      DockItem("⚙", "設定", state.screen == Screen.Settings) { vm.navigate(Screen.Settings) },
    )

  Box(
    Modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Row(
      Modifier
        .fillMaxWidth()
        .height(58.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(Color(0xF00E1828))
        .border(1.dp, Color(0xFF2B3E5E), RoundedCornerShape(18.dp))
        .padding(horizontal = 6.dp, vertical = 5.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items.forEach { item ->
        Column(
          Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(13.dp))
            .background(if (item.selected) BlueSoft else Color.Transparent)
            .border(1.dp, if (item.selected) Color(0x885B7CFA) else Color.Transparent, RoundedCornerShape(13.dp))
            .clickable { item.onClick() },
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            item.icon,
            fontSize = 18.sp,
            lineHeight = 20.sp,
            color = if (item.selected) Color(0xFFA9BEFF) else Color.White,
          )
          Text(
            item.label,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
            color = if (item.selected) Color(0xFFA9BEFF) else Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun TabletNavigationRail(
  current: Screen,
  activeCategory: MachineCategory,
  loggedIn: Boolean,
  onNavigate: (Screen) -> Unit,
  onOpenTrainingCategory: (MachineCategory) -> Unit,
  onOpenWebStudio: () -> Unit,
) {
  val isTrainingFlow = current == Screen.TrainingMenu || current == Screen.BodyCheck || current == Screen.Training || current == Screen.FinishBody
  data class RailItem(val icon: String, val label: String, val selected: Boolean, val onClick: () -> Unit)
  val items =
    listOf(
      RailItem("⌂", "ホーム", current == Screen.Home) { onNavigate(if (!loggedIn) Screen.Settings else Screen.Home) },
      RailItem("♫", "ミュージック", current == Screen.Music) { onNavigate(if (!loggedIn) Screen.Settings else Screen.Music) },
      RailItem("🏋", "ジムトレ", isTrainingFlow && activeCategory == MachineCategory.GYM) { onOpenTrainingCategory(MachineCategory.GYM) },
      RailItem("🏠", "自宅トレ", isTrainingFlow && activeCategory == MachineCategory.HOME) { onOpenTrainingCategory(MachineCategory.HOME) },
      RailItem("📅", "履歴", current == Screen.History || current == Screen.HistoryEdit) { onNavigate(if (!loggedIn) Screen.Settings else Screen.History) },
      RailItem("🌐", "Web管理", current == Screen.WebStudio) { onOpenWebStudio() },
      RailItem("⚙", "設定", current == Screen.Settings) { onNavigate(Screen.Settings) },
    )

  Column(
    Modifier
      .width(84.dp)
      .fillMaxHeight()
      .clip(RoundedCornerShape(16.dp))
      .background(Color(0xE00C1524))
      .border(1.dp, Line, RoundedCornerShape(16.dp))
      .padding(6.dp)
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(5.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    items.forEach { item ->
      Column(
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(if (item.selected) BlueSoft else Color.Transparent)
          .border(1.dp, if (item.selected) Color(0x885B7CFA) else Color.Transparent, RoundedCornerShape(12.dp))
          .clickable { item.onClick() }
          .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          item.icon,
          fontSize = 20.sp,
          lineHeight = 22.sp,
          color = if (item.selected) Color(0xFFA9BEFF) else Color.White,
        )
        Spacer(Modifier.height(2.dp))
        Text(
          item.label,
          fontSize = 10.sp,
          fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
          color = if (item.selected) Color(0xFFA9BEFF) else Muted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun TabletTopStatus(state: AppState, vm: AppViewModel, currentTime: LocalTime) {
  Row(
    Modifier.fillMaxWidth().height(54.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    GlassPanel(
      Modifier
        .width(176.dp)
        .fillMaxHeight()
        .clickable { if (state.hasActiveWorkout) vm.navigate(Screen.TrainingMenu) },
      contentPadding = 10.dp,
    ) {
      val workoutMachines = state.workoutMachines
      val completed = workoutMachines.count { machine -> state.workoutSets.count { it.machineId == machine.id } >= machine.targetSets }
      Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Text("✓ 完成状況", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Muted, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Text("$completed", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Green, maxLines = 1)
        Text("/${workoutMachines.size}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
      }
    }
    MusicBar(state, vm, Modifier.weight(1f))
    if (state.restRemaining > 0 || state.isRestAlarmRinging) {
      Box(
        Modifier
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0x33FBBF24))
          .border(1.dp, Color(0x88FBBF24), RoundedCornerShape(12.dp))
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Text("休憩 ${state.restRemaining}s", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Gold, maxLines = 1)
      }
    }
    MaterialText(
      currentTime.format(DateTimeFormatter.ofPattern("HH:mm")),
      fontSize = 20.sp,
      fontWeight = FontWeight.Bold,
      color = Color.White,
    )
  }
}

@Composable
private fun MusicBar(state: AppState, vm: AppViewModel, modifier: Modifier = Modifier) {
  val hasTrack = state.currentTrack != null
  val isResting = state.restRemaining > 0 || state.isRestAlarmRinging
  val canTogglePlay = hasTrack || isResting
  val duration = state.playbackDurationMs.takeIf { it > 0 } ?: state.currentTrack?.durationMs ?: 0
  val progress = if (duration > 0) (state.playbackPositionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
  GlassPanel(modifier.fillMaxHeight(), contentPadding = 10.dp) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(playbackModeIcon(state.playbackMode), fontSize = 16.sp, color = Muted, modifier = Modifier.clickable { vm.cyclePlaybackMode() })
      Text("⏮", fontSize = 16.sp, color = if (hasTrack && !state.noMusicWorkoutMode) Color.White else Muted, modifier = Modifier.clickable(enabled = hasTrack && !state.noMusicWorkoutMode) { vm.playPreviousTrack() })
      Text(if (state.isPlaying && !state.noMusicWorkoutMode) "⏸" else "▶", fontSize = 18.sp, color = if (canTogglePlay) Green else Muted, modifier = Modifier.clickable(enabled = canTogglePlay) { vm.togglePlay() })
      Text("⏭", fontSize = 16.sp, color = if (hasTrack && !state.noMusicWorkoutMode) Color.White else Muted, modifier = Modifier.clickable(enabled = hasTrack && !state.noMusicWorkoutMode) { vm.playNextTrack() })
      Column(Modifier.weight(1f)) {
        if (state.isSilentBluetoothKeepAliveActive) {
          Text("🎧 無音楽トレーニング", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA9BEFF), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
          MaterialText(state.currentTrack?.title.orEmpty().ifBlank { "GymPlayer Audio" }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (hasTrack) Color.White else Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
          if (hasTrack && !state.currentTrack?.artist.isNullOrBlank()) {
            MaterialText(state.currentTrack?.artist.orEmpty(), color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
      if (hasTrack && !state.isSilentBluetoothKeepAliveActive) {
        MaterialText(formatDuration(state.playbackPositionMs), color = Color(0xFFD5DCE7), fontSize = 11.sp)
        Box(Modifier.width(100.dp).height(4.dp).clip(RoundedCornerShape(100.dp)).background(Line)) {
          Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Green))
        }
        MaterialText(formatDuration(duration), color = Muted, fontSize = 11.sp)
      }
    }
  }
}

private fun formatDuration(durationMs: Long): String =
  "%02d:%02d".format(durationMs.coerceAtLeast(0) / 60000, (durationMs.coerceAtLeast(0) / 1000) % 60)

@Suppress("DEPRECATION")
private val Intent.mediaKeyEvent: KeyEvent?
  get() = getParcelableExtra(Intent.EXTRA_KEY_EVENT)

private fun playbackModeIcon(mode: PlaybackMode): String =
  when (mode) {
    PlaybackMode.PlaylistLoop -> "↻"
    PlaybackMode.SingleLoop -> "①"
    PlaybackMode.Shuffle -> "⤨"
  }

@Composable
private fun MainContent(
  state: AppState,
  vm: AppViewModel,
  updateState: AppUpdateUiState,
  updateManager: AppUpdateManager,
) {
  Box(Modifier.fillMaxSize()) {
    when (state.screen) {
      Screen.Home -> HomeScreen(state, vm)
      Screen.Music -> MusicScreen(state, vm)
      Screen.TrainingMenu -> TrainingMenuScreen(state, vm)
      Screen.BodyCheck -> BodyCheckScreen(state, vm)
      Screen.Training -> TrainingScreen(state, vm)
      Screen.FinishBody -> FinishBodyScreen(state, vm)
      Screen.History -> HistoryScreen(state, vm)
      Screen.HistoryEdit -> HistoryEditScreen(state, vm)
      Screen.WebStudio -> WebStudioScreen(state, vm)
      Screen.Settings -> SettingsScreen(state, vm, updateState, updateManager)
    }
  }
}

// ==================== 1. HOME SCREEN (MODERN PORTRAIT + TABLET) ====================

@Composable
private fun HomeScreen(state: AppState, vm: AppViewModel) {
  val isCompact = LocalIsCompact.current
  val isSynced = state.session.lastSyncAt > 0 && state.sessions.all { it.synced }
  val syncStatus = if (isSynced) "最新" else "未同期"

  if (isCompact) {
    Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Compact Editorial Status Header
      Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          MaterialText("GymPlayer", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
          Text(
            LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd (EEE)", state.language.locale)),
            color = Muted,
            fontSize = 11.sp,
          )
        }
        Row(
          Modifier
            .clip(CircleShape)
            .background(if (isSynced) GreenSoft else Panel2)
            .border(1.dp, if (isSynced) Color(0x5534D399) else Line, CircleShape)
            .clickable { vm.navigate(Screen.Settings) }
            .padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Box(Modifier.size(6.dp).clip(CircleShape).background(if (isSynced) Green else Gold))
          Text("クラウド同期 : $syncStatus", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFD5DCE7))
        }
      }

      // Primary Hero Training Launch Banner (Gym)
      HeroCard(
        imageRes = R.drawable.home_training_card,
        title = "ジムトレ",
        line1 = "ジム機器メニューを確認",
        line2 = "${state.gymMachinesCount}台 · ${state.sessions.size}件",
        modifier = Modifier.fillMaxWidth().height(150.dp),
        compact = true,
      ) { vm.openTrainingMenu(MachineCategory.GYM) }

      // Dual Athletic Launch Grid (Gym Start + Home Workout)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ModernActionTile(
          icon = "🏋",
          title = "ジムトレ",
          subtitle = "ジム機器 (${state.gymMachinesCount})",
          accent = Green,
          bg = Brush.linearGradient(listOf(Color(0xFF0E2B22), Color(0xFF0A1D1B))),
          modifier = Modifier.weight(1f),
        ) { vm.openTrainingMenu(MachineCategory.GYM) }

        ModernActionTile(
          icon = "🏠",
          title = "自宅トレ",
          subtitle = "自宅器具 (${state.homeMachinesCount})",
          accent = Blue,
          bg = Brush.linearGradient(listOf(Color(0xFF152347), Color(0xFF0E1730))),
          modifier = Modifier.weight(1f),
        ) { vm.openTrainingMenu(MachineCategory.HOME) }
      }

      // Music Studio Compact Card
      HeroCard(
        imageRes = R.drawable.home_music_card,
        title = "ミュージック",
        line1 = "プレイリスト再生",
        line2 = "${state.playlists.size} · ${state.tracks.size}曲",
        modifier = Modifier.fillMaxWidth().height(112.dp),
        compact = true,
      ) { vm.navigate(Screen.Music) }

      // Web Analytics & Machine Studio Card (InAppBrowser)
      Card(
        Modifier.fillMaxWidth().clickable { vm.openWebStudio() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, Color(0x66FB923C)),
      ) {
        Row(
          Modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(Color(0xFF1F1713), Color(0xFF121A2B))))
            .padding(horizontal = 14.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x33FB923C)),
            contentAlignment = Alignment.Center,
          ) {
            Text("🌐", fontSize = 20.sp)
          }
          Column(Modifier.weight(1f)) {
            Text("Webレポート・マシン管理", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("人体ヒートマップ・多言語マシン管理", fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          Text("›", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Orange)
        }
      }

      Spacer(Modifier.height(4.dp))
    }
  } else {
    // Tablet Landscape Home (Tighter & Sleeker)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HeroCard(R.drawable.home_music_card, "ミュージック", "プレイリスト再生", "音楽を楽しもう", Modifier.weight(1f), compact = false) { vm.navigate(Screen.Music) }
        HeroCard(R.drawable.home_training_card, "ジムトレ", "ジム機器メニューを確認", "トレーニングを記録", Modifier.weight(1f), compact = false) { vm.openTrainingMenu(MachineCategory.GYM) }
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = { vm.openTrainingMenu(MachineCategory.GYM) },
          modifier = Modifier.weight(1.25f).height(50.dp),
          colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("▶ ジムトレ開始", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Button(
          onClick = { vm.openTrainingMenu(MachineCategory.HOME) },
          modifier = Modifier.weight(1f).height(50.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Blue, contentColor = Color.White),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("🏠 自宅トレ開始", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Button(
          onClick = { vm.openWebStudio() },
          modifier = Modifier.weight(0.95f).height(50.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Panel2, contentColor = Color.White),
          border = BorderStroke(1.dp, Color(0x66FB923C)),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("🌐 Webレポート", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
      Text("☁ クラウド同期 : $syncStatus", color = Muted, fontSize = 11.sp)
    }
  }
}

@Composable
private fun ModernActionTile(
  icon: String,
  title: String,
  subtitle: String,
  accent: Color,
  bg: Brush,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Card(
    modifier.clickable { onClick() },
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
  ) {
    Column(
      Modifier.fillMaxWidth().background(bg).padding(13.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
      ) {
        Text(icon, fontSize = 17.sp)
      }
      Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(subtitle, fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun HeroCard(
  imageRes: Int,
  title: String,
  line1: String,
  line2: String,
  modifier: Modifier,
  compact: Boolean,
  onClick: () -> Unit,
) {
  Card(
    modifier.clickable { onClick() },
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = Panel),
    border = BorderStroke(1.dp, Line),
  ) {
    Box(Modifier.fillMaxSize()) {
      Image(
        painter = painterResource(imageRes),
        contentDescription = title,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
      )
      Box(
        Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              0f to Color(0x18000000),
              0.45f to Color(0x44060B14),
              1f to Color(0xEE060B14),
            ),
          ),
      )
      Column(
        Modifier.align(Alignment.BottomStart).padding(if (compact) 14.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(title, fontSize = if (compact) 18.sp else 22.sp, lineHeight = if (compact) 22.sp else 26.sp, fontWeight = FontWeight.ExtraBold)
        Text(line1, color = Color(0xFFD5DCE7), fontSize = if (compact) 12.sp else 13.sp, fontWeight = FontWeight.SemiBold)
        Text(line2, color = Muted, fontSize = 11.sp)
      }
    }
  }
}

// ==================== 2. MUSIC SCREEN (RESPONSIVE) ====================

@Composable
private fun MusicScreen(state: AppState, vm: AppViewModel) {
  val context = LocalContext.current
  val isCompact = LocalIsCompact.current
  var newName by remember { mutableStateOf("") }
  var showCreateDialog by remember { mutableStateOf(false) }
  var selectedPlaylistId by remember(state.playlists) { mutableStateOf(state.playlists.firstOrNull()?.id.orEmpty()) }
  var orderedTracks by remember(selectedPlaylistId, state.tracks) {
    mutableStateOf(state.tracks.filter { it.playlistId == selectedPlaylistId }.sortedBy { it.orderIndex })
  }
  val folderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val folder = DocumentFile.fromTreeUri(context, uri)
        val tracks =
          folder
            ?.listFiles()
            ?.filter { it.isFile && it.type?.startsWith("audio/") == true }
            ?.sortedBy { it.name.orEmpty() }
            ?.mapIndexed { index, file ->
              Track(
                playlistId = "pending",
                uri = file.uri.toString(),
                title = file.name?.substringBeforeLast('.') ?: "Track ${index + 1}",
                artist = "Device folder",
                durationMs = 0,
                orderIndex = index,
              )
            }
            .orEmpty()
        vm.createPlaylistFromFolder(newName, uri.toString(), tracks)
        newName = ""
        showCreateDialog = false
      }
    }

  if (isCompact) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      // Top Playlist Chip Strip + Add Button
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("プレイリスト", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Button(
          onClick = { showCreateDialog = true },
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
          modifier = Modifier.height(34.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Panel3),
        ) {
          Text("+ プレイリスト作成", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }

      if (state.playlists.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(state.playlists) { playlist ->
            val selected = playlist.id == selectedPlaylistId
            val count = state.tracks.count { it.playlistId == playlist.id }
            Row(
              Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) GreenSoft else Panel2)
                .border(1.dp, if (selected) Green else Line, RoundedCornerShape(12.dp))
                .clickable { selectedPlaylistId = playlist.id }
                .padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              MaterialText(playlist.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
              Text("${count}曲", fontSize = 10.sp, color = if (selected) Green else Muted)
              if (selected) {
                Text("✕", fontSize = 11.sp, color = Danger, modifier = Modifier.clickable { vm.deletePlaylist(playlist.id) })
              }
            }
          }
        }
      }

      // Track List Card
      GlassPanel(Modifier.weight(1f).fillMaxWidth(), contentPadding = 12.dp) {
        Column(Modifier.fillMaxSize()) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              MaterialText(
                state.playlists.firstOrNull { it.id == selectedPlaylistId }?.name.orEmpty().ifBlank { "—" },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text("${orderedTracks.size}曲", color = Muted, fontSize = 11.sp)
            }
            Button(
              onClick = { vm.playPlaylist(selectedPlaylistId, orderedTracks) },
              enabled = selectedPlaylistId.isNotBlank() && orderedTracks.isNotEmpty(),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
              modifier = Modifier.height(36.dp),
              colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
            ) {
              Text("▶ 再生", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
          }
          Spacer(Modifier.height(10.dp))
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(orderedTracks) { track ->
              TrackRow(
                track = track,
                onUp = {
                  val index = orderedTracks.indexOf(track)
                  if (index > 0) orderedTracks = orderedTracks.toMutableList().also { java.util.Collections.swap(it, index, index - 1) }
                },
                onDown = {
                  val index = orderedTracks.indexOf(track)
                  if (index in 0 until orderedTracks.lastIndex) orderedTracks = orderedTracks.toMutableList().also { java.util.Collections.swap(it, index, index + 1) }
                },
                onPlay = { vm.playTrack(track) },
              )
            }
          }
        }
      }
    }

    if (showCreateDialog) {
      AlertDialog(
        onDismissRequest = { showCreateDialog = false },
        title = { Text("新しいプレイリスト", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = newName,
              onValueChange = { newName = it },
              label = { Text("新しいプレイリスト", fontSize = 12.sp) },
              singleLine = true,
              textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
              modifier = Modifier.fillMaxWidth(),
            )
            Text("MP3 / WAV / M4A など audio/* として見えるファイルを自動で読み込みます。", color = Muted, fontSize = 11.sp)
          }
        },
        confirmButton = {
          Button(onClick = { folderLauncher.launch(null) }, shape = RoundedCornerShape(10.dp)) {
            Text("フォルダを選択", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          Button(onClick = { showCreateDialog = false }, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Panel3)) {
            Text("キャンセル", fontSize = 13.sp)
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color.White,
      )
    }
  } else {
    // Tablet Landscape Music
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      GlassPanel(Modifier.width(248.dp).fillMaxHeight(), contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("プレイリスト", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(state.playlists) { playlist ->
              val count = state.tracks.count { track -> track.playlistId == playlist.id }
              val selected = playlist.id == selectedPlaylistId
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) GreenSoft else Panel2)
                    .border(1.dp, if (selected) Color(0x6634D399) else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable { selectedPlaylistId = playlist.id }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(Modifier.weight(1f)) {
                  MaterialText(playlist.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text("${count}曲", fontSize = 11.sp, color = Muted)
                }
                Text("削除", color = Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.deletePlaylist(playlist.id) })
              }
            }
          }
          OutlinedTextField(
            value = newName,
            onValueChange = { newName = it },
            label = { Text("新しいプレイリスト", fontSize = 11.sp) },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
            modifier = Modifier.fillMaxWidth(),
          )
          Button(onClick = { folderLauncher.launch(null) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(40.dp)) {
            Text("フォルダを選択", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
          Text("MP3 / WAV / M4A など audio/* として見えるファイルを自動で読み込みます。", color = Muted, fontSize = 10.sp)
        }
      }
      GlassPanel(Modifier.weight(1f).fillMaxHeight(), contentPadding = 14.dp) {
        Column {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
              MaterialText(state.playlists.firstOrNull { it.id == selectedPlaylistId }?.name.orEmpty(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
              Text("${orderedTracks.size}曲", color = Muted, fontSize = 11.sp)
            }
            Button(
              onClick = { vm.playPlaylist(selectedPlaylistId, orderedTracks) },
              enabled = selectedPlaylistId.isNotBlank() && orderedTracks.isNotEmpty(),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.height(38.dp),
            ) {
              Text("▶ 再生", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
          }
          Spacer(Modifier.height(10.dp))
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(orderedTracks) { track ->
              TrackRow(
                track = track,
                onUp = {
                  val index = orderedTracks.indexOf(track)
                  if (index > 0) orderedTracks = orderedTracks.toMutableList().also { java.util.Collections.swap(it, index, index - 1) }
                },
                onDown = {
                  val index = orderedTracks.indexOf(track)
                  if (index in 0 until orderedTracks.lastIndex) orderedTracks = orderedTracks.toMutableList().also { java.util.Collections.swap(it, index, index + 1) }
                },
                onPlay = { vm.playTrack(track) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TrackRow(track: Track, onUp: () -> Unit, onDown: () -> Unit, onPlay: () -> Unit) {
  var dragY by remember { mutableStateOf(0f) }
  Row(
    Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(Panel2)
      .pointerInput(track.id) {
        detectDragGesturesAfterLongPress(
          onDragEnd = { dragY = 0f },
          onDragCancel = { dragY = 0f },
          onDrag = { change, dragAmount ->
            change.consume()
            dragY += dragAmount.y
            if (dragY < -44f) {
              onUp()
              dragY = 0f
            } else if (dragY > 44f) {
              onDown()
              dragY = 0f
            }
          },
        )
      }
      .clickable { onPlay() }
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text("⋮⋮", color = Muted, fontSize = 12.sp)
    Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(Cyan, Blue, Orange))))
    Column(Modifier.weight(1f)) {
      MaterialText(track.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      MaterialText(track.artist, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text("↑", color = Muted, fontSize = 16.sp, modifier = Modifier.clickable { onUp() }.padding(horizontal = 4.dp))
    Text("↓", color = Muted, fontSize = 16.sp, modifier = Modifier.clickable { onDown() }.padding(horizontal = 4.dp))
  }
}

// ==================== 3. TRAINING MENU SCREEN (GYM + HOME, COMPACT & SLEEK) ====================

@Composable
private fun TrainingMenuScreen(state: AppState, vm: AppViewModel) {
  val isCompact = LocalIsCompact.current
  val category = state.trainingMenuCategory
  val categoryMachines = state.machinesForActiveCategory
  val selectedInCategory = categoryMachines.count { state.selectedWorkoutMachineIds.contains(it.id) }
  LaunchedEffect(state.sessions, state.savedSets, state.machines, category) {
    vm.prepareTrainingMenuDefaults()
  }

  Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // Header + Gym / Home Segmented Switcher
    if (isCompact) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text(
            if (category == MachineCategory.HOME) "自宅トレーニングメニュー" else "ジムのトレーニングメニュー",
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Text(
            "選択 $selectedInCategory/${categoryMachines.size}",
            color = Green,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
        }
        CategorySegmentedSwitch(
          category = category,
          gymCount = state.gymMachinesCount,
          homeCount = state.homeMachinesCount,
          modifier = Modifier.fillMaxWidth(),
          onSelect = vm::selectTrainingMenuCategory,
        )
      }
    } else {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column {
          Text(
            if (category == MachineCategory.HOME) "自宅トレーニングメニュー" else "ジムのトレーニングメニュー",
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            "${LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd (EEE)", state.language.locale))}  選択 $selectedInCategory / ${categoryMachines.size}",
            color = Muted,
            fontSize = 12.sp,
          )
        }
        CategorySegmentedSwitch(
          category = category,
          gymCount = state.gymMachinesCount,
          homeCount = state.homeMachinesCount,
          modifier = Modifier.width(300.dp),
          onSelect = vm::selectTrainingMenuCategory,
        )
      }
    }

    // Compact Home Workout Guide Strip
    if (category == MachineCategory.HOME) {
      Row(
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(GreenSoft)
          .border(1.dp, Color(0x5534D399), RoundedCornerShape(12.dp))
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text("🏠", fontSize = 17.sp)
        Column(Modifier.weight(1f)) {
          Text("自宅トレーニングガイド", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Green)
          Text(
            "ダンベル・チューブ・自重などの自宅用メニューです。50秒インターバルでテンポよく鍛えましょう。",
            color = Color(0xFFD5DCE7),
            fontSize = 11.sp,
            lineHeight = 15.sp,
          )
        }
      }
    }

    // Machine List
    if (categoryMachines.isEmpty()) {
      Box(
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(Panel)
          .border(1.dp, Line, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(20.dp)) {
          Text(if (category == MachineCategory.HOME) "🏠" else "🏋", fontSize = 30.sp)
          Text(
            if (category == MachineCategory.HOME) "自宅トレーニング器具がまだありません。" else "ジム機器がまだありません。",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
          )
          Text("Web管理画面で追加し、設定画面からクラウド同期を行ってください。", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
      }
    } else {
      LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(categoryMachines) { machine ->
          val checked = state.selectedWorkoutMachineIds.contains(machine.id)
          val desc = machine.localizedDescription(state.language)
          Row(
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(13.dp))
              .background(if (checked) Color(0x2210B981) else Panel)
              .border(1.dp, if (checked) Color(0x8834D399) else Line, RoundedCornerShape(13.dp))
              .clickable { vm.toggleWorkoutMachine(machine, !checked) }
              .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // Number Pill
            Box(
              Modifier
                .width(40.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (checked) GreenSolid else Panel2),
              contentAlignment = Alignment.Center,
            ) {
              MaterialText(
                machine.number,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (checked) Color(0xFF04140D) else Color.White,
                maxLines = 1,
              )
            }
            Text(machine.icon, fontSize = 18.sp)
            Column(Modifier.weight(1f)) {
              Text(
                machine.localizedName(state.language),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(machine.localizedBodyPart(state.language), color = Muted, fontSize = 11.sp, maxLines = 1)
                Text("· ${machine.targetSets}セット", color = Color(0xFF7B93B8), fontSize = 11.sp, maxLines = 1)
              }
              if (desc.isNotBlank()) {
                MaterialText(desc, color = Color(0xFF9EB0CA), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            // Modern Circular Check Indicator
            Box(
              Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (checked) Green else Color.Transparent)
                .border(1.5.dp, if (checked) Green else Muted, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              if (checked) {
                MaterialText("✓", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF04140D))
              }
            }
          }
        }
      }
    }

    // Bottom Start CTA
    Button(
      onClick = { vm.startSelectedWorkout() },
      enabled = state.selectedWorkoutMachineIds.isNotEmpty(),
      modifier = if (isCompact) Modifier.fillMaxWidth().height(46.dp) else Modifier.align(Alignment.End).width(240.dp).height(46.dp),
      colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
      shape = RoundedCornerShape(12.dp),
    ) {
      Text("▶ トレーニング開始", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
  }
}

@Composable
private fun CategorySegmentedSwitch(
  category: MachineCategory,
  gymCount: Int,
  homeCount: Int,
  modifier: Modifier = Modifier,
  onSelect: (MachineCategory) -> Unit,
) {
  val isGym = category == MachineCategory.GYM
  Row(
    modifier
      .clip(RoundedCornerShape(12.dp))
      .background(Panel2)
      .border(1.dp, Line, RoundedCornerShape(12.dp))
      .padding(3.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Box(
      Modifier
        .weight(1f)
        .clip(RoundedCornerShape(9.dp))
        .background(if (isGym) Blue else Color.Transparent)
        .clickable { onSelect(MachineCategory.GYM) }
        .padding(vertical = 7.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text("🏋 ジム機器 ($gymCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isGym) Color.White else Muted, maxLines = 1)
    }
    Box(
      Modifier
        .weight(1f)
        .clip(RoundedCornerShape(9.dp))
        .background(if (!isGym) GreenSolid else Color.Transparent)
        .clickable { onSelect(MachineCategory.HOME) }
        .padding(vertical = 7.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text("🏠 自宅器具 ($homeCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (!isGym) Color(0xFF04140D) else Muted, maxLines = 1)
    }
  }
}

// ==================== 4. BODY CHECK SCREEN (RESPONSIVE) ====================

@Composable
private fun BodyCheckScreen(state: AppState, vm: AppViewModel) {
  val isCompact = LocalIsCompact.current
  var high by remember { mutableStateOf(state.bodyCheck.systolic.toString()) }
  var low by remember { mutableStateOf(state.bodyCheck.diastolic.toString()) }
  var pulse by remember { mutableStateOf(state.bodyCheck.pulse.toString()) }
  val valid = high.isNotBlank() && low.isNotBlank() && pulse.isNotBlank()

  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Spacer(Modifier.height(if (isCompact) 4.dp else 12.dp))
    Text("トレーニング前の身体チェック", fontSize = if (isCompact) 18.sp else 21.sp, fontWeight = FontWeight.ExtraBold)
    Text("安全にトレーニングを行うために数値を入力してください。", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)

    if (isCompact) {
      Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CompactVitalField("最高血圧", "mmHg", high) { high = it.filter(Char::isDigit).take(3) }
        CompactVitalField("最低血圧", "mmHg", low) { low = it.filter(Char::isDigit).take(3) }
        CompactVitalField("心拍数", "bpm", pulse) { pulse = it.filter(Char::isDigit).take(3) }
      }
    } else {
      Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RequiredNumberCard("最高血圧", high, Modifier.weight(1f)) { high = it.filter(Char::isDigit).take(3) }
        RequiredNumberCard("最低血圧", low, Modifier.weight(1f)) { low = it.filter(Char::isDigit).take(3) }
        RequiredNumberCard("心拍数", pulse, Modifier.weight(1f)) { pulse = it.filter(Char::isDigit).take(3) }
      }
    }

    Spacer(Modifier.height(4.dp))
    Button(
      onClick = {
        vm.setBodyCheck(BodyCheck(high.toInt(), low.toInt(), pulse.toInt()))
        vm.navigate(Screen.Training)
      },
      enabled = valid,
      modifier = if (isCompact) Modifier.fillMaxWidth().height(48.dp) else Modifier.width(240.dp).height(50.dp),
      shape = RoundedCornerShape(14.dp),
      colors = ButtonDefaults.buttonColors(containerColor = Blue),
    ) {
      Text("▶ 開始", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
    Text("ⓘ 体調がすぐれない場合は無理をせず、休憩を取りましょう。", color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
  }
}

@Composable
private fun CompactVitalField(title: String, unit: String, value: String, onValueChange: (String) -> Unit) {
  GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Column(Modifier.weight(1f)) {
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("必須入力 · $unit", color = Muted, fontSize = 11.sp)
      }
      OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
        modifier = Modifier.width(108.dp),
      )
    }
  }
}

@Composable
private fun RequiredNumberCard(title: String, value: String, modifier: Modifier = Modifier, onValueChange: (String) -> Unit) {
  GlassPanel(modifier.height(148.dp), contentPadding = 14.dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
      Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
      OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
        modifier = Modifier.fillMaxWidth(),
      )
      Text("必須入力", color = Muted, fontSize = 11.sp)
    }
  }
}

// ==================== 5. TRAINING SCREEN (PORTRAIT COCKPIT + TABLET 3-COL) ====================

@Composable
private fun TrainingScreen(state: AppState, vm: AppViewModel) {
  val isCompact = LocalIsCompact.current
  val weight = state.trainingWeightInput ?: state.currentTrainingWeight().toString()
  val reps = state.trainingRepsInput
  var restSeconds by remember(state.restDurationSeconds) { mutableStateOf(state.restDurationSeconds.toString()) }
  var showAddMachineDialog by remember { mutableStateOf(false) }
  var editingSet by remember { mutableStateOf<WorkoutSet?>(null) }

  val workoutMachines = state.workoutMachines.ifEmpty { state.machinesForActiveCategory.ifEmpty { state.machines } }
  val addableMachines =
    state.machinesForActiveCategory
      .filterNot { machine -> state.selectedWorkoutMachineIds.contains(machine.id) }
      .ifEmpty { state.machines.filterNot { machine -> state.selectedWorkoutMachineIds.contains(machine.id) } }
  val machineSets = state.workoutSets.filter { it.machineId == state.selectedMachine.id }
  val isRestActive = state.restRemaining > 0 || state.isRestAlarmRinging
  val machineDesc = state.selectedMachine.localizedDescription(state.language)

  if (isCompact) {
    // ==================== MOBILE PORTRAIT ONE-HAND COCKPIT ====================
    Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // 1. Horizontal Machine Pill Strip + Quick Add Button
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          items(workoutMachines) { machine ->
            val selected = machine.id == state.selectedMachine.id
            val done = state.workoutSets.count { it.machineId == machine.id } >= machine.targetSets
            Row(
              Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                  when {
                    selected -> BlueSoft
                    done -> GreenSoft
                    else -> Panel2
                  },
                )
                .border(
                  1.2.dp,
                  when {
                    selected -> Blue
                    done -> Color(0x7734D399)
                    else -> Line
                  },
                  RoundedCornerShape(12.dp),
                )
                .clickable { vm.selectMachine(machine) }
                .padding(horizontal = 11.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              MaterialText("#${machine.number}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
              if (done) MaterialText("✓", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Green)
            }
          }
        }
        Box(
          Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (addableMachines.isNotEmpty()) Panel3 else Panel2)
            .border(1.dp, Line, CircleShape)
            .clickable(enabled = addableMachines.isNotEmpty()) { showAddMachineDialog = true },
          contentAlignment = Alignment.Center,
        ) {
          Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (addableMachines.isNotEmpty()) Color.White else Muted)
        }
      }

      // 2. Rest Countdown Banner (only expanded when resting, compact inline strip otherwise)
      if (isRestActive) {
        CompactRestBanner(
          remainingSeconds = state.restRemaining,
          totalSeconds = state.restDurationSeconds,
          isAlarmRinging = state.isRestAlarmRinging,
          onStopRest = vm::endRestOrStopAlarm,
        )
      }

      // 3. Active Machine Showcase Card
      GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            MachineImage(state.selectedMachine, Modifier.size(80.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                  Modifier.clip(RoundedCornerShape(6.dp)).background(BlueSoft).padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                  Text("${state.selectedMachine.number}号機", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA9BEFF))
                }
                Text(state.selectedMachine.localizedBodyPart(state.language), fontSize = 11.sp, color = Green, fontWeight = FontWeight.SemiBold)
              }
              Text(
                state.selectedMachine.localizedName(state.language),
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (machineDesc.isNotBlank()) {
                MaterialText(machineDesc, fontSize = 11.sp, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
              }
            }
          }

          // Compact Weight & Reps Steppers Side-by-Side
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CompactNumberStepper(
              title = "重量 (${state.weightUnit.label})",
              value = weight,
              onValueChange = vm::setTrainingWeightInput,
              minus = { vm.setTrainingWeightInput(((weight.toIntOrNull() ?: 0) - 5).coerceAtLeast(0).toString()) },
              plus = { vm.setTrainingWeightInput(((weight.toIntOrNull() ?: 0) + 5).toString()) },
              modifier = Modifier.weight(1f),
            )
            CompactNumberStepper(
              title = "回数",
              value = reps,
              onValueChange = vm::setTrainingRepsInput,
              minus = { vm.setTrainingRepsInput(((reps.toIntOrNull() ?: 0) - 1).coerceAtLeast(0).toString()) },
              plus = { vm.setTrainingRepsInput(((reps.toIntOrNull() ?: 0) + 1).toString()) },
              modifier = Modifier.weight(1f),
            )
          }

          // Compact Rest Duration + No-Music Bluetooth Control Row (when not resting)
          if (!isRestActive) {
            Row(
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Panel2)
                .padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("休憩", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.SemiBold)
                Box(
                  Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (state.isSilentBluetoothKeepAliveActive) BlueSoft else Panel3)
                    .border(
                      1.dp,
                      if (state.isSilentBluetoothKeepAliveActive) Blue else Line,
                      RoundedCornerShape(8.dp),
                    )
                    .clickable { vm.toggleNoMusicWorkoutMode() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                  Text(
                    "🎧 無音楽BT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (state.isSilentBluetoothKeepAliveActive) Color(0xFFA9BEFF) else Muted,
                  )
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                  value = restSeconds,
                  onValueChange = {
                    restSeconds = it.filter(Char::isDigit).take(3)
                    restSeconds.toIntOrNull()?.let(vm::setRestDurationSeconds)
                  },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                  modifier = Modifier.width(68.dp).height(46.dp),
                )
                Text("秒", fontSize = 12.sp, color = Muted)
              }
            }
          }

          // Complete Set + Finish Row
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = {
                vm.completeSet(
                  weight.toIntOrNull() ?: 0,
                  reps.toIntOrNull() ?: 0,
                  restSeconds.toIntOrNull() ?: 50,
                )
              },
              modifier = Modifier.weight(1.7f).height(46.dp),
              enabled = !isRestActive && machineSets.size < state.selectedMachine.targetSets,
              colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
              shape = RoundedCornerShape(12.dp),
            ) {
              Text("✓ このセットを完了", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
            Button(
              onClick = { vm.navigate(Screen.FinishBody) },
              modifier = Modifier.weight(0.75f).height(46.dp),
              enabled = !isRestActive,
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Panel3),
            ) {
              Text("終了", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // 4. Machine Set History Card
      GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("このマシンの履歴", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("${machineSets.size} / ${state.selectedMachine.targetSets} 組", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Blue)
          }
          (1..state.selectedMachine.targetSets).forEach { index ->
            val set = machineSets.getOrNull(index - 1)
            SetHistoryRow(index, set, index == machineSets.size + 1, state.weightUnit) { editingSet = it }
          }
        }
      }
    }
  } else {
    // ==================== TABLET LANDSCAPE 3-COLUMN COCKPIT (REFINED & COMPACT) ====================
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassPanel(Modifier.weight(0.82f).fillMaxHeight(), contentPadding = 12.dp) {
        Column {
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("マシン番号", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Button(
              onClick = { showAddMachineDialog = true },
              enabled = addableMachines.isNotEmpty(),
              shape = CircleShape,
              modifier = Modifier.size(32.dp),
              contentPadding = PaddingValues(0.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Panel3, contentColor = Color.White, disabledContainerColor = Panel2, disabledContentColor = Muted),
            ) {
              Text("+", fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
            }
          }
          Text("今日選択したマシンだけを表示", color = Muted, fontSize = 11.sp)
          Spacer(Modifier.height(10.dp))
          Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            MachineGrid(workoutMachines, state.selectedMachine, state.workoutSets, vm::selectMachine)
          }
        }
      }

      GlassPanel(Modifier.weight(1.12f).fillMaxHeight(), contentPadding = 14.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "${state.selectedMachine.number}号機 / ${state.selectedMachine.localizedName(state.language)}",
            fontSize = 17.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          MachineImage(state.selectedMachine, Modifier.size(124.dp))
          if (machineDesc.isNotBlank()) {
            MaterialText(machineDesc, fontSize = 11.sp, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CompactNumberStepper(
              title = "重量 (${state.weightUnit.label})",
              value = weight,
              onValueChange = vm::setTrainingWeightInput,
              minus = { vm.setTrainingWeightInput(((weight.toIntOrNull() ?: 0) - 5).coerceAtLeast(0).toString()) },
              plus = { vm.setTrainingWeightInput(((weight.toIntOrNull() ?: 0) + 5).toString()) },
              modifier = Modifier.weight(1f),
            )
            CompactNumberStepper(
              title = "回数",
              value = reps,
              onValueChange = vm::setTrainingRepsInput,
              minus = { vm.setTrainingRepsInput(((reps.toIntOrNull() ?: 0) - 1).coerceAtLeast(0).toString()) },
              plus = { vm.setTrainingRepsInput(((reps.toIntOrNull() ?: 0) + 1).toString()) },
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(Modifier.weight(1f))
          Button(
            onClick = {
              vm.completeSet(
                weight.toIntOrNull() ?: 0,
                reps.toIntOrNull() ?: 0,
                restSeconds.toIntOrNull() ?: 50,
              )
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            enabled = !isRestActive && machineSets.size < state.selectedMachine.targetSets,
            colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("✓ このセットを完了", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
          }
          Button(
            onClick = { vm.navigate(Screen.FinishBody) },
            modifier = Modifier.fillMaxWidth().height(40.dp),
            enabled = !isRestActive,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Panel3),
          ) {
            Text("終了", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isRestActive) {
          CompactRestBanner(
            remainingSeconds = state.restRemaining,
            totalSeconds = state.restDurationSeconds,
            isAlarmRinging = state.isRestAlarmRinging,
            onStopRest = vm::endRestOrStopAlarm,
          )
        } else {
          GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("トレーニング中", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("休憩", color = Muted, fontSize = 11.sp)
                  Box(
                    Modifier
                      .clip(RoundedCornerShape(8.dp))
                      .background(if (state.isSilentBluetoothKeepAliveActive) BlueSoft else Panel3)
                      .border(
                        1.dp,
                        if (state.isSilentBluetoothKeepAliveActive) Blue else Line,
                        RoundedCornerShape(8.dp),
                      )
                      .clickable { vm.toggleNoMusicWorkoutMode() }
                      .padding(horizontal = 8.dp, vertical = 3.dp),
                  ) {
                    Text(
                      "🎧 無音楽BT",
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = if (state.isSilentBluetoothKeepAliveActive) Color(0xFFA9BEFF) else Muted,
                    )
                  }
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                  value = restSeconds,
                  onValueChange = {
                    restSeconds = it.filter(Char::isDigit).take(3)
                    restSeconds.toIntOrNull()?.let(vm::setRestDurationSeconds)
                  },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                  modifier = Modifier.width(74.dp),
                )
                Text("秒", fontSize = 14.sp, color = Muted)
              }
            }
          }
        }

        GlassPanel(Modifier.weight(1f).fillMaxWidth(), contentPadding = 12.dp) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("このマシンの履歴", fontSize = 15.sp, fontWeight = FontWeight.Bold)
              Text("${state.selectedMachine.targetSets} 組", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Blue)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              (1..state.selectedMachine.targetSets).forEach { index ->
                val set = machineSets.getOrNull(index - 1)
                SetHistoryRow(index, set, index == machineSets.size + 1, state.weightUnit) { editingSet = it }
              }
            }
          }
        }
      }
    }
  }

  if (showAddMachineDialog) {
    AddWorkoutMachineDialog(
      machines = addableMachines,
      onDismiss = { showAddMachineDialog = false },
      onAdd = { machine ->
        vm.addWorkoutMachine(machine)
        showAddMachineDialog = false
      },
    )
  }
  editingSet?.let { set ->
    EditWorkoutSetDialog(
      set = set,
      weightUnit = state.weightUnit,
      onDismiss = { editingSet = null },
      onSave = { updatedWeight, updatedReps ->
        vm.updateWorkoutSet(set.id, updatedWeight, updatedReps)
        editingSet = null
      },
    )
  }
}

@Composable
private fun SetHistoryRow(index: Int, set: WorkoutSet?, isNext: Boolean, weightUnit: WeightUnit, onEdit: (WorkoutSet) -> Unit) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(if (isNext) BlueSoft else Panel2)
        .border(1.dp, if (isNext) Color(0x665B7CFA) else Color.Transparent, RoundedCornerShape(10.dp))
        .padding(horizontal = 10.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      "#$index   ${set?.let { displayWeightFromLb(it.weightKg, weightUnit) } ?: "–"} ${weightUnit.label} × ${set?.reps ?: "–"} 回   ${if (set != null) "✓" else "○"}",
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (set != null) {
      Spacer(Modifier.width(6.dp))
      Box(
        Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(Panel3)
          .clickable { onEdit(set) }
          .padding(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text("修正", fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun CompactRestBanner(remainingSeconds: Int, totalSeconds: Int, isAlarmRinging: Boolean, onStopRest: () -> Unit) {
  val total = totalSeconds.coerceAtLeast(1)
  val remaining = remainingSeconds.coerceIn(0, total)
  val progress = remaining.toFloat() / total.toFloat()
  GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          if (isAlarmRinging) "☕ 休憩終了" else "☕ 休憩中",
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          color = if (isAlarmRinging) Gold else Color.White,
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          Text("$remaining", fontSize = 30.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = Green)
          Text("/ $total 秒", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Muted, modifier = Modifier.padding(bottom = 3.dp))
        }
      }
      Box(
        modifier = Modifier.size(64.dp).clickable { onStopRest() },
        contentAlignment = Alignment.Center,
      ) {
        Canvas(Modifier.fillMaxSize()) {
          val strokeWidth = 7.dp.toPx()
          drawArc(
            color = Panel3,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )
          drawArc(
            color = Green,
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )
        }
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFE53935)))
      }
    }
  }
}

@Composable
private fun CompactNumberStepper(
  title: String,
  value: String,
  onValueChange: (String) -> Unit,
  minus: () -> Unit,
  plus: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier
      .clip(RoundedCornerShape(12.dp))
      .background(Panel2)
      .border(1.dp, Line, RoundedCornerShape(12.dp))
      .padding(horizontal = 8.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(title, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    OutlinedTextField(
      value = value,
      onValueChange = { onValueChange(it.filter(Char::isDigit).take(4)) },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      textStyle = TextStyle(color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
      modifier = Modifier.fillMaxWidth().height(54.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Button(
        onClick = minus,
        shape = CircleShape,
        modifier = Modifier.size(38.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Panel3),
      ) {
        Text("−", fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
      }
      Button(
        onClick = plus,
        shape = CircleShape,
        modifier = Modifier.size(38.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Blue),
      ) {
        Text("+", fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun EditWorkoutSetDialog(set: WorkoutSet, weightUnit: WeightUnit, onDismiss: () -> Unit, onSave: (Int, Int) -> Unit) {
  var weight by remember(set.id, weightUnit) { mutableStateOf(displayWeightFromLb(set.weightKg, weightUnit).toString()) }
  var reps by remember(set.id) { mutableStateOf(set.reps.toString()) }
  val canSave = weight.toIntOrNull() != null && reps.toIntOrNull() != null
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${set.setIndex}セット目を修正", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = weight,
          onValueChange = { weight = it.filter(Char::isDigit).take(4) },
          label = { Text("重量 (${weightUnit.label})", fontSize = 12.sp) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
        )
        OutlinedTextField(
          value = reps,
          onValueChange = { reps = it.filter(Char::isDigit).take(3) },
          label = { Text("回数", fontSize = 12.sp) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onSave(weight.toIntOrNull() ?: 0, reps.toIntOrNull() ?: 0) }, enabled = canSave, shape = RoundedCornerShape(10.dp)) {
        Text("保存", fontSize = 13.sp, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      Button(onClick = onDismiss, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Panel3)) {
        Text("キャンセル", fontSize = 13.sp)
      }
    },
    containerColor = Panel,
    titleContentColor = Color.White,
    textContentColor = Color.White,
  )
}

@Composable
private fun AddWorkoutMachineDialog(machines: List<Machine>, onDismiss: () -> Unit, onAdd: (Machine) -> Unit) {
  val language = LocalAppLanguage.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("マシンを追加", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
    text = {
      if (machines.isEmpty()) {
        Text("追加できるマシンはありません。", color = Muted, fontSize = 13.sp)
      } else {
        LazyColumn(Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(machines) { machine ->
            Row(
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Panel2)
                .border(1.dp, Line, RoundedCornerShape(10.dp))
                .clickable { onAdd(machine) }
                .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              MaterialText("#${machine.number}", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
              Text(machine.icon, fontSize = 17.sp)
              Column(Modifier.weight(1f)) {
                Text(machine.localizedName(language), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(machine.localizedBodyPart(language), color = Muted, fontSize = 11.sp)
              }
              Text("+", color = Green, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Panel3)) {
        Text("閉じる", fontSize = 13.sp)
      }
    },
    containerColor = Panel,
    titleContentColor = Color.White,
    textContentColor = Color.White,
  )
}

@Composable
private fun MachineImage(machine: Machine, modifier: Modifier = Modifier) {
  val language = LocalAppLanguage.current
  val path = machine.localImagePath
  val bitmap = remember(path) {
    path?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it) }
  }
  Box(
    modifier
      .clip(RoundedCornerShape(12.dp))
      .background(Panel2)
      .border(1.dp, Line, RoundedCornerShape(12.dp)),
    contentAlignment = Alignment.Center,
  ) {
    if (bitmap != null) {
      Image(bitmap = bitmap.asImageBitmap(), contentDescription = machine.localizedName(language), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
      Text(machine.icon, fontSize = 26.sp)
    }
  }
}

@Composable
private fun MachineGrid(machines: List<Machine>, current: Machine, sets: List<WorkoutSet>, onSelect: (Machine) -> Unit) {
  val chunks = machines.chunked(3)
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    chunks.forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        row.forEach { machine ->
          val done = sets.count { it.machineId == machine.id } >= machine.targetSets
          val selected = machine.id == current.id
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Box(
              Modifier
                .size(54.dp)
                .clip(CircleShape)
                .border(1.5.dp, if (selected) Blue else if (done) Green else Line, CircleShape)
                .background(if (selected) BlueSoft else if (done) GreenSoft else Panel2)
                .clickable { onSelect(machine) },
              contentAlignment = Alignment.Center,
            ) {
              MaterialText(machine.number, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text(
              if (done) "✓" else if (selected) "現在" else "",
              color = if (done) Green else Blue,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
      }
    }
  }
}

// ==================== 6. FINISH BODY METRICS SCREEN (RESPONSIVE 2-COL / 4-COL) ====================

@Composable
private fun FinishBodyScreen(state: AppState, vm: AppViewModel) {
  val isCompact = LocalIsCompact.current
  var result by remember { mutableStateOf(BodyResult()) }

  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("今日の身体数値", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
    if (isCompact) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        BodyMetricInput("体重 (kg)", result.weightKg, { result = result.copy(weightKg = it) }, Modifier.weight(1f))
        BodyMetricInput("体脂肪率 (%)", result.bodyFatPercent, { result = result.copy(bodyFatPercent = it) }, Modifier.weight(1f))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        BodyMetricInput("筋肉量 (kg)", result.muscleMassKg, { result = result.copy(muscleMassKg = it) }, Modifier.weight(1f))
        BodyMetricInput("体水分率 (%)", result.bodyWaterPercent, { result = result.copy(bodyWaterPercent = it) }, Modifier.weight(1f))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        BodyMetricInput("BMI", result.bmi, { result = result.copy(bmi = it) }, Modifier.weight(1f))
        BodyMetricInput("基礎代謝量", result.basalMetabolism, { result = result.copy(basalMetabolism = it) }, Modifier.weight(1f))
      }
      BodyMetricInput("内臓脂肪", result.visceralFat, { result = result.copy(visceralFat = it) }, Modifier.fillMaxWidth(0.49f))
    } else {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        BodyMetricInput("体重 (kg)", result.weightKg, { result = result.copy(weightKg = it) }, Modifier.weight(1f))
        BodyMetricInput("体脂肪率 (%)", result.bodyFatPercent, { result = result.copy(bodyFatPercent = it) }, Modifier.weight(1f))
        BodyMetricInput("筋肉量 (kg)", result.muscleMassKg, { result = result.copy(muscleMassKg = it) }, Modifier.weight(1f))
        BodyMetricInput("体水分率 (%)", result.bodyWaterPercent, { result = result.copy(bodyWaterPercent = it) }, Modifier.weight(1f))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        BodyMetricInput("BMI", result.bmi, { result = result.copy(bmi = it) }, Modifier.weight(1f))
        BodyMetricInput("基礎代謝量", result.basalMetabolism, { result = result.copy(basalMetabolism = it) }, Modifier.weight(1f))
        BodyMetricInput("内臓脂肪", result.visceralFat, { result = result.copy(visceralFat = it) }, Modifier.weight(1f))
        Spacer(Modifier.weight(1f))
      }
    }
    Spacer(Modifier.height(4.dp))
    Button(
      onClick = { vm.saveFinishedWorkout(result) },
      modifier = if (isCompact) Modifier.fillMaxWidth().height(46.dp) else Modifier.width(200.dp).height(46.dp),
      colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
      shape = RoundedCornerShape(12.dp),
    ) {
      Text("保存", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
  }
}

@Composable
private fun BodyMetricInput(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
  OutlinedTextField(
    value = value,
    onValueChange = { raw -> onValueChange(raw.filter { it.isDigit() || it == '.' }.take(8)) },
    label = { Text(label, fontSize = 11.sp) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold),
    modifier = modifier,
  )
}

// ==================== 7. HISTORY SCREEN (PORTRAIT STACK + TABLET 3-COL) ====================

@Composable
private fun HistoryScreen(state: AppState, vm: AppViewModel) {
  val isCompact = LocalIsCompact.current
  val initialDate = state.sessions.firstOrNull()?.date ?: LocalDate.now()
  var selectedDate by remember(state.sessions) { mutableStateOf(initialDate) }
  var displayedMonth by remember(selectedDate) { mutableStateOf(selectedDate.withDayOfMonth(1)) }
  val daySessions = state.sessions.filter { it.date == selectedDate }.sortedBy { it.startedAt }
  var selectedSessionId by remember(selectedDate, daySessions) { mutableStateOf(daySessions.firstOrNull()?.id.orEmpty()) }
  val selectedSession = daySessions.firstOrNull { it.id == selectedSessionId } ?: daySessions.firstOrNull()
  val selectedSessionSets = selectedSession?.let { session -> state.savedSets.filter { it.sessionId == session.id }.sortedBy { it.completedAt } }.orEmpty()

  if (isCompact) {
    Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Calendar Card
      GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("履歴", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Text(
              selectedDate.format(DateTimeFormatter.ofPattern("yyyy/MM/dd")),
              color = Green,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
          CompactCalendarGrid(
            marked = state.sessions.map { it.date }.toSet(),
            month = displayedMonth,
            selected = selectedDate,
            onMonthChange = { month ->
              displayedMonth = month
              selectedDate = state.sessions.map { it.date }.filter { it.year == month.year && it.monthValue == month.monthValue }.minOrNull() ?: month
            },
          ) { selectedDate = it }
        }
      }

      // Day Sessions Picker (when multiple sessions exist on same day)
      if (daySessions.size > 1) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(daySessions) { session ->
            val sel = session.id == selectedSession?.id
            Box(
              Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (sel) BlueSoft else Panel2)
                .border(1.dp, if (sel) Blue else Line, RoundedCornerShape(10.dp))
                .clickable { selectedSessionId = session.id }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
              MaterialText(session.startedAt.format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Session Detail Card
      GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        WorkoutSessionDetailContent(state, vm, selectedSession, selectedSessionSets)
      }
    }
  } else {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassPanel(Modifier.width(260.dp).fillMaxHeight(), contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("履歴", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          CompactCalendarGrid(
            marked = state.sessions.map { it.date }.toSet(),
            month = displayedMonth,
            selected = selectedDate,
            onMonthChange = { month ->
              displayedMonth = month
              selectedDate = state.sessions.map { it.date }.filter { it.year == month.year && it.monthValue == month.monthValue }.minOrNull() ?: month
            },
          ) { selectedDate = it }
          Text("選択日: ${selectedDate.format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(state.language.locale))}", color = Muted, fontSize = 11.sp)
        }
      }
      GlassPanel(Modifier.weight(0.9f).fillMaxHeight(), contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("完了したトレーニング", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("${daySessions.size} 件", color = Muted, fontSize = 11.sp)
          }
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(daySessions) { session ->
              val sets = state.savedSets.filter { it.sessionId == session.id }
              val sel = session.id == selectedSession?.id
              Row(
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (sel) BlueSoft else Panel2)
                  .border(1.dp, if (sel) Color(0x665B7CFA) else Color.Transparent, RoundedCornerShape(10.dp))
                  .clickable { selectedSessionId = session.id }
                  .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(Modifier.weight(1f)) {
                  MaterialText("${session.startedAt.format(DateTimeFormatter.ofPattern("HH:mm"))} - ${session.endedAt?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "--:--"}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text("${sets.size} セット", color = Muted, fontSize = 11.sp)
                }
                Text("修正", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.editWorkoutSession(session.id) })
                Text("削除", color = Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.deleteWorkoutSession(session.id) })
              }
            }
          }
        }
      }
      GlassPanel(Modifier.weight(1.1f).fillMaxHeight(), contentPadding = 12.dp) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
          WorkoutSessionDetailContent(state, vm, selectedSession, selectedSessionSets)
        }
      }
    }
  }
}

@Composable
private fun WorkoutSessionDetailContent(
  state: AppState,
  vm: AppViewModel,
  selectedSession: com.vibecodingjapan.gymplayer.WorkoutSession?,
  selectedSessionSets: List<WorkoutSet>,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("トレーニング詳細", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    if (selectedSession == null) {
      Text("この日に運動記録はありません。", color = Muted, fontSize = 13.sp)
      return
    }
    Text("トレーニング前", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA9BEFF))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      MiniStatChip("血圧", "${selectedSession.systolic}/${selectedSession.diastolic}", Modifier.weight(1f))
      MiniStatChip("心拍数", "${selectedSession.pulse} bpm", Modifier.weight(1f))
      MiniStatChip("開始時間", selectedSession.startedAt.format(DateTimeFormatter.ofPattern("HH:mm")), Modifier.weight(1f))
    }

    Text("セット記録", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Green)
    selectedSessionSets.groupBy { it.machineId }.values.forEach { machineSets ->
      val first = machineSets.first()
      val localizedMachineName = state.machines.firstOrNull { it.id == first.machineId }?.localizedName(state.language) ?: first.machineName
      Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Panel2).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text("${first.machineNumber}号機 / $localizedMachineName", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        machineSets.sortedBy { it.setIndex }.forEach { set ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${set.setIndex}セット目", color = Muted, fontSize = 11.sp)
            Text(
              "${displayWeightFromLb(set.weightKg, state.weightUnit)} ${state.weightUnit.label} × ${set.reps} 回 · ${set.completedAt.format(DateTimeFormatter.ofPattern("HH:mm"))}",
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
    if (selectedSessionSets.isEmpty()) {
      Text("セット記録はありません。", color = Muted, fontSize = 12.sp)
    }

    Text("トレーニング後", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Orange)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      MiniStatChip("体重", selectedSession.weightKg?.let { "%.1f kg".format(it) } ?: "-", Modifier.weight(1f))
      MiniStatChip("体脂肪率", selectedSession.bodyFatPercent?.let { "%.1f%%".format(it) } ?: "-", Modifier.weight(1f))
      MiniStatChip("筋肉量", selectedSession.muscleMassKg?.let { "%.1f kg".format(it) } ?: "-", Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      MiniStatChip("体水分率", selectedSession.bodyWaterPercent?.let { "%.1f%%".format(it) } ?: "-", Modifier.weight(1f))
      MiniStatChip("BMI", selectedSession.bmi?.let { "%.1f".format(it) } ?: "-", Modifier.weight(1f))
      MiniStatChip("基礎代謝量", selectedSession.basalMetabolism?.let { "%.0f".format(it) } ?: "-", Modifier.weight(1f))
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = { vm.editWorkoutSession(selectedSession.id) },
        modifier = Modifier.weight(1f).height(42.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Blue),
      ) {
        Text("この記録を修正", fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
      Button(
        onClick = { vm.deleteWorkoutSession(selectedSession.id) },
        modifier = Modifier.weight(1f).height(42.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD93838)),
      ) {
        Text("この記録を削除", fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun MiniStatChip(label: String, value: String, modifier: Modifier = Modifier) {
  Column(
    modifier.clip(RoundedCornerShape(10.dp)).background(Panel2).border(1.dp, Line, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(label, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    MaterialText(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
  }
}

private data class HistorySetEditForm(val setId: String, val weight: String, val reps: String)

@Composable
private fun HistoryEditScreen(state: AppState, vm: AppViewModel) {
  val isCompact = LocalIsCompact.current
  val session = state.sessions.firstOrNull { it.id == state.historyEditSessionId }
  val sets = session?.let { currentSession -> state.savedSets.filter { it.sessionId == currentSession.id }.sortedWith(compareBy<WorkoutSet> { it.completedAt }.thenBy { it.setIndex }) }.orEmpty()
  if (session == null) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text("履歴を修正", fontSize = 18.sp, fontWeight = FontWeight.Bold)
      Text("修正する記録が見つかりません。", color = Muted, fontSize = 13.sp)
      Button(onClick = vm::cancelHistoryEdit, shape = RoundedCornerShape(10.dp)) { Text("履歴に戻る", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
    return
  }

  var systolic by remember(session.id) { mutableStateOf(session.systolic.toString()) }
  var diastolic by remember(session.id) { mutableStateOf(session.diastolic.toString()) }
  var pulse by remember(session.id) { mutableStateOf(session.pulse.toString()) }
  var weightKg by remember(session.id) { mutableStateOf(session.weightKg?.let { "%.1f".format(it) }.orEmpty()) }
  var bodyFatPercent by remember(session.id) { mutableStateOf(session.bodyFatPercent?.let { "%.1f".format(it) }.orEmpty()) }
  var muscleMassKg by remember(session.id) { mutableStateOf(session.muscleMassKg?.let { "%.1f".format(it) }.orEmpty()) }
  var bodyWaterPercent by remember(session.id) { mutableStateOf(session.bodyWaterPercent?.let { "%.1f".format(it) }.orEmpty()) }
  var bmi by remember(session.id) { mutableStateOf(session.bmi?.let { "%.1f".format(it) }.orEmpty()) }
  var basalMetabolism by remember(session.id) { mutableStateOf(session.basalMetabolism?.let { "%.0f".format(it) }.orEmpty()) }
  var visceralFat by remember(session.id) { mutableStateOf(session.visceralFat?.let { "%.1f".format(it) }.orEmpty()) }
  var setForms by remember(session.id, sets, state.weightUnit) {
    mutableStateOf(
      sets.map { set ->
        HistorySetEditForm(set.id, displayWeightFromLb(set.weightKg, state.weightUnit).toString(), set.reps.toString())
      },
    )
  }
  val canSave =
    systolic.toIntOrNull() != null &&
      diastolic.toIntOrNull() != null &&
      pulse.toIntOrNull() != null &&
      (weightKg.isBlank() || weightKg.toDoubleOrNull() != null) &&
      (bodyFatPercent.isBlank() || bodyFatPercent.toDoubleOrNull() != null) &&
      (muscleMassKg.isBlank() || muscleMassKg.toDoubleOrNull() != null) &&
      (bodyWaterPercent.isBlank() || bodyWaterPercent.toDoubleOrNull() != null) &&
      (bmi.isBlank() || bmi.toDoubleOrNull() != null) &&
      (basalMetabolism.isBlank() || basalMetabolism.toDoubleOrNull() != null) &&
      (visceralFat.isBlank() || visceralFat.toDoubleOrNull() != null) &&
      setForms.all { it.weight.toIntOrNull() != null && it.reps.toIntOrNull() != null }

  val onSave = {
    val updatedSets =
      sets.map { set ->
        val form = setForms.firstOrNull { it.setId == set.id }
        if (form == null) set else set.copy(weightKg = displayWeightToLb(form.weight.toIntOrNull() ?: 0, state.weightUnit), reps = form.reps.toIntOrNull() ?: 0)
      }
    vm.saveHistoryEdit(
      session.copy(
        systolic = systolic.toIntOrNull() ?: session.systolic,
        diastolic = diastolic.toIntOrNull() ?: session.diastolic,
        pulse = pulse.toIntOrNull() ?: session.pulse,
        weightKg = weightKg.toDoubleOrNull(),
        bodyFatPercent = bodyFatPercent.toDoubleOrNull(),
        muscleMassKg = muscleMassKg.toDoubleOrNull(),
        bodyWaterPercent = bodyWaterPercent.toDoubleOrNull(),
        bmi = bmi.toDoubleOrNull(),
        basalMetabolism = basalMetabolism.toDoubleOrNull(),
        visceralFat = visceralFat.toDoubleOrNull(),
      ),
      updatedSets,
    )
  }

  Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
      Column {
        Text("履歴を修正", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        MaterialText(session.startedAt.format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")), color = Muted, fontSize = 11.sp)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = vm::cancelHistoryEdit, modifier = Modifier.height(38.dp), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Panel3), contentPadding = PaddingValues(horizontal = 12.dp)) {
          Text("キャンセル", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Button(onClick = onSave, enabled = canSave, modifier = Modifier.height(38.dp), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
          Text("完了", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }
    }

    val editBody: @Composable () -> Unit = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("トレーニング前", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BodyMetricInput("最高血圧", systolic, { systolic = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
          BodyMetricInput("最低血圧", diastolic, { diastolic = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
          BodyMetricInput("心拍数", pulse, { pulse = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
        }
        Text("トレーニング後", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BodyMetricInput("体重 (kg)", weightKg, { weightKg = it }, Modifier.weight(1f))
          BodyMetricInput("体脂肪率 (%)", bodyFatPercent, { bodyFatPercent = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BodyMetricInput("筋肉量 (kg)", muscleMassKg, { muscleMassKg = it }, Modifier.weight(1f))
          BodyMetricInput("体水分率 (%)", bodyWaterPercent, { bodyWaterPercent = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BodyMetricInput("BMI", bmi, { bmi = it }, Modifier.weight(1f))
          BodyMetricInput("基礎代謝量", basalMetabolism, { basalMetabolism = it }, Modifier.weight(1f))
          BodyMetricInput("内臓脂肪", visceralFat, { visceralFat = it }, Modifier.weight(1f))
        }
      }
    }

    val editSets: @Composable () -> Unit = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("セット記録", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (sets.isEmpty()) {
          Text("セット記録はありません。", color = Muted, fontSize = 12.sp)
        } else {
          sets.forEach { set ->
            val form = setForms.firstOrNull { it.setId == set.id } ?: HistorySetEditForm(set.id, "", "")
            val localizedMachineName = state.machines.firstOrNull { it.id == set.machineId }?.localizedName(state.language) ?: set.machineName
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Panel2).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("${set.machineNumber}号機 / $localizedMachineName / ${set.setIndex}セット目", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BodyMetricInput("重量 (${state.weightUnit.label})", form.weight, { value -> setForms = setForms.map { if (it.setId == set.id) it.copy(weight = value.filter(Char::isDigit).take(4)) else it } }, Modifier.weight(1f))
                BodyMetricInput("回数", form.reps, { value -> setForms = setForms.map { if (it.setId == set.id) it.copy(reps = value.filter(Char::isDigit).take(3)) else it } }, Modifier.weight(1f))
              }
            }
          }
        }
      }
    }

    if (isCompact) {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) { editBody() }
        GlassPanel(Modifier.fillMaxWidth(), contentPadding = 12.dp) { editSets() }
      }
    } else {
      Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassPanel(Modifier.weight(1f).fillMaxHeight(), contentPadding = 12.dp) {
          Column(Modifier.verticalScroll(rememberScrollState())) { editBody() }
        }
        GlassPanel(Modifier.weight(1f).fillMaxHeight(), contentPadding = 12.dp) {
          Column(Modifier.verticalScroll(rememberScrollState())) { editSets() }
        }
      }
    }
  }
}

@Composable
private fun CompactCalendarGrid(
  marked: Set<LocalDate>,
  month: LocalDate,
  selected: LocalDate,
  onMonthChange: (LocalDate) -> Unit,
  onSelect: (LocalDate) -> Unit,
) {
  val today = LocalDate.now()
  val first = month.withDayOfMonth(1)
  val locale = LocalAppLanguage.current.locale
  val leadingBlanks = first.dayOfWeek.value - 1
  val monthDays = (1..first.lengthOfMonth()).map { first.withDayOfMonth(it) }
  val cells = (List<LocalDate?>(leadingBlanks) { null } + monthDays).let { days ->
    days + List((7 - days.size % 7) % 7) { null }
  }
  Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
      Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Panel2).clickable { onMonthChange(first.minusMonths(1)) }, contentAlignment = Alignment.Center) {
        Text("‹", fontSize = 18.sp, fontWeight = FontWeight.Bold)
      }
      MaterialText(first.format(DateTimeFormatter.ofPattern("yyyy MMMM", locale)), fontSize = 14.sp, fontWeight = FontWeight.Bold)
      Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Panel2).clickable { onMonthChange(first.plusMonths(1)) }, contentAlignment = Alignment.Center) {
        Text("›", fontSize = 18.sp, fontWeight = FontWeight.Bold)
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      java.time.DayOfWeek.entries.forEach { day ->
        Text(
          day.getDisplayName(java.time.format.TextStyle.SHORT, locale),
          color = Muted,
          fontSize = 11.sp,
          modifier = Modifier.weight(1f),
          textAlign = TextAlign.Center,
        )
      }
    }
    cells.chunked(7).forEach { week ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        week.forEach { day ->
          if (day == null) {
            Spacer(Modifier.weight(1f).height(32.dp))
          } else {
            val isSelected = day == selected
            val hasWorkout = marked.contains(day)
            val background =
              when {
                isSelected -> Green
                hasWorkout -> BlueSoft
                else -> Color.Transparent
              }
            val contentColor = if (isSelected) Color(0xFF04140D) else if (hasWorkout) Color(0xFFA9BEFF) else Color.White
            val borderColor = if (day == today) Orange else if (hasWorkout && !isSelected) Color(0x775B7CFA) else Color.Transparent
            Box(
              Modifier
                .weight(1f)
                .height(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(background)
                .border(1.5.dp, borderColor, RoundedCornerShape(9.dp))
                .clickable { onSelect(day) },
              contentAlignment = Alignment.Center,
            ) {
              MaterialText("${day.dayOfMonth}", color = contentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

// ==================== 8. IN-APP BROWSER (WEB STUDIO) ====================

@Composable
private fun WebStudioScreen(state: AppState, vm: AppViewModel) {
  val targetUrl = remember(state.language.code, state.weightUnit.label) {
    "$WEB_STUDIO_URL/?embedded=1&lang=${Uri.encode(state.language.code)}&unit=${Uri.encode(state.weightUnit.label)}"
  }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var progress by remember { mutableStateOf(0) }
  var canGoBack by remember { mutableStateOf(false) }
  var loadError by remember { mutableStateOf(false) }
  var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
      pendingFileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
      pendingFileCallback = null
    }

  DisposableEffect(Unit) {
    onDispose {
      CookieManager.getInstance().flush()
      pendingFileCallback?.onReceiveValue(null)
      pendingFileCallback = null
      webViewRef?.apply {
        stopLoading()
        destroy()
      }
      webViewRef = null
    }
  }

  Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    // Minimal Native Embedded App Header (No URL Bar / No Browser Chrome)
    Row(
      Modifier
        .fillMaxWidth()
        .height(38.dp)
        .padding(horizontal = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (canGoBack) {
        BrowserIconButton("←", true) { webViewRef?.goBack() }
      }
      Text(
        "Webレポート・マシン管理",
        fontSize = 15.sp,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      BrowserIconButton("↻", true) {
        if (!vm.isNetworkAvailable()) {
          loadError = true
          vm.openWebStudio()
        } else {
          loadError = false
          webViewRef?.reload()
        }
      }
      BrowserIconButton("✕", true) { vm.navigate(Screen.Home) }
    }

    if (progress in 1..99 && !loadError) {
      LinearProgressIndicator(
        progress = { progress / 100f },
        modifier = Modifier.fillMaxWidth().height(2.5.dp).clip(RoundedCornerShape(100.dp)),
        color = Green,
        trackColor = Panel2,
      )
    }

    Box(
      Modifier
        .weight(1f)
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(Panel)
        .border(1.dp, Line, RoundedCornerShape(14.dp)),
    ) {
      if (loadError) {
        Column(
          Modifier.fillMaxSize().padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text("📡", fontSize = 36.sp)
          Spacer(Modifier.height(10.dp))
          Text("インターネット接続が必要です", fontSize = 17.sp, fontWeight = FontWeight.Bold)
          Spacer(Modifier.height(6.dp))
          Text(
            "この機能にはインターネット接続が必要です。ネットワーク環境のある場所でご利用ください。",
            color = Muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
          )
          Spacer(Modifier.height(16.dp))
          Button(
            onClick = {
              if (!vm.isNetworkAvailable()) {
                vm.openWebStudio()
              } else {
                loadError = false
                webViewRef?.loadUrl(targetUrl)
              }
            },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Blue),
          ) {
            Text("再試行", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        }
      } else {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { context ->
            WebView(context).apply {
              layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              settings.loadWithOverviewMode = true
              settings.useWideViewPort = true
              settings.allowFileAccess = true
              settings.allowContentAccess = true
              settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
              CookieManager.getInstance().setAcceptCookie(true)
              CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

              webViewClient =
                object : WebViewClient() {
                  override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
                  override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    canGoBack = view?.canGoBack() == true
                  }
                  override fun onPageFinished(view: WebView?, url: String?) {
                    canGoBack = view?.canGoBack() == true
                    CookieManager.getInstance().flush()
                    val payload =
                      org.json.JSONObject()
                        .put("email", state.session.email)
                        .put("lang", state.language.code)
                        .put("unit", state.weightUnit.label)
                        .toString()
                    view?.evaluateJavascript("window.applyAppContext && window.applyAppContext($payload);", null)
                  }
                  override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) loadError = true
                  }
                }

              webChromeClient =
                object : WebChromeClient() {
                  override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress = newProgress
                  }
                  override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                  ): Boolean {
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = filePathCallback
                    filePickerLauncher.launch("image/*")
                    return true
                  }
                }

              webViewRef = this
              loadUrl(targetUrl)
            }
          },
        )
      }
    }
  }
}

@Composable
private fun BrowserIconButton(symbol: String, enabled: Boolean, onClick: () -> Unit) {
  Box(
    Modifier
      .size(32.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(if (enabled) Panel2 else Color.Transparent)
      .clickable(enabled = enabled) { onClick() },
    contentAlignment = Alignment.Center,
  ) {
    Text(symbol, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (enabled) Color.White else Muted)
  }
}

// ==================== 9. SETTINGS SCREEN (RESPONSIVE STACK + 2-COL) ====================

@Composable
private fun SettingsScreen(
  state: AppState,
  vm: AppViewModel,
  updateState: AppUpdateUiState,
  updateManager: AppUpdateManager,
) {
  val isCompact = LocalIsCompact.current
  var email by remember { mutableStateOf(state.session.email.ifBlank { "name@example.com" }) }
  var password by remember { mutableStateOf("") }
  var languageMenuExpanded by remember { mutableStateOf(false) }

  LaunchedEffect(state.session.email) {
    if (state.session.email.isNotBlank()) {
      email = state.session.email
    }
  }

  val authCard: @Composable () -> Unit = {
    GlassPanel(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.session.loggedIn) {
          // Polished Logged-In Status Card (hides email/password input fields)
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(Panel2)
              .border(1.dp, Color(0x5534D399), RoundedCornerShape(14.dp))
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(40.dp)
                  .clip(CircleShape)
                  .background(GreenSoft)
                  .border(1.dp, Green, CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                MaterialText("✓", color = Green, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("ログイン成功", color = Green, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text("クラウド同期が利用できます", color = Muted, fontSize = 12.sp)
              }
            }

            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Panel)
                .border(1.dp, Line, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text("アカウント", color = Muted, fontSize = 11.sp)
              MaterialText(
                text = state.session.email.ifBlank { "-" },
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            Button(
              onClick = {
                password = ""
                vm.logout()
              },
              modifier = Modifier.fillMaxWidth().height(44.dp),
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = Color(0x29F87171),
                contentColor = Danger,
              ),
              border = BorderStroke(1.dp, Color(0x66F87171)),
            ) {
              Text("ログアウト", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("ログイン", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Text("アカウントにログインして、データをクラウドに同期します。", color = Muted, fontSize = 12.sp)
            OutlinedTextField(
              value = email,
              onValueChange = { email = it },
              label = { Text("メールアドレス", fontSize = 12.sp) },
              singleLine = true,
              textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = password,
              onValueChange = { password = it },
              label = { Text("パスワード", fontSize = 12.sp) },
              singleLine = true,
              visualTransformation = PasswordVisualTransformation(),
              textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = { vm.login(email, password) },
              modifier = Modifier.fillMaxWidth().height(44.dp),
              shape = RoundedCornerShape(10.dp),
            ) {
              Text("ログイン", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("表示言語", color = Muted, fontSize = 11.sp)
          Box(Modifier.fillMaxWidth()) {
            Button(
              onClick = { languageMenuExpanded = true },
              modifier = Modifier.fillMaxWidth().height(42.dp),
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Panel2),
              border = BorderStroke(1.dp, Line),
            ) {
              MaterialText("${state.language.displayName}  ▾", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            DropdownMenu(expanded = languageMenuExpanded, onDismissRequest = { languageMenuExpanded = false }) {
              AppLanguage.entries.forEach { language ->
                DropdownMenuItem(
                  text = { MaterialText(language.displayName) },
                  onClick = {
                    vm.setLanguage(language)
                    languageMenuExpanded = false
                  },
                )
              }
            }
          }
        }
      }
    }
  }

  val prefsCard: @Composable () -> Unit = {
    GlassPanel(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column {
            Text("同期", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Text("ログイン状態: ${if (state.session.loggedIn) "ログイン済み" else "未ログイン"}", fontSize = 12.sp, color = if (state.session.loggedIn) Green else Muted)
          }
          Button(
            onClick = { vm.sync() },
            modifier = Modifier.height(40.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
          ) {
            Text("同期する", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
          }
        }
        Text("アプリ起動時はネットワーク確認を行わず、ログアウトするまでローカル保存データで利用できます。", color = Muted, fontSize = 11.sp)

        // Check for Latest Version (directly below Sync)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Panel2)
            .border(1.dp, Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("最新バージョンを確認", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
              "現在のバージョン: v${updateState.currentVersionName} (${updateState.currentVersionCode})",
              fontSize = 11.sp,
              color = Muted,
            )
            updateState.statusMessage?.let { status ->
              Text(status, fontSize = 11.sp, color = Cyan)
            }
          }
          Button(
            onClick = { updateManager.checkForUpdate(isManual = true) },
            enabled = !updateState.isChecking,
            modifier = Modifier.height(38.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Blue, contentColor = Color.White),
          ) {
            Text(
              if (updateState.isChecking) "確認中..." else "バージョン確認",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        // Direct Web Studio Access
        Button(
          onClick = { vm.openWebStudio() },
          modifier = Modifier.fillMaxWidth().height(42.dp),
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Panel2),
          border = BorderStroke(1.dp, Color(0x66FB923C)),
        ) {
          Text("🌐 Webレポート・マシン管理", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("重量単位", fontSize = 15.sp, fontWeight = FontWeight.Bold)
          Text("マシン重量だけに適用します。利用者の体重は常に kg で保存・表示します。", color = Muted, fontSize = 11.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WeightUnit.entries.forEach { unit ->
              val selected = state.weightUnit == unit
              Button(
                onClick = { vm.setWeightUnit(unit) },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (selected) GreenSolid else Panel2,
                  contentColor = if (selected) Color(0xFF04140D) else Color.White,
                ),
              ) {
                MaterialText(unit.label.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
              }
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("音量", fontSize = 15.sp, fontWeight = FontWeight.Bold)
          Text("休憩開始とセット完了の音声", color = Muted, fontSize = 11.sp)
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MaterialText("${(state.restVoiceVolume * 100).roundToInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
            Slider(
              value = state.restVoiceVolume,
              onValueChange = vm::setRestVoiceVolume,
              valueRange = 0.5f..1f,
              colors = SliderDefaults.colors(thumbColor = Green, activeTrackColor = Green),
              modifier = Modifier.weight(1f),
            )
          }
          Text("休憩終了アラーム", color = Muted, fontSize = 11.sp)
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MaterialText("${state.restAlarmVolume.roundToInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
            Slider(
              value = state.restAlarmVolume,
              onValueChange = vm::setRestAlarmVolume,
              valueRange = 50f..100f,
              colors = SliderDefaults.colors(thumbColor = Blue, activeTrackColor = Blue),
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }

  if (isCompact) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      authCard()
      prefsCard()
    }
  } else {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Column(Modifier.weight(0.9f).verticalScroll(rememberScrollState())) { authCard() }
      Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState())) { prefsCard() }
    }
  }
}

// ==================== SHARED MODERN SURFACE ====================

@Composable
private fun AppUpdateDialog(
  updateState: AppUpdateUiState,
  updateManager: AppUpdateManager,
) {
  when (val stage = updateState.dialogStage) {
    AppUpdateDialogStage.None -> Unit

    AppUpdateDialogStage.Checking -> {
      AlertDialog(
        onDismissRequest = {},
        title = { Text("最新バージョンを確認", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("最新バージョンを確認しています...", fontSize = 13.sp)
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Blue)
          }
        },
        confirmButton = {},
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCE7),
      )
    }

    is AppUpdateDialogStage.UpToDate -> {
      AlertDialog(
        onDismissRequest = updateManager::dismissDialog,
        title = { Text("最新バージョンです", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("現在お使いのアプリは最新バージョンです。", fontSize = 14.sp, lineHeight = 20.sp)
            MaterialText(
              "v${stage.currentVersionName} (${stage.currentVersionCode})",
              color = Muted,
              fontSize = 12.sp,
            )
          }
        },
        confirmButton = {
          Button(onClick = updateManager::dismissDialog, shape = RoundedCornerShape(10.dp)) {
            Text("OK", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCE7),
      )
    }

    is AppUpdateDialogStage.UpdateAvailable -> {
      val release = stage.release
      AlertDialog(
        onDismissRequest = updateManager::dismissDialog,
        title = { Text("新しいバージョンがあります", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("最新バージョンが利用可能です。ダウンロードして更新しますか？", fontSize = 14.sp, lineHeight = 20.sp)
            MaterialText(
              "v${updateState.currentVersionName} (${updateState.currentVersionCode})  →  v${release.versionName} (${release.versionCode})",
              color = Green,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
            )
            if (release.releaseNotes.isNotBlank()) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(Panel2)
                  .border(1.dp, Line, RoundedCornerShape(10.dp))
                  .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text("更新内容", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                MaterialText(release.releaseNotes, color = Color(0xFFD5DCE7), fontSize = 12.sp, lineHeight = 18.sp)
              }
            }
          }
        },
        confirmButton = {
          Button(
            onClick = { updateManager.startDownloadAndInstall(release) },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
          ) {
            Text("ダウンロードして更新", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
          }
        },
        dismissButton = {
          Button(
            onClick = updateManager::dismissDialog,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Panel3),
          ) {
            Text("あとで", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCE7),
      )
    }

    is AppUpdateDialogStage.Downloading -> {
      val percent = (stage.progress * 100f).roundToInt().coerceIn(0, 100)
      val downloadedMb = stage.bytesTransferred / (1024f * 1024f)
      val totalMb = stage.totalBytes / (1024f * 1024f)
      AlertDialog(
        onDismissRequest = {},
        title = { Text("ダウンロード中", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("APK をダウンロードしています...", fontSize = 13.sp)
            if (stage.totalBytes > 0L) {
              LinearProgressIndicator(
                progress = { stage.progress },
                modifier = Modifier.fillMaxWidth(),
                color = Green,
              )
              MaterialText(
                String.format(java.util.Locale.US, "%d%%  (%.1f / %.1f MB)", percent, downloadedMb, totalMb),
                color = Muted,
                fontSize = 12.sp,
              )
            } else {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Green)
            }
          }
        },
        confirmButton = {},
        dismissButton = {
          Button(
            onClick = updateManager::dismissDialog,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Panel3),
          ) {
            Text("キャンセル", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCE7),
      )
    }

    is AppUpdateDialogStage.InstallPermissionRequired -> {
      AlertDialog(
        onDismissRequest = updateManager::dismissDialog,
        title = { Text("インストール許可が必要です", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Text(
            "このアプリからのインストールを許可してから、インストールを続行してください。",
            fontSize = 14.sp,
            lineHeight = 20.sp,
          )
        },
        confirmButton = {
          Button(
            onClick = updateManager::openUnknownSourcesSettings,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Blue),
          ) {
            Text("設定を開く", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          Button(
            onClick = updateManager::retryPendingInstall,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GreenSolid, contentColor = Color(0xFF04140D)),
          ) {
            Text("インストールを続行", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCE7),
      )
    }

    is AppUpdateDialogStage.ReadyToInstall -> {
      AlertDialog(
        onDismissRequest = updateManager::dismissDialog,
        title = { Text("インストール準備完了", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Text(
            "インストーラーを起動しました。画面の案内に従って更新を完了してください。",
            fontSize = 14.sp,
            lineHeight = 20.sp,
          )
        },
        confirmButton = {
          Button(
            onClick = updateManager::dismissDialog,
            shape = RoundedCornerShape(10.dp),
          ) {
            Text("閉じる", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          Button(
            onClick = updateManager::retryPendingInstall,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Panel3),
          ) {
            Text("もう一度インストールを開く", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCE7),
      )
    }

    is AppUpdateDialogStage.Error -> {
      AlertDialog(
        onDismissRequest = updateManager::dismissDialog,
        title = { Text("アップデートエラー", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
          Text(stage.message, fontSize = 14.sp, lineHeight = 20.sp)
        },
        confirmButton = {
          Button(
            onClick = {
              val retry = stage.retryRelease
              if (retry != null) {
                updateManager.startDownloadAndInstall(retry)
              } else {
                updateManager.checkForUpdate(isManual = true)
              }
            },
            shape = RoundedCornerShape(10.dp),
          ) {
            Text("再試行", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          Button(
            onClick = updateManager::dismissDialog,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Panel3),
          ) {
            Text("閉じる", fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCE7),
      )
    }
  }
}

@Composable
private fun GlassPanel(modifier: Modifier = Modifier, contentPadding: Dp = 14.dp, content: @Composable () -> Unit) {
  Card(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xE00F1828)),
    border = BorderStroke(1.dp, Line),
  ) {
    Box(Modifier.padding(contentPadding)) { content() }
  }
}

@Composable
private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateWithLifecycleCompat(): androidx.compose.runtime.State<T> {
  return collectAsStateWithLifecycle()
}
