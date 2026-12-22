package com.mateof.kanal.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TitleCleanerTest {

    @Test
    fun stripsProviderPrefixAndTags() {
        assertEquals(CleanTitle("Dune: Parte dos", 2024), TitleCleaner.clean("ES| Dune: Parte dos (2024) [MULTI-SUB]"))
        assertEquals(CleanTitle("Oppenheimer", 2023), TitleCleaner.clean("|ES| Oppenheimer - 2023"))
        assertEquals(CleanTitle("The Bear", null), TitleCleaner.clean("[EN] The Bear 4K"))
        assertEquals(CleanTitle("La casa de papel", null), TitleCleaner.clean("ES - La casa de papel FHD"))
    }

    @Test
    fun keepsTitlesThatAreOnlyAYear() {
        assertEquals("1917", TitleCleaner.clean("1917").title)
        assertEquals(CleanTitle("Blade Runner", 2049), TitleCleaner.clean("Blade Runner 2049"))
        assertEquals("2012", TitleCleaner.clean("2012 (2009)").title)
    }

    @Test
    fun leavesPlainTitlesAlone() {
        val clean = TitleCleaner.clean("Amélie")
        assertEquals("Amélie", clean.title)
        assertNull(clean.year)
    }

    @Test
    fun comparableIgnoresAccentsCaseAndPunctuation() {
        assertEquals(TitleCleaner.comparable("Amélie"), TitleCleaner.comparable("ES| AMELIE"))
        assertEquals(TitleCleaner.comparable("Spider-Man: No Way Home"), TitleCleaner.comparable("Spider Man No Way Home (2021)"))
    }
}
