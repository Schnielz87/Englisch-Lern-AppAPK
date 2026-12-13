package de.englischlernen.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import de.englischlernen.app.domain.Exercise
import de.englischlernen.app.ui.components.LocalAppContainer
import de.englischlernen.app.ui.session.TypeInView
import de.englischlernen.app.ui.theme.FundbruederTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Uebersetzungs-Uebung: Sprechen/Tippen-Umschalter muss sichtbar sein (auch ohne Spracherkennungsdienst). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SpeakOptionScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun translationOffersSpeaking() {
        val container = (rule.activity.application as EnglishApp).container
        val ex = Exercise.TypeIn(
            key = "s:a1_01:1",
            instruction = "Übersetze den Satz ins Englische\nSchreibe den deutschen Satz auf Englisch in das Feld.",
            prompt = "Wie buchstabiert man das?",
            accepted = listOf("How do you spell that?"),
            hint = "Erstes Wort: „How“",
        )
        rule.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                FundbruederTheme(darkTheme = false) {
                    androidx.compose.material3.Surface {
                        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) {
                            TypeInView(ex, answered = false, onAnswer = {}, onSpoken = {})
                        }
                    }
                }
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Sprechen", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onRoot().captureRoboImage("build/screenshots/30_translation_speak.png")
    }
}
