package de.englischlernen.app

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.speech.RecognitionService
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.englischlernen.app.speech.SpeechInput
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Diktat per Sprache: Umschalter sichtbar, erkannter Satz wird Wort fuer Wort bewertet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SpokenDictationTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun fakeRecognitionService() {
        // Spracherkennung "installieren", damit die App den Sprechmodus anbietet.
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val ri = ResolveInfo().apply { serviceInfo = ServiceInfo().apply { packageName = "fake.asr"; name = "fake.asr.Service" } }
        shadowOf(app.packageManager).addResolveInfoForIntent(Intent(RecognitionService.SERVICE_INTERFACE), ri)
        shadowOf(app.packageManager).addServiceIfNotPresent(ComponentName("fake.asr", "fake.asr.Service"))
    }

    private fun waitFor(text: String) = rule.waitUntil(15_000) {
        rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Suppress("UNCHECKED_CAST")
    private fun speak(text: String) {
        val speech = (rule.activity.application as EnglishApp).container.speech
        val f = SpeechInput::class.java.getDeclaredField("_state").apply { isAccessible = true }
        rule.runOnUiThread { (f.get(speech) as MutableStateFlow<SpeechInput.State>).value = SpeechInput.State.Result(listOf(text)) }
    }

    @Test
    fun speakDictationAndSeeWordFeedback() {
        waitFor("Expedition beginnen")
        rule.onNodeWithText("Expedition beginnen").performClick()
        rule.onNodeWithText("Weiter").performClick()
        waitFor("Bei A1 starten")
        rule.onNodeWithText("Bei A1 starten").performClick()
        waitFor("Dein nächster Fund")
        rule.onNodeWithText("Training").performClick()
        waitFor("Hörtraining")
        rule.onNodeWithText("Hörtraining").performClick()
        // Erste Hoeruebung ist ein Diktat (kurze A1-Saetze)
        waitFor("Hör zu und sprich nach")
        shot("20_dictation_speak")
        speak("the keys are on my table")
        waitFor("Du hast gesagt")
        shot("21_dictation_feedback")
        rule.onNodeWithText("Weiter").performClick()
    }
}
