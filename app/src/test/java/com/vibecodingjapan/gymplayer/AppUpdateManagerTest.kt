package com.vibecodingjapan.gymplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

  @Test
  fun parseReleaseMetadataJsonParsesFullPayload() {
    val json =
      """
      {
        "versionCode": 5,
        "versionName": "2.2",
        "apkPath": "app_releases/gymplayer-ver5.apk",
        "downloadUrl": "",
        "releaseNotes": "Added in-app update\nImproved settings UI"
      }
      """.trimIndent()

    val release = parseReleaseMetadataJson(json)
    assertNotNull(release)
    assertEquals(5, release!!.versionCode)
    assertEquals("2.2", release.versionName)
    assertEquals("app_releases/gymplayer-ver5.apk", release.apkPath)
    assertEquals("", release.downloadUrl)
    assertEquals("Added in-app update\nImproved settings UI", release.releaseNotes)
  }

  @Test
  fun parseReleaseMetadataJsonHandlesMinimalAndExtraFields() {
    val json =
      """
      {
        "versionCode": 6,
        "extraObj": {"nested": [1, 2, 3]},
        "deprecated": false,
        "notes": null
      }
      """.trimIndent()

    val release = parseReleaseMetadataJson(json)
    assertNotNull(release)
    assertEquals(6, release!!.versionCode)
    assertEquals("v6", release.versionName)
    assertEquals("app_releases/gymplayer-ver6.apk", resolveApkStoragePath(release))
  }

  @Test
  fun parseReleaseMetadataJsonRejectsInvalidOrMissingVersionCode() {
    assertNull(parseReleaseMetadataJson("{}"))
    assertNull(parseReleaseMetadataJson("""{"versionCode": 0}"""))
    assertNull(parseReleaseMetadataJson("not-json"))
  }

  @Test
  fun parseApkVersionFromFileNameMatchesConvention() {
    assertEquals(2, parseApkVersionFromFileName("gymplayer-ver2.apk"))
    assertEquals(12, parseApkVersionFromFileName("gymplayer-ver12.apk"))
    assertEquals(5, parseApkVersionFromFileName("GYMPLAYER-VER5.APK"))
    assertNull(parseApkVersionFromFileName("latest.json"))
    assertNull(parseApkVersionFromFileName("gymplayer-debug.apk"))
  }

  @Test
  fun resolveApkStoragePathNormalizesRelativeAndDefaultPaths() {
    assertEquals(
      "app_releases/gymplayer-ver5.apk",
      resolveApkStoragePath(AppReleaseInfo(versionCode = 5, versionName = "2.2")),
    )
    assertEquals(
      "app_releases/custom.apk",
      resolveApkStoragePath(AppReleaseInfo(versionCode = 5, versionName = "2.2", apkPath = "custom.apk")),
    )
    assertEquals(
      "app_releases/gymplayer-ver5.apk",
      resolveApkStoragePath(AppReleaseInfo(versionCode = 5, versionName = "2.2", apkPath = "/app_releases/gymplayer-ver5.apk")),
    )
  }

  @Test
  fun isNewerVersionComparesVersionCodeAndSemanticName() {
    assertTrue(isNewerVersion(4, "2.1", 5, "2.2"))
    assertFalse(isNewerVersion(4, "2.1", 4, "2.1"))
    assertFalse(isNewerVersion(5, "2.2", 4, "2.1"))
    assertTrue(isNewerVersion(4, "2.1", 4, "2.2"))
    assertTrue(isNewerVersion(4, "2.1.0", 4, "2.1.1"))
    assertFalse(isNewerVersion(4, "2.1.1", 4, "2.1.0"))
  }
}
