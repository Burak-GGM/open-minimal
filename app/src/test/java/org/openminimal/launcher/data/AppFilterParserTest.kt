package org.openminimal.launcher.data

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFilterParserTest {

    private val sampleAppFilterXml = """
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <iconback img1="icon_back_1" img2="icon_back_2" img3="icon_back_3" />
            <iconmask img1="icon_mask_main" />
            <iconupon img1="icon_upon_gloss" />
            <scale factor="0.78" />

            <item component="ComponentInfo{com.example.camera/com.example.camera.CameraActivity}" drawable="ic_camera" />
            <item component="ComponentInfo{com.example.mail/.InboxActivity}" drawable="ic_mail" />
            <item component="ComponentInfo{com.example.mail/com.example.mail.ComposeActivity}" drawable="ic_mail_compose" />
            <item component="ComponentInfo{invalid}" drawable="ignored_bad_component" />
            <item component="ComponentInfo{com.example.empty/com.example.empty.Main}" drawable="" />
        </resources>
    """.trimIndent()

    @Test
    fun parsesComponentMappingsMaskingAndScaleFromXmlFixture() {
        val filter = AppFilterParser.parseXml(sampleAppFilterXml)

        assertTrue(filter.hasMasking)
        assertEquals(listOf("icon_back_1", "icon_back_2", "icon_back_3"), filter.iconBacks)
        assertEquals("icon_mask_main", filter.iconMask)
        assertEquals("icon_upon_gloss", filter.iconUpon)
        assertEquals(0.78f, filter.scale, 0.0001f)

        // Exact full component match works with both full and short ComponentName keys.
        assertEquals("ic_camera", filter.findDrawable("com.example.camera/com.example.camera.CameraActivity"))
        assertEquals("ic_camera", filter.findDrawable("com.example.camera/.CameraActivity"))

        // Short class name in appfilter expands cleanly and matches full or short lookup keys.
        assertEquals("ic_mail", filter.findDrawable("com.example.mail/.InboxActivity"))
        assertEquals("ic_mail", filter.findDrawable("com.example.mail/com.example.mail.InboxActivity"))
        assertEquals("ic_mail_compose", filter.findDrawable("com.example.mail/.ComposeActivity"))

        // Unmatched activity in a mapped package falls back to the package's first mapped drawable.
        assertEquals("ic_mail", filter.findDrawable("com.example.mail/.OtherLauncherAlias"))

        // Completely unknown package returns null.
        assertNull(filter.findDrawable("com.unknown.app/.Main"))

        // Blank drawable items are skipped while valid drawables are collected in order.
        assertEquals(
            listOf("ic_camera", "ic_mail", "ic_mail_compose", "ignored_bad_component"),
            filter.allDrawables,
        )
    }

    @Test
    fun normalizesComponentKeysAcrossFormats() {
        assertEquals(
            "org.pkg" to "org.pkg.Main",
            AppFilterParser.normalizeComponentKey("ComponentInfo{org.pkg/.Main}"),
        )
        assertEquals(
            "org.pkg" to "org.pkg.sub.Main",
            AppFilterParser.normalizeComponentKey("ComponentInfo{org.pkg/org.pkg.sub.Main}"),
        )
        assertEquals(
            "org.pkg" to "com.other.Entry",
            AppFilterParser.normalizeComponentKey("org.pkg/com.other.Entry"),
        )
        assertNull(AppFilterParser.normalizeComponentKey(""))
        assertNull(AppFilterParser.normalizeComponentKey("ComponentInfo{no_slash}"))
        assertNull(AppFilterParser.normalizeComponentKey("/.MissingPkg"))
        assertNull(AppFilterParser.normalizeComponentKey("missing.cls/"))
    }

    @Test
    fun clampsExtremeScaleAndHandlesMissingMaskingGracefully() {
        val xml = """
            <resources>
                <scale factor="5.0" />
                <item component="ComponentInfo{a.b/a.b.C}" drawable="ic_c" />
            </resources>
        """.trimIndent()
        val filter = AppFilterParser.parseXml(xml)
        assertFalse(filter.hasMasking)
        assertEquals(AppFilterParser.MAX_SCALE, filter.scale, 0f)
        assertEquals("ic_c", filter.findDrawable("a.b/.C"))

        val lowScale = AppFilterParser.parseXml("""<resources><scale factor="0.05" /></resources>""")
        assertEquals(AppFilterParser.MIN_SCALE, lowScale.scale, 0f)

        val invalidScale = AppFilterParser.parseXml("""<resources><scale factor="abc" /></resources>""")
        assertEquals(1f, invalidScale.scale, 0f)
    }

    @Test
    fun malformedXmlDoesNotThrowAndReturnsEmptyOrPartialFilter() {
        val broken = AppFilterParser.parseXml("<resources><item component=")
        assertTrue(broken.componentDrawables.isEmpty())
        assertFalse(broken.hasMasking)
    }

    @Test
    fun parsesDrawableCatalogXmlAndDeduplicates() {
        val xml = """
            <resources>
                <category title="System" />
                <item drawable="ic_phone" />
                <item drawable="ic_camera" />
                <item drawable="ic_phone" />
                <item drawable="  " />
            </resources>
        """.trimIndent()
        val drawables = AppFilterParser.parseDrawableCatalogStream(
            ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)),
        )
        assertEquals(listOf("ic_phone", "ic_camera"), drawables)
    }

    @Test
    fun parsesCalendarPrefixTagsAndResolvesDateDrawables() {
        val xml = """
            <resources>
                <item component="ComponentInfo{com.google.android.calendar/com.android.calendar.AllInOneActivity}" drawable="calendar_static" />
                <calendar component="ComponentInfo{com.google.android.calendar/com.android.calendar.AllInOneActivity}" prefix="google_calendar_" />
                <calendar component="ComponentInfo{org.fossify.calendar/.activities.MainActivity}" prefix="foss_cal_" />
                <calendar component="ComponentInfo{com.broken.app/.Main}" prefix="   " />
                <calendar component="ComponentInfo{bad}" prefix="ignored_" />
            </resources>
        """.trimIndent()
        val filter = AppFilterParser.parseXml(xml)

        assertEquals(
            "google_calendar_",
            filter.findCalendarPrefix("com.google.android.calendar/com.android.calendar.AllInOneActivity"),
        )
        assertEquals(
            "foss_cal_",
            filter.findCalendarPrefix("org.fossify.calendar/org.fossify.calendar.activities.MainActivity"),
        )
        // Package-level fallback works for alternate launcher aliases of the same calendar package.
        assertEquals(
            "foss_cal_",
            filter.findCalendarPrefix("org.fossify.calendar/.OtherAlias"),
        )
        assertNull(filter.findCalendarPrefix("com.broken.app/.Main"))

        // When dayOfMonth is provided, <calendar> prefix takes precedence over static <item>.
        assertEquals(
            "google_calendar_7",
            filter.findDrawable("com.google.android.calendar/com.android.calendar.AllInOneActivity", dayOfMonth = 7),
        )
        assertEquals(
            "google_calendar_31",
            filter.findDrawable("com.google.android.calendar/com.android.calendar.AllInOneActivity", dayOfMonth = 31),
        )
        // Without a valid dayOfMonth, static <item> remains the fallback.
        assertEquals(
            "calendar_static",
            filter.findDrawable("com.google.android.calendar/com.android.calendar.AllInOneActivity"),
        )
    }
}
