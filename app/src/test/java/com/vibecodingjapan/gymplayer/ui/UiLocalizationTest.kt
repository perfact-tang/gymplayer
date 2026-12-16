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
}
