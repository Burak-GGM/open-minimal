package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Widget provider keys reuse the app profile key format: `component` or `component#userSerial`. */
class WorkProviderKeyTest {
    @Test
    fun personalProviderKeyIsTheBareComponent() {
        assertEquals("com.clock/.Widget", AppProfileKey.encode("com.clock/.Widget"))
        assertEquals(AppProfileKey.Decoded("com.clock/.Widget", null), AppProfileKey.decode("com.clock/.Widget"))
    }

    @Test
    fun workProviderKeyCarriesTheUserSerial() {
        val key = AppProfileKey.encode("com.mail/.W", 10)
        assertEquals("com.mail/.W#10", key)
        assertEquals(AppProfileKey.Decoded("com.mail/.W", 10), AppProfileKey.decode(key))
    }

    @Test
    fun internalProvidersAreNotComponentKeys() {
        assertNull(AppProfileKey.decode(org.openminimal.launcher.widget.InternalWidget.AT_A_GLANCE.provider))
    }
}
