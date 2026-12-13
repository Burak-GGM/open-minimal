package org.openminimal.launcher.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomizedAppsTest {
    private fun app(pkg: String, label: String, original: String = label) =
        AppEntry(key = "$pkg/.Main", packageName = pkg, label = label, originalLabel = original)

    private val mail = app("mail", "Post", original = "Mail")
    private val maps = app("maps", "Maps")
    private val settings = LauncherSettings(
        appOverrides = mapOf(
            mail.key to AppOverride(label = "Post"),
            maps.key to AppOverride(icon = CustomIconRef.Pack("pack", "maps_icon")),
            "gone/.Main" to AppOverride(label = "Zebra"),
        ),
    )

    @Test fun listsEveryOverrideSortedByLabelIncludingAppsThatAreGone() {
        val rows = CustomizedApps.rows(settings, listOf(maps, mail), Locale.ROOT)
        assertEquals(listOf("Maps", "Post", "Zebra"), rows.map { it.displayLabel })
        assertEquals(mail, rows.first { it.key == mail.key }.app)
        assertNull(rows.first { it.key == "gone/.Main" }.app)
    }

    @Test fun iconOnlyOverridesShowTheInstalledAppsOwnName() {
        val row = CustomizedApps.rows(settings, listOf(maps), Locale.ROOT).first { it.key == maps.key }
        assertEquals("Maps", row.displayLabel)
        assertNull(row.override.label)
    }

    @Test fun noOverridesMeansNoRows() {
        assertEquals(emptyList<CustomizedAppRow>(), CustomizedApps.rows(LauncherSettings(), listOf(maps)))
    }

    @Test fun resetOneKeepsTheOthers() {
        val after = CustomizedApps.reset(settings, mail.key)
        assertEquals(setOf(maps.key, "gone/.Main"), after.appOverrides.keys)
        assertEquals(settings, CustomizedApps.reset(settings, "unknown/.Main"))
    }

    @Test fun resetAllClearsEveryOverrideAndNothingElse() {
        val withOther = settings.copy(hiddenApps = listOf("x/.Main"))
        val after = CustomizedApps.resetAll(withOther)
        assertEquals(emptyMap<String, AppOverride>(), after.appOverrides)
        assertEquals(listOf("x/.Main"), after.hiddenApps)
    }

    @Test fun countMatchesVisibleRowsAndIgnoresEmptyOverrides() {
        val current = settings.copy(
            hiddenApps = listOf(mail.key),
            appOverrides = settings.appOverrides + ("empty" to AppOverride()),
        )
        assertEquals(2, CustomizedApps.visibleCount(current))
        assertEquals(CustomizedApps.rows(current, listOf(mail, maps)).size, CustomizedApps.visibleCount(current))
    }

    @Test fun hiddenNamesDoNotLeakAndBulkResetLeavesThemUntouched() {
        val current = settings.copy(hiddenApps = listOf(mail.key))
        assertEquals(listOf("Maps", "Zebra"), CustomizedApps.rows(current, listOf(mail, maps)).map { it.displayLabel })
        assertEquals(setOf(mail.key), CustomizedApps.resetAll(current).appOverrides.keys)
    }
}
