package org.openminimal.launcher.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalHeaderPaneTest {
    @Test fun emptyWhenClockHiddenAndWidgetsOff() {
        assertFalse(verticalHeaderPaneHasContent(clockVisible = false, showWidgets = false, widgetCount = 3))
    }

    @Test fun emptyWhenClockHiddenAndNoWidgets() {
        assertFalse(verticalHeaderPaneHasContent(clockVisible = false, showWidgets = true, widgetCount = 0))
    }

    @Test fun clockAloneIsContent() {
        assertTrue(verticalHeaderPaneHasContent(clockVisible = true, showWidgets = false, widgetCount = 0))
    }

    @Test fun widgetsAloneAreContent() {
        assertTrue(verticalHeaderPaneHasContent(clockVisible = false, showWidgets = true, widgetCount = 1))
    }
}
