package com.vibecodingjapan.gymplayer

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.firebase.storage.FileDownloadTask
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Firebase Storage layout for GymPlayer in-app updates:
 *
 * 1. Primary metadata file: `app_releases/latest.json`
 *    ```json
 *    {
 *      "versionCode": 5,
 *      "versionName": "2.2",
 *      "apkPath": "app_releases/gymplayer-ver5.apk",
 *      "downloadUrl": "",
 *      "releaseNotes": "Bug fixes and improvements"
 *    }
 *    ```
 *    - `versionCode` (required): integer Android versionCode.
 *    - `versionName` (optional): display version string (defaults to `"v<versionCode>"`).
 *    - `apkPath` (optional): Firebase Storage path relative to bucket root or under `app_releases/`.
 *      Defaults to `"app_releases/gymplayer-ver<versionCode>.apk"` when both `apkPath` and `downloadUrl` are blank.
 *    - `downloadUrl` (optional): `gs://` or `https://` download URL.
 *    - `releaseNotes` (optional): short release notes shown in the update dialog.
 *
 * 2. Fallback auto-detection:
 *    If `app_releases/latest.json` is missing, the manager lists `app_releases/` and selects the
 *    highest-numbered APK matching `gymplayer-ver<N>.apk`.
 */
object AppReleaseStorageConfig {
  const val RELEASES_DIR = "app_releases"
  const val LATEST_METADATA_PATH = "app_releases/latest.json"
  const val MAX_METADATA_BYTES = 256L * 1024L
  const val UPDATES_CACHE_SUBDIR = "updates"
}

data class AppReleaseInfo(
  val versionCode: Int,
  val versionName: String,
  val apkPath: String = "",
  val downloadUrl: String = "",
  val releaseNotes: String = "",
)

sealed interface AppUpdateDialogStage {
  data object None : AppUpdateDialogStage
  data object Checking : AppUpdateDialogStage
  data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : AppUpdateDialogStage
  data class UpdateAvailable(val release: AppReleaseInfo) : AppUpdateDialogStage
  data class Downloading(
    val release: AppReleaseInfo,
    val progress: Float,
    val bytesTransferred: Long,
    val totalBytes: Long,
  ) : AppUpdateDialogStage

  data class InstallPermissionRequired(val release: AppReleaseInfo, val apkFilePath: String) : AppUpdateDialogStage
  data class ReadyToInstall(val release: AppReleaseInfo, val apkFilePath: String) : AppUpdateDialogStage
  data class Error(
    val message: String,
    val retryRelease: AppReleaseInfo? = null,
  ) : AppUpdateDialogStage
}

data class AppUpdateUiState(
  val currentVersionCode: Int = BuildConfig.VERSION_CODE,
  val currentVersionName: String = BuildConfig.VERSION_NAME,
  val isChecking: Boolean = false,
  val latestRelease: AppReleaseInfo? = null,
  val dialogStage: AppUpdateDialogStage = AppUpdateDialogStage.None,
  val statusMessage: String? = null,
)

private val APK_VERSION_REGEX = Regex("^gymplayer-ver(\\d+)\\.apk$", RegexOption.IGNORE_CASE)

