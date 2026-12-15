package app.auriel.nocean

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.auriel.nocean.data.Note
import app.auriel.nocean.data.NoteRepository
import androidx.work.WorkManager
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35, 36])
class LaunchTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun openSettingsAndReturn() {
        assertFalse(WorkManager.isInitialized())
        val repo = NoteRepository.get(ui.activity)
        repo.save(Note("sample", title = "Saved note", createdAt = 1, updatedAt = 2))
        ui.activity.getSharedPreferences("settings", 0).edit().putString("theme", "PEPPER").apply()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Saved note").performClick()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithContentDescription("More").performClick()
        ui.onNodeWithText("Settings").performClick()
        ui.onNodeWithText("Appearance").assertExists()
        ui.onNodeWithText("View on GitHub").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("About").assertExists()
        ui.onNodeWithText("Nocean ${BuildConfig.VERSION_NAME}").assertExists()
        ui.onNodeWithContentDescription("Back to notes").performClick()
        ui.onNodeWithText("Nocean").assertExists()
        assertFalse(WorkManager.isInitialized())
        WorkManager.getInstance(ui.activity)
    }
}
