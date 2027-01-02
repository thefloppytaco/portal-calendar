package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test fun `versions compare by number, not by letter`() {
        assertTrue(AppVersion.compare("3.9", "3.10") < 0)
        assertTrue(AppVersion.compare("3.6", "3.5.1") > 0)
        assertTrue(AppVersion.compare("3.5", "3.5.1") < 0)
    }

    @Test fun `a v, a trailing zero or a note makes no difference`() {
        assertEquals(0, AppVersion.compare("v3.6", "3.6.0"))
        assertEquals(0, AppVersion.compare("3.6 + my changes", "v3.6"))
    }
}
