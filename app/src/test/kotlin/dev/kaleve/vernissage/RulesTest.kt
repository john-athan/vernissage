package dev.kaleve.vernissage

import dev.kaleve.vernissage.core.*
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    @Test fun look() {
        val l = parseLook("SIEHT: Eine Katze mit Sonnenbrille.\n**RATE:** Katze im Urlaub\nSCHRIFT: nein")
        assertEquals("Eine Katze mit Sonnenbrille.", l.sees)
        assertEquals("Katze im Urlaub", l.guess)
        assertFalse(l.lettering)
        assertTrue(parseLook("SIEHT: x\nRATE: y\nSCHRIFT: Ja, MEISTERWERK").lettering)
    }

    @Test fun lookWithoutGuessFallsBackToWhatItSees() = assertEquals("ein Haus", parseLook("SIEHT: ein Haus").guess)

    @Test fun ballotPutsTheTaskWhereAsked() {
        val d = listOf("x", "y", "z", "w")
        assertEquals(listOf("T", "x", "y", "z"), ballot("T", d, 0))
        assertEquals(listOf("x", "y", "z", "T"), ballot("T", d, 3))
        assertEquals(listOf("x", "y", "z", "T"), ballot("T", d, 9))
    }

    @Test fun choiceReadsTheNumber() {
        assertEquals(1, parseChoice("2", 4)); assertEquals(0, parseChoice("**1.**", 4))
        assertEquals(4, parseChoice("5. Keine davon", 4)); assertNull(parseChoice("6", 4)); assertNull(parseChoice("weiß nicht", 4))
    }

    @Test fun recognitionFromTwoVotes() {
        assertEquals(3, recognition(2)); assertEquals(1, recognition(1)); assertEquals(0, recognition(0))
    }

    @Test fun verdictDropsTheGrade() {
        val v = parseVerdict("A ZEIGT: Katze\nB ZEIGT: Strich\nA: 8/10. Charmant und frech.\nB: 3/10. Ein Strich ist kein Urlaub.\nSIEGER: A")
        assertEquals('A', v.winner)
        assertEquals("Charmant und frech.", v.a)
        assertEquals("Ein Strich ist kein Urlaub.", v.b)
    }

    @Test fun verdictLastWinnerCounts() = assertEquals('B', parseVerdict("SIEGER: A oder B\nA: 1\nB: 2\nSIEGER: **B**").winner)

    @Test fun verdictReadsGrades() {
        val v = parseVerdict("A: 7/10. Gut.\nB: 3 / 10. Schlecht.\nSIEGER: A")
        assertEquals(7, v.gradeA); assertEquals(3, v.gradeB)
        assertNull(parseVerdict("A: <Note>/10. x\nB: gut").gradeA)
    }

    @Test fun gradesCancelTheLeanToTheRight() {
        // Both orders name B, but player 0 is graded higher on both sides.
        assertEquals(0, prizeWinner(Verdict('B', "", "", 6, 8), Verdict('B', "", "", 4, 9)))
        // Same picture, right side always 2 better: no real preference.
        assertNull(prizeWinner(Verdict('B', "", "", 5, 7), Verdict('B', "", "", 5, 7)))
        assertEquals(1, prizeWinner(Verdict('A', "", "", 4, 8), Verdict('B', "", "", 7, 5)))
    }

    @Test fun prizeNeedsBothOrders() {
        fun v(w: Char?) = Verdict(w, "", "")
        assertEquals(0, prizeWinner(v('A'), v('B')))
        assertEquals(1, prizeWinner(v('B'), v('A')))
        assertNull(prizeWinner(v('B'), v('B')))
        assertNull(prizeWinner(v(null), v('B')))
    }

    @Test fun points() {
        assertEquals(5, points(3, false, true))
        assertEquals(0, points(3, true, true))
        assertEquals(1, points(1, false, false))
    }

    @Test fun cleansTasks() {
        assertEquals("Eine Schnecke, die einen Zug überholt", cleanTask("AUFGABE: Eine Schnecke, die einen Zug überholt."))
        assertEquals("Ein Frosch mit Krone", cleanTask("**Ein Frosch mit Krone**\nnoch mehr"))
        assertNull(cleanTask("AUFGABE: keine"))
        assertEquals("Ein CDU-Fahrrad in der Krise", cleanTask("Ein CDU-Fahrrad in der Krise"))
        assertNull(cleanTask("Igel"))
    }

    @Test fun tasksAreDistinct() {
        for (l in listOf(DE, EN)) {
            assertEquals(78, l.archive.size)
            assertEquals(l.archive.size, l.archive.toSet().size)
            assertEquals(pickTasks(l, 5, 7), pickTasks(l, 5, 7))
        }
    }

    @Test fun englishAnswersParse() {
        val l = parseLook("**SEES:** A cat in sunglasses.\nGUESS: cat on vacation\nLETTERING: no")
        assertEquals("A cat in sunglasses.", l.sees); assertEquals("cat on vacation", l.guess); assertFalse(l.lettering)
        assertTrue(parseLook("SEES: x\nGUESS: y\nLETTERING: Yes, MASTERPIECE").lettering)
        val v = parseVerdict("A SHOWS: cat\nB SHOWS: line\nA: 8/10. Charming and cheeky.\nB: 3/10. A line is not a holiday.\nWINNER: **A**")
        assertEquals('A', v.winner); assertEquals(8, v.gradeA); assertEquals("A line is not a holiday.", v.b)
        assertEquals("A snail overtaking a train", cleanTask("TASK: A snail overtaking a train."))
        assertNull(cleanTask("TASK: none"))
        assertEquals(4, parseChoice("5. None of these", 4))
    }

    @Test fun peerLinesAreBounded() {
        assertEquals(listOf("ab", "", "cde"), "ab\n\ncde\nxy".reader().boundedLines(3).toList())
        assertThrows(java.io.IOException::class.java) { "abcd\n".reader().boundedLines(3).toList() }
    }

    @Test fun headlineFilters() {
        assertTrue(EN.usable("Second US judge blocks Trump's plan to build giant arch"))
        assertFalse(EN.usable("Three foreigners among eight killed in militant attack on Pakistan mine"))
        assertFalse(EN.usable("Fort Hood attacker's execution set to go ahead after Supreme Court refused delay"))
        assertFalse(EN.usable("Pilot rescued after US fighter jet downed in Strait of Hormuz"))
        assertFalse(EN.usable("Watch: the day in pictures from around the world"))
        assertTrue(DE.usable("Bundesregierung einigt sich nach langer Nacht auf Haushalt"))
        assertFalse(DE.usable("Angriff auf Hochhaus: Mehrere Menschen verletzt in der Stadt"))
    }

    @Test fun promptsCarryTheirLanguage() {
        assertTrue(EN.prompts.compare("A cat").contains("\"A cat\"") && EN.prompts.compare("A cat").contains("WINNER"))
        assertTrue(DE.prompts.choose(listOf("a", "b")).endsWith("Antworte nur mit der Nummer."))
        assertTrue(EN.prompts.choose(listOf("a", "b")).contains("3. None of these"))
        assertTrue(EN.prompts.task("Some headline here").endsWith("Headline: Some headline here\nTASK:"))
    }
}
