package nl.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class LiveGroupsTest {
    private fun cats(vararg names: String) = names.mapIndexed { i, n -> Category("$i", n) }

    @Test
    fun recognisesCommonPrefixes() {
        assertEquals("NL" to "Sport", LiveGroups.countryOf("NL | Sport"))
        assertEquals("NL" to "Sport", LiveGroups.countryOf("|NL| Sport"))
        assertEquals("NL" to "Sport", LiveGroups.countryOf("┃NL┃ Sport"))
        assertEquals("BE" to "Algemeen", LiveGroups.countryOf("[BE] Algemeen"))
        assertEquals("GB" to "News", LiveGroups.countryOf("UK: News"))
        assertEquals("DE" to "Kinder", LiveGroups.countryOf("DE - Kinder"))
    }

    @Test
    fun leavesOtherNamesAlone() {
        assertNull(LiveGroups.countryOf("Sport"))
        assertNull(LiveGroups.countryOf("TV: Movies"))
        assertNull(LiveGroups.countryOf("HD | Sport"))
        assertNull(LiveGroups.countryOf("Nederland"))
        assertNull(LiveGroups.countryOf("ZZ | Something"))
    }

    @Test
    fun groupsPerCountryInProviderOrder() {
        val groups = LiveGroups.group(cats("NL | Algemeen", "Sport", "NL | Sport", "UK | News", "NL | Kids", "Muziek"))
        assertEquals(listOf("country:NL", "1", "3", "5"), groups.map { it.key })
        assertEquals(listOf("Algemeen", "Sport", "Kids"), groups[0].categories.map { it.label })
        // A country with one category stays a single entry with its full provider name.
        assertEquals("UK | News", groups[2].name)
        assertEquals(false, groups[2].isGroup)
    }

    @Test
    fun countryNamesFollowTheAppLanguage() {
        assertEquals("Nederland", LiveGroups.countryName("NL", Locale("nl")))
        assertEquals("Netherlands", LiveGroups.countryName("NL", Locale.ENGLISH))
    }
}
