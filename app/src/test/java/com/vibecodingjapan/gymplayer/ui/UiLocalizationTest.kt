package com.vibecodingjapan.gymplayer.ui

import com.vibecodingjapan.gymplayer.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class UiLocalizationTest {
  @Test
  fun translatesCoreNavigationAndTtsText() {
    assertEquals("Settings", localizeUiText("設定", AppLanguage.ENGLISH))
    assertEquals("设置", localizeUiText("設定", AppLanguage.CHINESE))
    assertEquals("휴식을 시작합니다", localizeUiText("休憩に入ります", AppLanguage.KOREAN))
    assertEquals("休憩終了", localizeUiText("休憩終了", AppLanguage.JAPANESE))
    assertEquals("休息结束", localizeUiText("休憩終了", AppLanguage.CHINESE))
    assertEquals("Rest finished", localizeUiText("休憩終了", AppLanguage.ENGLISH))
    assertEquals("휴식 종료", localizeUiText("休憩終了", AppLanguage.KOREAN))
    assertEquals(
      "这个功能是需要互联网的，请在有网络的环境下再去使用",
      localizeUiText("この機能にはインターネット接続が必要です。ネットワーク環境のある場所でご利用ください。", AppLanguage.CHINESE),
    )
    assertEquals("健身房", localizeUiText("ジムトレ", AppLanguage.CHINESE))
    assertEquals("居家练", localizeUiText("自宅トレ", AppLanguage.CHINESE))
    assertEquals("官网报表", localizeUiText("Web管理", AppLanguage.CHINESE))
  }

  @Test
  fun JapaneseAndUserContentArePreserved() {
    assertEquals("設定", localizeUiText("設定", AppLanguage.JAPANESE))
    assertEquals("My Track", localizeUiText("My Track", AppLanguage.CHINESE))
  }

  @Test
  fun translatesUpdateAndLoggedInUiStringsAcrossLanguages() {
    assertEquals("检查是否有最新版", localizeUiText("最新バージョンを確認", AppLanguage.CHINESE))
    assertEquals("Check for latest version", localizeUiText("最新バージョンを確認", AppLanguage.ENGLISH))
    assertEquals("최신 버전 확인", localizeUiText("最新バージョンを確認", AppLanguage.KOREAN))

    assertEquals("检测到新版本，是否下载更新？", localizeUiText("最新バージョンが利用可能です。ダウンロードして更新しますか？", AppLanguage.CHINESE))
    assertEquals("A newer version is available. Download and update now?", localizeUiText("最新バージョンが利用可能です。ダウンロードして更新しますか？", AppLanguage.ENGLISH))
    assertEquals("최신 버전이 있습니다. 다운로드하여 업데이트하시겠습니까?", localizeUiText("最新バージョンが利用可能です。ダウンロードして更新しますか？", AppLanguage.KOREAN))

    assertEquals("登录成功", localizeUiText("ログイン成功", AppLanguage.CHINESE))
    assertEquals("Login successful", localizeUiText("ログイン成功", AppLanguage.ENGLISH))
    assertEquals("로그인 성공", localizeUiText("ログイン成功", AppLanguage.KOREAN))

    assertEquals("退出登录", localizeUiText("ログアウト", AppLanguage.CHINESE))
    assertEquals("Sign out", localizeUiText("ログアウト", AppLanguage.ENGLISH))
    assertEquals("로그아웃", localizeUiText("ログアウト", AppLanguage.KOREAN))
  }
}
