package org.openminimal.launcher.widget

/**
 * Pure rules for the widget area above the Vertical List favorites.
 *
 * These widgets live in the same [WidgetStore] as Classic grid widgets, so one host, one bind and
 * configure flow and one cleanup path serve both. They are told apart by a reserved page ([PAGE]) that
 * the Classic grid never uses, and they are laid out as a single column: x is always 0, `y` is the row
 * (one row is [UNIT_DP] tall) where the widget starts, and `spanY` is its height in rows. Order on
 * screen is order of `y`, and rows are kept contiguous so nothing overlaps.
 */
object VerticalWidgets {
    /** Last valid page index. Classic placement never reaches it, see [WidgetCoordinator.add]. */
    const val PAGE = WidgetGrid.MAX_PAGES - 1

    /** Height of one row, and the step of the height control. */
    const val UNIT_DP = 72f

    /** Tallest a single widget may be, in rows (storage ceiling). */
    const val MAX_UNITS = 8

    /**
     * Tallest a widget is allowed to render or grow on the Vertical List home (3 × 72dp = 216dp),
     * so favorites stay visible on screen and the home layout is never pushed out of sight.
     */
    const val MAX_HOME_UNITS = 3

    /** Maximum minimum-height a third-party widget may require to be offered in the Vertical List picker. */
    private const val MAX_MIN_USABLE_HEIGHT_DP = MAX_HOME_UNITS * UNIT_DP + 16f

    /** Rows available to the whole stack, so a runaway add can never push the favorites out of reach. */
    const val MAX_STACK_ROWS = 24

    fun isVertical(rect: CellRect): Boolean = rect.page == PAGE
    fun isVertical(placement: WidgetPlacement): Boolean = isVertical(placement.rect)

    fun clampSpan(spanY: Int): Int = spanY.coerceIn(1, MAX_UNITS)

    fun heightDp(spanY: Int): Float = clampSpan(spanY) * UNIT_DP

    /**
     * True when a third-party widget can render cleanly inside the Vertical List widget budget without
     * clipping its content or pushing favorites off the home screen.
     */
    fun fitsVerticalHome(sizing: ProviderSizing): Boolean {
        val minUsableDp = if (sizing.resizeVertical && sizing.minResizeHeightDp > 0f) {
            sizing.minResizeHeightDp
        } else {
            sizing.minHeightDp
        }
        return minUsableDp <= MAX_MIN_USABLE_HEIGHT_DP
    }

    /** Safe min..max height in rows for a widget on the Vertical List home, honoring provider limits. */
    fun homeSpanBounds(sizing: ProviderSizing?, internal: InternalWidget?): IntRange {
        if (internal != null) {
            val maxRows = when (internal) {
                InternalWidget.AT_A_GLANCE -> 2
                else -> MAX_HOME_UNITS
            }
            return 1..maxRows
        }
        if (sizing == null) return 1..MAX_HOME_UNITS
        val minDp = if (sizing.resizeVertical && sizing.minResizeHeightDp > 0f) {
            sizing.minResizeHeightDp
        } else {
            sizing.minHeightDp
        }
        val minRows = WidgetSizing.cellsCovering(minDp, UNIT_DP, 0f).coerceIn(1, MAX_HOME_UNITS)
        if (!sizing.resizeVertical) return minRows..minRows
        val maxFromProvider = if (sizing.maxResizeHeightDp > 0f) {
            (sizing.maxResizeHeightDp / UNIT_DP).toInt().coerceAtLeast(1)
        } else {
            MAX_HOME_UNITS
        }
        return minRows..maxFromProvider.coerceIn(minRows, MAX_HOME_UNITS)
    }

    fun clampHomeSpan(spanY: Int, sizing: ProviderSizing? = null, internal: InternalWidget? = null): Int {
        val bounds = homeSpanBounds(sizing, internal)
        return spanY.coerceIn(bounds.first, bounds.last)
    }

    /** A one-column grid [widthDp] wide, used for default spans and for what the provider is told. */
    fun grid(widthDp: Float): WidgetGridSpec = WidgetGridSpec(
        columns = 1,
        cellWidthDp = widthDp.coerceAtLeast(1f),
        cellHeightDp = UNIT_DP,
        spacingDp = 0f,
        rows = MAX_STACK_ROWS,
    )

    /** The stacked placements from top to bottom. */
    fun ordered(placements: List<WidgetPlacement>): List<WidgetPlacement> =
        placements.filter(::isVertical).sortedBy { it.rect.y }

    /**
     * Packs the vertical placements into a contiguous stack. [order] lists widget ids top to bottom (ids
     * it does not mention keep their current order after the listed ones, unknown ids are ignored) and
     * [spans] overrides heights in rows. Placements outside the area are not part of the result.
     */
    fun restack(
        placements: List<WidgetPlacement>,
        order: List<Int> = emptyList(),
        spans: Map<Int, Int> = emptyMap(),
    ): List<WidgetPlacement> {
        val current = ordered(placements)
        val byId = current.associateBy { it.appWidgetId }
        val sequence = order.filter { it in byId }.distinct() + current.map { it.appWidgetId }.filter { it !in order }
        var y = 0
        return sequence.map { id ->
            val placement = byId.getValue(id)
            val span = clampSpan(spans[id] ?: placement.rect.spanY)
            placement.copy(rect = CellRect(0, y, 1, span, PAGE)).also { y += span }
        }
    }

    /** [order] with [id] moved by [delta] places, clamped to the ends. Unknown ids leave it unchanged. */
    fun move(order: List<Int>, id: Int, delta: Int): List<Int> {
        val from = order.indexOf(id)
        if (from < 0 || delta == 0) return order
        val to = (from + delta).coerceIn(0, order.lastIndex)
        if (to == from) return order
        return order.toMutableList().also { it.add(to, it.removeAt(from)) }
    }

    /** True when adding a widget [spanY] rows tall to [placements] would still fit the stack. */
    fun hasRoomFor(placements: List<WidgetPlacement>, spanY: Int): Boolean =
        ordered(placements).sumOf { it.rect.spanY } + clampSpan(spanY) <= MAX_STACK_ROWS
}
