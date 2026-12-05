package com.example.fbsaver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlParserTest {
    @Test fun plainShareLink() {
        assertEquals(
            "https://www.facebook.com/share/v/1AbCdEfGh/",
            UrlParser.normalize("https://www.facebook.com/share/v/1AbCdEfGh/?mibextid=wwXIfr")
        )
    }
    @Test fun reelShare() {
        assertEquals(
            "https://www.facebook.com/share/r/1XyZ/",
            UrlParser.normalize("https://www.facebook.com/share/r/1XyZ/")
        )
    }
    @Test fun mobileHostBecomesWww() {
        assertEquals(
            "https://www.facebook.com/watch/?v=123456789",
            UrlParser.normalize("https://m.facebook.com/watch/?v=123456789&fbclid=IwAR0abc")
        )
    }
    @Test fun webAndMbasic() {
        assertEquals("https://www.facebook.com/reel/987654321",
            UrlParser.normalize("https://web.facebook.com/reel/987654321?_rdr"))
        assertEquals("https://www.facebook.com/page/videos/555/",
            UrlParser.normalize("https://mbasic.facebook.com/page/videos/555/"))
    }
    @Test fun lFacebookRedirectIsUnwrapped() {
        val wrapped = "https://l.facebook.com/l.php?u=https%3A%2F%2Fwww.facebook.com%2Freel%2F111222333%3Fmibextid%3Dabc&h=AT0xyz&s=1"
        assertEquals("https://www.facebook.com/reel/111222333", UrlParser.normalize(wrapped))
    }
    @Test fun lmFacebookAndFlxWarn() {
        assertEquals("https://www.facebook.com/watch/?v=42",
            UrlParser.normalize("https://lm.facebook.com/l.php?u=https%3A%2F%2Fm.facebook.com%2Fwatch%2F%3Fv%3D42"))
        assertEquals("https://fb.watch/abcDEF/",
            UrlParser.normalize("https://www.facebook.com/flx/warn/?u=https%3A%2F%2Ffb.watch%2FabcDEF%2F&e=1"))
    }
    @Test fun fbWatchKept() {
        assertEquals("https://fb.watch/xYz123/", UrlParser.normalize("https://fb.watch/xYz123/"))
    }
    @Test fun linkInsideSharedText() {
        assertEquals(
            "https://www.facebook.com/reel/123",
            UrlParser.normalize("شوف الفيديو ده 😂 https://www.facebook.com/reel/123?mibextid=zz.\nمن فيسبوك")
        )
    }
    @Test fun trailingPunctuationTrimmed() {
        assertEquals("https://fb.watch/q1/", UrlParser.extractUrl("look (https://fb.watch/q1/),"))
    }
    @Test fun noUrl() {
        assertNull(UrlParser.normalize("مفيش لينك هنا"))
        assertNull(UrlParser.normalize(null))
        assertNull(UrlParser.normalize(""))
    }
    @Test fun nonFacebookUntouched() {
        assertEquals("https://example.com/v?a=1", UrlParser.normalize("https://example.com/v?a=1"))
        assertTrue(!UrlParser.looksLikeFacebook("https://example.com/v"))
        assertTrue(UrlParser.looksLikeFacebook("https://l.facebook.com/l.php?u=x"))
    }
    @Test fun doubleWrapped() {
        val inner = "https://l.facebook.com/l.php?u=https%3A%2F%2Fwww.facebook.com%2Freel%2F7"
        val outer = "https://l.facebook.com/l.php?u=" + java.net.URLEncoder.encode(inner, "UTF-8")
        assertEquals("https://www.facebook.com/reel/7", UrlParser.normalize(outer))
    }
}
