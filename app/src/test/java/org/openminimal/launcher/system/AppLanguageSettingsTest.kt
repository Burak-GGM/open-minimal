package org.openminimal.launcher.system

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageSettingsTest {
    @Test fun perAppLanguageScreenExistsFromAndroid13() {
        assertFalse(AppLanguageSettings.isSupported(32))
        assertTrue(AppLanguageSettings.isSupported(33))
        assertTrue(AppLanguageSettings.isSupported(36))
    }
}
