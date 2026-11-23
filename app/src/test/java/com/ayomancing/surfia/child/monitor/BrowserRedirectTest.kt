package com.ayomancing.surfia.child.monitor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserRedirectTest {

    private val redirect = BrowserRedirect()

    @Test
    fun `a web page in a browser is moved once per burst of events`() {
        assertTrue(redirect.shouldRedirect("https://kompas.com/bola", "org.chromium.chrome.browser.ChromeTabbedActivity", 0))
        assertFalse(redirect.shouldRedirect("https://kompas.com/bola", null, 1_000))
        assertFalse("the #fragment doesn't make it a new page", redirect.shouldRedirect("https://kompas.com/bola#top", null, 2_000))
        assertTrue("back in the browser later", redirect.shouldRedirect("https://kompas.com/bola", null, 6_000))
        assertTrue("another page at once", redirect.shouldRedirect("https://kompas.com/lain", null, 6_100))
    }

    @Test
    fun `custom tabs and non-web addresses stay where they are`() {
        assertFalse(redirect.shouldRedirect("https://accounts.google.com/signin", "org.chromium.chrome.browser.customtabs.CustomTabActivity", 0))
        assertFalse(redirect.shouldRedirect("https://login.test/", "com.sec.android.app.sbrowser.customtab.CustomTabActivity", 0))
        assertFalse(redirect.shouldRedirect("chrome://newtab", null, 0))
        assertFalse(redirect.shouldRedirect("file:///sdcard/a.html", null, 0))
    }
}
