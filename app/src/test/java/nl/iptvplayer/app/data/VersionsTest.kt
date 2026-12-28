package nl.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VersionsTest {
    private fun movie(id: Int, name: String, cat: String? = null, year: Int? = 1998) =
        MediaItem(kind = Kind.MOVIE, id = id, name = name, image = null, categoryId = cat, added = 0, rating = 8.1, ext = "mkv", year = year)

    private val library = Library(
        liveCategories = emptyList(),
        movieCategories = listOf(Category("1", "NL | Films"), Category("2", "FR - Films"), Category("3", "Films")),
        seriesCategories = emptyList(),
        live = emptyList(),
        movies = listOf(
            movie(1, "┃NL┃ The Truman Show", "1"),
            movie(2, "The Truman Show", "2"),
            movie(3, "DE - The Truman Show", "3"),
            movie(4, "[EN] The Truman Show (1998)", "3"),
            movie(5, "The Truman Show", "3", year = 2030),
            movie(6, "It: Chapter Two", "3", year = 2019),
            movie(7, "Capote", "3", year = 2005),
            movie(8, "NL - The Truman Show", "1"),
            movie(8, "NL - The Truman Show", "3"),
        ),
        series = emptyList(),
        updatedAt = 0,
    )

    @Test
    fun labelComesFromTheNameOrElseTheCategory() {
        assertEquals("NL", Versions.label("┃NL┃ The Truman Show", null))
        assertEquals("DE", Versions.label("DE - The Truman Show", "Films"))
        assertEquals("EN", Versions.label("[EN] The Truman Show", null))
        assertEquals("FR", Versions.label("The Truman Show", "FR - Films"))
        assertEquals("NL", Versions.label("NL 4K | Title", null))
        assertNull(Versions.label("It: Chapter Two", "Films"))
        assertNull(Versions.label("HD | Title", null))
    }

    @Test
    fun sameTitleAndYearAreVersionsOfEachOther() {
        val truman = library.movies.first()
        assertEquals(listOf(1, 2, 3, 4, 8), library.versionsOf(truman).map { it.id })
        assertEquals(1, library.versionsOf(library.movies.first { it.id == 7 }).size)
    }

    @Test
    fun searchShowsOneCardInTheAppLanguage() {
        val collapsed = Versions.collapse(library.movies, library, Versions.labelsFor("de"))
        assertEquals(listOf(3, 5, 6, 7), collapsed.map { it.id })
    }

    @Test
    fun oneChoicePerLanguage() {
        val nl = library.movies.first { it.id == 8 }
        val choices = Versions.choices(library, nl, Versions.labelsFor("nl"))
        assertEquals(listOf("NL", "FR", "DE", "EN"), choices.map { it.second })
        assertEquals(8, choices.first().first.id) // the version on screen stands for its language
    }

    @Test
    fun languageFilterRecognisesCommonCategoryStyles() {
        val cats = listOf(
            Category("1", "NL | Sport"), Category("2", "|NL| Films"), Category("3", "[BE] Algemeen"),
            Category("4", "UK: News"), Category("5", "FR - Cinéma"), Category("6", "HD Kanalen"), Category("7", "Kids"),
        )
        val live = (1..7).map { MediaItem(kind = Kind.LIVE, id = it, name = "Channel $it", image = null, categoryId = "$it", added = 0, rating = 0.0, ext = null, year = null) }
        val lib = Library(cats, emptyList(), emptyList(), live, emptyList(), emptyList(), 0)
        assertEquals(mapOf("NL" to 2, "BE" to 1, "UK" to 1, "FR" to 1), lib.languageCounts.toMap())
        // Only NL chosen: the NL categories and the ones without a language stay.
        assertEquals(setOf("1", "2", "6", "7"), lib.filtered(setOf("NL")).liveCategories.map { it.id }.toSet())
    }

    @Test
    fun languageFilterRecognisesLanguageNamesAndInBetweenCategories() {
        val cats = listOf(
            Category("1", "NL | Sport"), Category("2", "KURDISH DVB-T"), Category("3", "HINDI | INDIA"),
            Category("4", "PUNJABI PREMIUM"), Category("5", "POLSKA VOD"), Category("6", "EX-YU | Filmovi"),
            Category("7", "DJECA"), Category("8", "MUZIKA"), Category("9", "EXYU | Sport"), Category("10", "Kids"),
            Category("11", "NL | Films"),
        )
        val live = cats.map { MediaItem(kind = Kind.LIVE, id = it.id.toInt(), name = "Channel", image = null, categoryId = it.id, added = 0, rating = 0.0, ext = null, year = null) }
        val lib = Library(cats, emptyList(), emptyList(), live, emptyList(), emptyList(), 0)
        assertEquals(mapOf("NL" to 2, "KU" to 1, "IN" to 2, "PL" to 1, "EXYU" to 4), lib.languageCounts.toMap())
        // "Kids" sits between EXYU and NL, so its language stays unknown and it stays visible.
        assertEquals(setOf("1", "10", "11"), lib.filtered(setOf("NL", "EN")).liveCategories.map { it.id }.toSet())
        // A film whose title starts with a country name keeps no label.
        assertEquals(null, Versions.code("India Sweets and Spices"))
    }
}
