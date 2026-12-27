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
}
