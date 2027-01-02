package nl.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryDedupTest {
    @Test
    fun theSameTitleInTwoCategoriesIsKeptOnce() {
        val demo = DemoData.library()
        val friends = demo.series.first()
        val lib = Library(
            demo.liveCategories, demo.movieCategories, demo.seriesCategories,
            demo.live + demo.live.first(), demo.movies, demo.series + friends,
            demo.updatedAt,
        )
        assertEquals(demo.series.size, lib.series.size)
        assertEquals(demo.live.size, lib.live.size)
        assertEquals(lib.series.map { it.key }.distinct(), lib.series.map { it.key })
    }

    @Test
    fun aCategoryListedTwiceIsKeptOnce() {
        val demo = DemoData.library()
        val lib = Library(
            demo.liveCategories + demo.liveCategories.first(), demo.movieCategories + demo.movieCategories.first(),
            demo.seriesCategories + demo.seriesCategories.first(), demo.live, demo.movies, demo.series, demo.updatedAt,
        )
        assertEquals(demo.liveCategories.size, lib.liveCategories.size)
        assertEquals(demo.movieCategories.size, lib.movieCategories.size)
        assertEquals(demo.seriesCategories.size, lib.seriesCategories.size)
    }
}
