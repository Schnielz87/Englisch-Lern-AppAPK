package de.englischlernen.app.domain

import java.text.Normalizer

/** Bewertet freie Texteingaben tolerant (Gross/Klein, Satzzeichen, Kurzformen, kleine Tippfehler). */
object AnswerChecker {

    enum class Verdict { CORRECT, TYPO, WRONG }

    private val contractions = listOf(
        "won't" to "will not", "can't" to "cannot", "shan't" to "shall not",
        "n't" to " not", "i'm" to "i am", "'re" to " are", "'ve" to " have",
        "'ll" to " will", "'d" to " would", "it's" to "it is", "he's" to "he is",
        "she's" to "she is", "that's" to "that is", "what's" to "what is",
        "there's" to "there is", "let's" to "let us", "where's" to "where is",
        "who's" to "who is", "how's" to "how is",
    )

    fun normalize(input: String): String {
        var s = Normalizer.normalize(input, Normalizer.Form.NFC)
            .lowercase()
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('`', '\'')
        for ((short, long) in contractions) s = s.replace(short, long)
        s = s.replace("can not", "cannot")
        s = s.replace(Regex("[^\\p{L}\\p{N}' ]"), " ")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    fun check(input: String, accepted: List<String>): Verdict {
        val given = normalize(input)
        if (given.isEmpty()) return Verdict.WRONG
        val targets = accepted.map(::normalize).filter { it.isNotEmpty() }
        if (targets.any { it == given }) return Verdict.CORRECT
        val best = targets.minOfOrNull { levenshtein(it, given) } ?: return Verdict.WRONG
        val len = targets.minOf { it.length }
        val tolerance = when {
            len <= 4 -> 0
            len <= 12 -> 1
            else -> 2
        }
        return if (best <= tolerance) Verdict.TYPO else Verdict.WRONG
    }

    /** Anteil der Zielwoerter (0..1), die in der erkannten Sprache vorkommen – fuer Ausspracheuebungen. */
    fun speechSimilarity(recognized: String, target: String): Double {
        val t = normalize(target).split(' ').filter { it.isNotEmpty() }
        if (t.isEmpty()) return 0.0
        val r = normalize(recognized).split(' ').filter { it.isNotEmpty() }.toMutableList()
        var hits = 0
        for (w in t) {
            val idx = r.indexOfFirst { it == w || (w.length > 4 && levenshtein(it, w) <= 1) }
            if (idx >= 0) {
                hits++
                r.removeAt(idx)
            }
        }
        val extraPenalty = (r.size.toDouble() / t.size).coerceAtMost(0.3)
        return (hits.toDouble() / t.size - extraPenalty * 0.5).coerceIn(0.0, 1.0)
    }

    /**
     * Markiert jedes Wort des Zielsatzes: true = in der erkannten Sprache gefunden.
     * Die Woerter behalten ihre Originalschreibweise (fuer die Anzeige).
     */
    fun wordMarks(recognized: String, target: String): List<Pair<String, Boolean>> {
        val remaining = normalize(recognized).split(' ').filter { it.isNotEmpty() }.toMutableList()
        return tokens(target).map { word ->
            val norm = normalize(word)
            // Kurzformen wie "I'm" werden zu mehreren Woertern normalisiert – alle muessen vorkommen.
            val parts = norm.split(' ').filter { it.isNotEmpty() }
            val found = parts.isNotEmpty() && parts.all { p ->
                val idx = remaining.indexOfFirst { it == p || (p.length > 4 && levenshtein(it, p) <= 1) }
                if (idx >= 0) { remaining.removeAt(idx); true } else false
            }
            word to found
        }
    }

    /**
     * @param spoken die tatsaechlich gesprochenen Woerter; true = passt zur Loesung, false = falsches/ueberzaehliges Wort
     * @param missing Woerter der Loesung, die nicht gesagt wurden
     */
    data class SpokenResult(
        val correct: Boolean,
        val recognized: String,
        val target: String,
        val spoken: List<Pair<String, Boolean>>,
        val missing: List<String>,
    )

    /** Die gesprochenen Woerter markieren: passt das Wort zur Loesung (in beliebiger Position)? */
    fun spokenWordMarks(recognized: String, target: String): List<Pair<String, Boolean>> {
        val pool = normalize(target).split(' ').filter { it.isNotEmpty() }.toMutableList()
        return tokens(recognized).map { word ->
            val parts = normalize(word).split(' ').filter { it.isNotEmpty() }
            val ok = parts.isNotEmpty() && parts.all { p ->
                val idx = pool.indexOfFirst { it == p || (p.length > 4 && levenshtein(it, p) <= 1) }
                if (idx >= 0) { pool.removeAt(idx); true } else false
            }
            word to ok
        }
    }

    /** Woerter der Loesung, die in der gesprochenen Antwort fehlen (ohne Satzzeichen). */
    fun missingWords(recognized: String, target: String): List<String> =
        wordMarks(recognized, target).filter { !it.second }.map { it.first.trim { c -> !c.isLetterOrDigit() && c != '\'' } }.filter { it.isNotEmpty() }

    private fun result(correct: Boolean, text: String, target: String) =
        SpokenResult(correct, text, target, spokenWordMarks(text, target), missingWords(text, target))

    /**
     * Bewertet eine gesprochene Antwort: beste Erkennungs-Alternative gegen alle erlaubten Loesungen.
     * [gapSentence] (Lueckentext mit ___): dann zaehlt das fehlende Wort allein oder der ganze Satz.
     */
    fun spokenAnswer(alternatives: List<String>, accepted: List<String>, gapSentence: String? = null, threshold: Double = 0.8): SpokenResult? {
        if (alternatives.isEmpty() || accepted.isEmpty()) return null
        val targets = accepted + (gapSentence?.let { s -> accepted.map { s.replace("___", it) } } ?: emptyList())
        var bestText = alternatives.first(); var bestTarget = targets.first(); var bestScore = -1.0
        for (a in alternatives) for (t in targets) {
            val sc = speechSimilarity(a, t)
            if (sc > bestScore) { bestScore = sc; bestText = a; bestTarget = t }
        }
        val exact = alternatives.firstOrNull { check(it, targets) != Verdict.WRONG }
        if (exact != null) {
            val t = targets.minBy { levenshtein(normalize(it), normalize(exact)) }
            return result(true, exact, t)
        }
        return result(bestScore >= threshold, bestText, bestTarget)
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[b.length]
    }

    /** Zerlegt einen Satz in Bausteine fuer die Satzbau-Uebung. */
    fun tokens(sentence: String): List<String> =
        sentence.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
}
