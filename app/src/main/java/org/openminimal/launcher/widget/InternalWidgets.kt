package org.openminimal.launcher.widget

/**
 * Widgets drawn by the launcher itself instead of an `AppWidgetProvider`. They live in the same
 * placement model as app widgets, so they are moved, resized, removed and paged exactly like them, but
 * they never allocate a host id: each kind owns one fixed negative id (host ids are always positive).
 */
enum class InternalWidget(
    val provider: String,
    val id: Int,
    /** True for native cards tailored specifically for the Vertical List home. */
    val verticalOnly: Boolean = false,
    /** True for built-in widgets designed specifically for the Classic Grid (Vertical has its own Clock header + Agenda). */
    val classicOnly: Boolean = false,
) {
    /** A large locale-formatted date with a nearby alarm or a charging or low battery. */
    AT_A_GLANCE("openminimal:at_a_glance", -1, verticalOnly = false, classicOnly = true),

    /** Native calendar agenda card showing today's date badge and upcoming local events. */
    AGENDA("openminimal:agenda", -2, verticalOnly = true),

    /** Native music & media player card (Spotify, YouTube Music, etc.) with quick-launch chips when idle. */
    MEDIA_PLAYER("openminimal:media_player", -3, verticalOnly = true),

    /** Native AI hub surfacing installed AI assistants plus voice & quick search offline. */
    AI_HUB("openminimal:ai_hub", -4, verticalOnly = true),

    /** Native digital wellbeing card showing today's screen time, daily goal progress, and 1-tap Focus controls. */
    SCREEN_TIME("openminimal:screen_time", -5, verticalOnly = true);

    fun supportsLayout(vertical: Boolean): Boolean = when {
        verticalOnly -> vertical
        classicOnly -> !vertical
        else -> true
    }

    companion object {
        fun fromProvider(provider: String): InternalWidget? = entries.firstOrNull { it.provider == provider }

        fun fromId(appWidgetId: Int): InternalWidget? = entries.firstOrNull { it.id == appWidgetId }

        fun isInternalId(appWidgetId: Int): Boolean = appWidgetId < 0
    }
}

/** Sizing rules of the internal widgets, in cells. */
object InternalWidgets {
    /** Full width of one row for Classic, or the native card height for the 1-column Vertical area. */
    fun defaultSpan(kind: InternalWidget, grid: WidgetGridSpec): WidgetSpan {
        if (grid.columns == 1 && grid.rows == VerticalWidgets.MAX_STACK_ROWS) {
            return WidgetSpan(1, defaultVerticalSpan(kind))
        }
        return when (kind) {
            InternalWidget.AT_A_GLANCE -> WidgetSpan(grid.columns.coerceAtLeast(1), 1)
            InternalWidget.AGENDA,
            InternalWidget.MEDIA_PLAYER,
            InternalWidget.AI_HUB,
            InternalWidget.SCREEN_TIME,
            -> WidgetSpan(grid.columns.coerceAtLeast(1), 2.coerceAtMost(grid.rows.coerceAtLeast(1)))
        }
    }

    /** Default row count (each row = [VerticalWidgets.UNIT_DP]) when placed in the Vertical List widget area. */
    fun defaultVerticalSpan(kind: InternalWidget): Int = when (kind) {
        InternalWidget.AT_A_GLANCE -> 1
        InternalWidget.AGENDA -> 2
        InternalWidget.MEDIA_PLAYER -> 2
        InternalWidget.AI_HUB -> 2
        InternalWidget.SCREEN_TIME -> 2
    }

    fun bounds(kind: InternalWidget, grid: WidgetGridSpec): SpanBounds = when (kind) {
        InternalWidget.AT_A_GLANCE -> SpanBounds(
            minX = minOf(2, grid.columns.coerceAtLeast(1)),
            minY = 1,
            maxX = grid.columns.coerceAtLeast(1),
            maxY = minOf(2, grid.rows.coerceAtLeast(1)),
        )
        InternalWidget.AGENDA,
        InternalWidget.SCREEN_TIME,
        -> SpanBounds(
            minX = minOf(2, grid.columns.coerceAtLeast(1)),
            minY = 1,
            maxX = grid.columns.coerceAtLeast(1),
            maxY = minOf(4, grid.rows.coerceAtLeast(1)),
        )
        InternalWidget.MEDIA_PLAYER,
        InternalWidget.AI_HUB,
        -> SpanBounds(
            minX = minOf(2, grid.columns.coerceAtLeast(1)),
            minY = 1,
            maxX = grid.columns.coerceAtLeast(1),
            maxY = minOf(3, grid.rows.coerceAtLeast(1)),
        )
    }

    /** Rect the widget takes at the top-start corner of [page] on a grid of [columns]. */
    fun topRect(kind: InternalWidget, columns: Int, page: Int = 0): CellRect = when (kind) {
        InternalWidget.AT_A_GLANCE -> CellRect(0, 0, columns.coerceAtLeast(1), 1, page)
        InternalWidget.AGENDA,
        InternalWidget.MEDIA_PLAYER,
        InternalWidget.AI_HUB,
        InternalWidget.SCREEN_TIME,
        -> CellRect(0, 0, columns.coerceAtLeast(1), 2, page)
    }

    /** Sizing the platform-free layer uses for fit and resize calculations. */
    fun sizing(kind: InternalWidget): ProviderSizing = when (kind) {
        InternalWidget.AT_A_GLANCE -> ProviderSizing(
            minWidthDp = 160f, minHeightDp = 60f, resizeHorizontal = true, resizeVertical = true,
        )
        InternalWidget.AGENDA -> ProviderSizing(
            minWidthDp = 220f, minHeightDp = 120f, resizeHorizontal = false, resizeVertical = true,
        )
        InternalWidget.MEDIA_PLAYER -> ProviderSizing(
            minWidthDp = 220f, minHeightDp = 110f, resizeHorizontal = false, resizeVertical = true,
        )
        InternalWidget.AI_HUB -> ProviderSizing(
            minWidthDp = 220f, minHeightDp = 110f, resizeHorizontal = false, resizeVertical = true,
        )
        InternalWidget.SCREEN_TIME -> ProviderSizing(
            minWidthDp = 220f, minHeightDp = 120f, resizeHorizontal = false, resizeVertical = true,
        )
    }
}