internal fun parseApkVersionFromFileName(fileName: String): Int? =
  APK_VERSION_REGEX.matchEntire(fileName.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()

internal fun resolveApkStoragePath(release: AppReleaseInfo): String {
  val trimmedPath = release.apkPath.trim().trimStart('/')
  if (trimmedPath.isNotEmpty()) {
    return if (trimmedPath.contains('/')) trimmedPath else "${AppReleaseStorageConfig.RELEASES_DIR}/$trimmedPath"
  }
  return "${AppReleaseStorageConfig.RELEASES_DIR}/gymplayer-ver${release.versionCode}.apk"
}

internal fun isNewerVersion(
  currentVersionCode: Int,
  currentVersionName: String,
  remoteVersionCode: Int,
  remoteVersionName: String,
): Boolean {
  if (remoteVersionCode != currentVersionCode) {
    return remoteVersionCode > currentVersionCode
  }
  return compareSemanticVersionNames(remoteVersionName, currentVersionName) > 0
}

internal fun compareSemanticVersionNames(remote: String, current: String): Int {
  val remoteParts = extractNumericVersionParts(remote)
  val currentParts = extractNumericVersionParts(current)
  if (remoteParts.isEmpty() || currentParts.isEmpty()) return 0
  val maxLen = maxOf(remoteParts.size, currentParts.size)
  for (i in 0 until maxLen) {
    val r = remoteParts.getOrElse(i) { 0 }
    val c = currentParts.getOrElse(i) { 0 }
    if (r != c) return r.compareTo(c)
  }
  return 0
}

private fun extractNumericVersionParts(versionName: String): List<Int> {
  val cleaned = versionName.trim().removePrefix("v").removePrefix("V")
  if (cleaned.isEmpty()) return emptyList()
  return cleaned.split('.', '-', '_').mapNotNull { segment ->
    val digits = segment.takeWhile { it.isDigit() }
    digits.toIntOrNull()
  }
}

/**
 * Pure Kotlin JSON parser for `app_releases/latest.json` so release metadata parsing is
 * deterministic and unit-testable without Android runtime org.json stubs.
 */
internal fun parseReleaseMetadataJson(json: String): AppReleaseInfo? {
  val fields = parseFlatJsonObject(json) ?: return null
  val versionCode = fields["versionCode"]?.toIntOrNull() ?: return null
  if (versionCode <= 0) return null
  val versionName = fields["versionName"]?.trim().orEmpty().ifBlank { "v$versionCode" }
  val apkPath = fields["apkPath"]?.trim().orEmpty().ifBlank { fields["fileName"]?.trim().orEmpty() }
  val downloadUrl = fields["downloadUrl"]?.trim().orEmpty()
  val releaseNotes = fields["releaseNotes"]?.trim().orEmpty()
  return AppReleaseInfo(
    versionCode = versionCode,
    versionName = versionName,
    apkPath = apkPath,
    downloadUrl = downloadUrl,
    releaseNotes = releaseNotes,
  )
}

private fun parseFlatJsonObject(input: String): Map<String, String>? {
  val s = input.trim()
  if (s.length < 2 || s.first() != '{' || s.last() != '}') return null
  val result = linkedMapOf<String, String>()
  var i = 1

  fun skipWs() {
    while (i < s.length && s[i].isWhitespace()) i++
  }

  fun readString(): String? {
    if (i >= s.length || s[i] != '"') return null
    i++
    val sb = StringBuilder()
    while (i < s.length) {
      val ch = s[i++]
      when (ch) {
        '"' -> return sb.toString()
        '\\' -> {
          if (i >= s.length) return null
          when (val esc = s[i++]) {
            '"', '\\', '/' -> sb.append(esc)
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            'u' -> {
              if (i + 4 > s.length) return null
              val hex = s.substring(i, i + 4)
              val code = hex.toIntOrNull(16) ?: return null
              sb.append(code.toChar())
              i += 4
            }
            else -> sb.append(esc)
          }
        }
        else -> sb.append(ch)
      }
    }
    return null
  }

  fun skipNested(openChar: Char, closeChar: Char): Boolean {
    var depth = 0
    while (i < s.length) {
      when (val ch = s[i]) {
        '"' -> if (readString() == null) return false
        openChar -> {
          depth++
          i++
        }
        closeChar -> {
          depth--
          i++
          if (depth == 0) return true
        }
        else -> i++
      }
    }
    return false
  }

  while (i < s.length) {
    skipWs()
    if (i < s.length && s[i] == '}') return result
    val key = readString() ?: return null
    skipWs()
    if (i >= s.length || s[i] != ':') return null
    i++
    skipWs()
    if (i >= s.length) return null
    when (s[i]) {
      '"' -> {
        val value = readString() ?: return null
        result[key] = value
      }
      '{' -> if (!skipNested('{', '}')) return null
      '[' -> if (!skipNested('[', ']')) return null
      else -> {
        val start = i
        while (i < s.length && s[i] != ',' && s[i] != '}' && !s[i].isWhitespace()) i++
        val token = s.substring(start, i)
        if (token.isEmpty()) return null
        if (token != "null") result[key] = token
      }
    }
    skipWs()
    if (i < s.length && s[i] == ',') {
      i++
      continue
    }
    if (i < s.length && s[i] == '}') return result
    return null
  }
  return null
}

class AppUpdateManager(
  private val context: Context,
  private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
  private val currentVersionName: String = BuildConfig.VERSION_NAME,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val storage: FirebaseStorage by lazy { FirebaseStorage.getInstance() }
  private var activeDownloadTask: FileDownloadTask? = null
  private var startupCheckStarted = false

  private val _state =
    MutableStateFlow(
      AppUpdateUiState(
        currentVersionCode = currentVersionCode,
        currentVersionName = currentVersionName,
      ),
    )
  val state: StateFlow<AppUpdateUiState> = _state

  fun isOnline(): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  fun checkOnStartup() {
    if (startupCheckStarted) return
    startupCheckStarted = true
    checkForUpdate(isManual = false)
  }

  fun checkForUpdate(isManual: Boolean) {
    if (_state.value.isChecking) return
    if (!isOnline()) {
      if (isManual) {
        _state.update {
          it.copy(
            statusMessage = "オフラインです。ネットワークがありません。",
            dialogStage = AppUpdateDialogStage.Error("オフラインです。ネットワークがありません。"),
          )
        }
      }
      return
    }

    scope.launch {
      _state.update {
        it.copy(
          isChecking = true,
          dialogStage = if (isManual) AppUpdateDialogStage.Checking else it.dialogStage,
        )
      }

      val result = runCatching { withContext(Dispatchers.IO) { fetchLatestRelease() } }
      result
        .onSuccess { release ->
          if (release != null && isNewerVersion(currentVersionCode, currentVersionName, release.versionCode, release.versionName)) {
            _state.update {
              it.copy(
                isChecking = false,
                latestRelease = release,
                statusMessage = "新しいバージョンがあります (v${release.versionName})",
                dialogStage = AppUpdateDialogStage.UpdateAvailable(release),
              )
            }
          } else {
            _state.update {
              it.copy(
                isChecking = false,
                latestRelease = release,
                statusMessage = if (isManual) "現在お使いのアプリは最新バージョンです。" else it.statusMessage,
                dialogStage =
                  if (isManual) {
                    AppUpdateDialogStage.UpToDate(currentVersionName, currentVersionCode)
                  } else {
                    AppUpdateDialogStage.None
                  },
              )
            }
          }
        }
        .onFailure { error ->
          if (error is CancellationException) throw error
          _state.update {
            it.copy(
              isChecking = false,
              statusMessage = if (isManual) "アップデートの確認に失敗しました。" else it.statusMessage,
              dialogStage =
                if (isManual) {
                  AppUpdateDialogStage.Error("アップデートの確認に失敗しました。")
                } else {
                  AppUpdateDialogStage.None
                },
            )
          }
        }
    }
  }

  private suspend fun fetchLatestRelease(): AppReleaseInfo? {
    val metadataRef = storage.reference.child(AppReleaseStorageConfig.LATEST_METADATA_PATH)
    val metadataBytes =
      try {
        metadataRef.getBytes(AppReleaseStorageConfig.MAX_METADATA_BYTES).await()
      } catch (e: StorageException) {
        if (e.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND) {
          null
        } else {
          throw e
        }
      }

    if (metadataBytes != null) {
      val parsed = parseReleaseMetadataJson(metadataBytes.toString(Charsets.UTF_8))
      if (parsed != null) return parsed
    }

    // Fallback: auto-detect latest `app_releases/gymplayer-verN.apk`
    val listResult = storage.reference.child(AppReleaseStorageConfig.RELEASES_DIR).listAll().await()
    val bestItem =
      listResult.items
        .mapNotNull { ref -> parseApkVersionFromFileName(ref.name)?.let { code -> code to ref } }
        .maxByOrNull { it.first }
        ?: return null

    val (versionCode, ref) = bestItem
    return AppReleaseInfo(
      versionCode = versionCode,
      versionName = "ver$versionCode",
      apkPath = ref.path.trimStart('/'),
    )
  }

  fun startDownloadAndInstall(release: AppReleaseInfo) {
    if (!isOnline()) {
      _state.update {
        it.copy(dialogStage = AppUpdateDialogStage.Error("オフラインです。ネットワークがありません。", retryRelease = release))
      }
      return
    }

    scope.launch {
      _state.update {
        it.copy(
          dialogStage = AppUpdateDialogStage.Downloading(
            release = release,
            progress = 0f,
            bytesTransferred = 0L,
            totalBytes = 0L,
          ),
        )
      }

      val downloadResult =
        runCatching {
          withContext(Dispatchers.IO) {
            val updatesDir = File(context.cacheDir, AppReleaseStorageConfig.UPDATES_CACHE_SUBDIR).apply { mkdirs() }
            updatesDir.listFiles()?.forEach { oldFile ->
              if (oldFile.name.endsWith(".apk", ignoreCase = true)) oldFile.delete()
            }
            val targetFile = File(updatesDir, "gymplayer-ver${release.versionCode}.apk")
            downloadApkToFile(release, targetFile)
            targetFile
          }
        }

      downloadResult
        .onSuccess { apkFile ->
          activeDownloadTask = null
          launchInstaller(release, apkFile)
        }
        .onFailure { error ->
          activeDownloadTask = null
          if (error is CancellationException) return@onFailure
          _state.update {
            it.copy(
              dialogStage = AppUpdateDialogStage.Error(
                message = "ダウンロードに失敗しました。",
                retryRelease = release,
              ),
            )
          }
        }
    }
  }

  private suspend fun downloadApkToFile(release: AppReleaseInfo, targetFile: File) {
    val directUrl = release.downloadUrl.trim()
    val storageRef: StorageReference? =
      when {
        release.apkPath.isNotBlank() -> storage.reference.child(resolveApkStoragePath(release))
        directUrl.startsWith("gs://") || directUrl.contains("firebasestorage.googleapis.com") ->
          storage.getReferenceFromUrl(directUrl)
        directUrl.startsWith("http://") || directUrl.startsWith("https://") -> null
        else -> storage.reference.child(resolveApkStoragePath(release))
      }

    if (storageRef != null) {
      val task = storageRef.getFile(targetFile)
      activeDownloadTask = task
      task.addOnProgressListener { snapshot ->
        val total = snapshot.totalByteCount.coerceAtLeast(0L)
        val transferred = snapshot.bytesTransferred.coerceAtLeast(0L)
        val progress = if (total > 0L) (transferred.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        _state.update {
          it.copy(
            dialogStage = AppUpdateDialogStage.Downloading(
              release = release,
              progress = progress,
              bytesTransferred = transferred,
              totalBytes = total,
            ),
          )
        }
      }
      task.await()
    } else {
      downloadViaHttp(directUrl, release, targetFile)
    }
  }

  private fun downloadViaHttp(urlString: String, release: AppReleaseInfo, targetFile: File) {
    val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
      connectTimeout = 15_000
      readTimeout = 30_000
      instanceFollowRedirects = true
    }
    try {
      val responseCode = connection.responseCode
      if (responseCode !in 200..299) {
        throw IllegalStateException("HTTP $responseCode")
      }
      val totalBytes = connection.contentLengthLong.coerceAtLeast(0L)
      var downloaded = 0L
      connection.inputStream.use { input ->
        targetFile.outputStream().use { output ->
          val buffer = ByteArray(16 * 1024)
          while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            downloaded += read
            val progress = if (totalBytes > 0L) (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
            _state.update {
              it.copy(
                dialogStage = AppUpdateDialogStage.Downloading(
                  release = release,
                  progress = progress,
                  bytesTransferred = downloaded,
                  totalBytes = totalBytes,
                ),
              )
            }
          }
        }
      }
    } finally {
      connection.disconnect()
    }
  }

  fun launchInstaller(release: AppReleaseInfo, apkFile: File) {
    if (!apkFile.exists()) {
      _state.update {
        it.copy(dialogStage = AppUpdateDialogStage.Error("ダウンロードに失敗しました。", retryRelease = release))
      }
      return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
      _state.update {
        it.copy(dialogStage = AppUpdateDialogStage.InstallPermissionRequired(release, apkFile.absolutePath))
      }
      return
    }
    runCatching {
      val apkUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
      val installIntent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(apkUri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(installIntent)
    }
      .onSuccess {
        _state.update {
          it.copy(dialogStage = AppUpdateDialogStage.ReadyToInstall(release, apkFile.absolutePath))
        }
      }
      .onFailure {
        _state.update {
          it.copy(dialogStage = AppUpdateDialogStage.Error("インストーラーを起動できませんでした。", retryRelease = release))
        }
      }
  }

  fun openUnknownSourcesSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val intent =
        Intent(
          Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
          Uri.parse("package:${context.packageName}"),
        ).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching { context.startActivity(intent) }
    }
  }

  fun retryPendingInstall() {
    when (val stage = _state.value.dialogStage) {
      is AppUpdateDialogStage.InstallPermissionRequired -> launchInstaller(stage.release, File(stage.apkFilePath))
      is AppUpdateDialogStage.ReadyToInstall -> launchInstaller(stage.release, File(stage.apkFilePath))
      else -> Unit
    }
  }

  fun dismissDialog() {
    activeDownloadTask?.cancel()
    activeDownloadTask = null
    _state.update { it.copy(dialogStage = AppUpdateDialogStage.None) }
  }

  fun close() {
    activeDownloadTask?.cancel()
    activeDownloadTask = null
    scope.cancel()
  }
}
