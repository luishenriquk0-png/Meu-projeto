package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.astra.settings.EditorSettings
import com.example.astra.settings.SessionSnapshot
import com.example.astra.settings.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Astra Editor", appName)
  }

  @Test
  fun `settings repository persists zoomPercent`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = SettingsRepository(context)
    val snapshot =
      SessionSnapshot(
        settings = EditorSettings(fontSizeSp = 14, zoomPercent = 160),
      )

    repo.saveSession(snapshot)
    val loaded = repo.loadSession()
    assertEquals(14, loaded.settings.fontSizeSp)
    assertEquals(160, loaded.settings.zoomPercent)
  }
}
