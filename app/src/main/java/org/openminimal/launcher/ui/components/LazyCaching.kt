package org.openminimal.launcher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow

/**
 * For long app lists and grids that are flung (the drawer, the vertical home's A-Z list, the widget picker):
 * rows stay composed and measured a whole screen ahead of the scroll and half a screen behind it, the Compose
 * counterpart of RecyclerView's extra layout space plus its view cache. The default window is a tenth of a
 * screen, so a fast fling composed each new row, laid out its labels and loaded its views inside the frame that
 * revealed it; with this window those rows were prepared in earlier frames' idle time, and reversing a fling
 * reuses the rows just passed. Idle (non-scroll) caching also fills the window while a list waits, such as the
 * warm drawer before it first opens.
 */
@OptIn(ExperimentalFoundationApi::class)
val AppListCacheWindow: LazyLayoutCacheWindow = LazyLayoutCacheWindow(aheadFraction = 1f, behindFraction = 0.5f)
