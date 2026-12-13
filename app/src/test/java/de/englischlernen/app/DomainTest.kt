package de.englischlernen.app

import de.englischlernen.app.data.db.DailyActivityEntity
import de.englischlernen.app.data.db.VocabCardEntity
import de.englischlernen.app.domain.AnswerChecker
import de.englischlernen.app.domain.AnswerChecker.Verdict
import de.englischlernen.app.domain.Ranks
import de.englischlernen.app.domain.SpacedRepetition
import de.englischlernen.app.domain.Streak
import de.englischlernen.app.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {

    @Test
    fun answerCheckerIsTolerant() {
        assertEquals(Verdict.CORRECT, AnswerChecker.check("i'm fine, thanks", listOf("I am fine, thanks.")))
        assertEquals(Verdict.CORRECT, AnswerChecker.check("  Hello!! ", listOf("hello")))
        assertEquals(Verdict.CORRECT, AnswerChecker.check("He doesn’t like coffee", listOf("He does not like coffee.")))
        assertEquals(Verdict.TYPO, AnswerChecker.check("umbrela", listOf("umbrella")))
        assertEquals(Verdict.WRONG, AnswerChecker.check("cat", listOf("dog")))
        assertEquals(Verdict.WRONG, AnswerChecker.check("", listOf("dog")))
        // kurze Woerter: kein Tippfehler-Bonus
        assertEquals(Verdict.WRONG, AnswerChecker.check("in", listOf("on")))
    }

    @Test
    fun speechSimilarity() {
        assertEquals(1.0, AnswerChecker.speechSimilarity("thank you very much", "Thank you very much."), 0.001)
        assertTrue(AnswerChecker.speechSimilarity("thank you much", "Thank you very much.") in 0.5..0.9)
        assertTrue(AnswerChecker.speechSimilarity("banana", "Thank you very much.") < 0.2)
    }

    @Test
    fun wordMarksForSpokenDictation() {
        val all = AnswerChecker.wordMarks("i'm fine thanks", "I'm fine, thanks.")
        assertEquals(listOf("I'm", "fine,", "thanks."), all.map { it.first })
        assertTrue(all.all { it.second })
        val partial = AnswerChecker.wordMarks("she is a teacher", "She is a good teacher.")
        assertEquals(listOf(true, true, true, false, true), partial.map { it.second })
        // Erkennung schreibt oft Zahlen/Kleinbuchstaben – Grossschreibung egal, Tippfehler bei langen Woertern toleriert
        assertTrue(AnswerChecker.wordMarks("see you tomorow", "See you tomorrow.").all { it.second })
        assertTrue(AnswerChecker.wordMarks("", "Hello").none { it.second })
    }

    @Test
    fun spokenAnswersForAllExerciseTypes() {
        // Uebersetzung: alternative Loesung, Kurzform, ohne Satzzeichen
        val t = AnswerChecker.spokenAnswer(listOf("how do you spell that"), listOf("How do you spell that?"))!!
        assertTrue(t.correct); assertTrue(t.spoken.all { it.second }); assertTrue(t.missing.isEmpty())
        // Uebersetzung falsch: Woerter fehlen
        val wrong = AnswerChecker.spokenAnswer(listOf("how are you"), listOf("How do you spell that?"))!!
        assertFalse(wrong.correct); assertTrue(wrong.missing.isNotEmpty())
        // Lueckentext: nur das Wort ODER der ganze Satz
        val gap = "I ___ from Austria."
        assertTrue(AnswerChecker.spokenAnswer(listOf("am"), listOf("am", "'m"), gap)!!.correct)
        assertTrue(AnswerChecker.spokenAnswer(listOf("I am from Austria"), listOf("am", "'m"), gap)!!.correct)
        assertFalse(AnswerChecker.spokenAnswer(listOf("I is from Austria"), listOf("am", "'m"), gap)!!.correct)
        // Vokabel: mehrere Erkennungs-Alternativen, eine passt
        assertTrue(AnswerChecker.spokenAnswer(listOf("umbrela", "umbrella"), listOf("umbrella"))!!.correct)
        assertFalse(AnswerChecker.spokenAnswer(listOf("table"), listOf("umbrella"))!!.correct)
    }

    @Test
    fun spokenFeedbackShowsOnlyWhatWasSaid() {
        // Nutzer sagt nur "Thank you" -> gezeigt wird genau das (gruen), "very much" fehlt
        val r = AnswerChecker.spokenAnswer(listOf("Thank you"), listOf("Thank you very much."))!!
        assertFalse(r.correct)
        assertEquals(listOf("Thank" to true, "you" to true), r.spoken)
        assertEquals(listOf("very", "much"), r.missing)
        // Falsches Wort wird rot markiert, fehlendes separat genannt
        val w = AnswerChecker.spokenAnswer(listOf("she is a teacher"), listOf("She is a good teacher."))!!
        assertEquals(listOf(true, true, true, true), w.spoken.map { it.second })
        assertEquals(listOf("good"), w.missing)
        val x = AnswerChecker.spokenAnswer(listOf("she was a teacher"), listOf("She is a teacher."))!!
        assertEquals(listOf("she" to true, "was" to false, "a" to true, "teacher" to true), x.spoken)
        assertEquals(listOf("is"), x.missing)
        // Komplett richtig: nichts fehlt
        assertTrue(AnswerChecker.spokenAnswer(listOf("thank you very much"), listOf("Thank you very much."))!!.missing.isEmpty())
    }

    @Test
    fun spacedRepetitionMovesBoxes() {
        val now = 1_000_000L
        val card = VocabCardEntity("v:x:0", "a1", "x", "hello", "hallo", box = 1, dueAt = now, lapses = 0, reviews = 0)
        val up = SpacedRepetition.schedule(card, correct = true, now = now)
        assertEquals(2, up.box)
        assertTrue(up.dueAt > now)
        val down = SpacedRepetition.schedule(up.copy(box = 5), correct = false, now = now)
        assertEquals(1, down.box)
        assertEquals(1, down.lapses)
        val max = SpacedRepetition.schedule(card.copy(box = SpacedRepetition.MAX_BOX), true, now)
        assertEquals(SpacedRepetition.MAX_BOX, max.box)
    }

    @Test
    fun streakCounting() {
        val days = listOf(10L, 9L, 8L, 5L).map { DailyActivityEntity(it, xp = 10) }
        assertEquals(3, Streak.current(days, today = 10))
        assertEquals(3, Streak.current(days, today = 11)) // gestern zaehlt noch
        assertEquals(0, Streak.current(days, today = 13))
        assertEquals(3, Streak.longest(days))
    }

    @Test
    fun ranks() {
        assertEquals(0, Ranks.of(0).minXp)
        assertEquals(250, Ranks.of(300).minXp)
        assertEquals(null, Ranks.of(50_000).nextXp)
    }

    @Test
    fun versionComparison() {
        assertTrue(UpdateChecker.isNewer("1.0.1", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("0.9", "1.0.0"))
    }
}
