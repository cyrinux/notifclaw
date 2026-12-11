package dev.cyrinux.notifclaw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val ready = Config(enabled = true, url = "https://z.example", token = "t")
    private fun n(pkg: String = "com.chat", title: String = "Bob", text: String = "hi") =
        Notif(pkg, "Chat", title, text, 0)

    @Test fun optInForwardsOnlySelected() {
        val c = ready.copy(mode = Mode.OPT_IN, selected = setOf("com.chat"))
        assertTrue(Rules.shouldForward(c, n()))
        assertFalse(Rules.shouldForward(c, n(pkg = "com.bank")))
    }

    @Test fun optInWithNothingSelectedForwardsNothing() {
        assertFalse(Rules.shouldForward(ready, n()))
    }

    @Test fun optOutForwardsAllButSelected() {
        val c = ready.copy(mode = Mode.OPT_OUT, selected = setOf("com.bank"))
        assertTrue(Rules.shouldForward(c, n()))
        assertFalse(Rules.shouldForward(c, n(pkg = "com.bank")))
    }

    @Test fun notReadyOrDisabledForwardsNothing() {
        val c = ready.copy(mode = Mode.OPT_OUT)
        assertFalse(Rules.shouldForward(c.copy(enabled = false), n()))
        assertFalse(Rules.shouldForward(c.copy(token = ""), n()))
        assertFalse(Rules.shouldForward(c.copy(url = " "), n()))
    }

    @Test fun skipsOngoingSummariesEmptyAndSelf() {
        val c = ready.copy(mode = Mode.OPT_OUT)
        assertFalse(Rules.shouldForward(c, n().copy(ongoing = true)))
        assertFalse(Rules.shouldForward(c, n().copy(groupSummary = true)))
        assertFalse(Rules.shouldForward(c, n(title = "", text = " ")))
        assertFalse(Rules.shouldForward(c, n(pkg = Rules.SELF)))
    }

    @Test fun messageHasPrefixAndFields() {
        val m = Rules.message(ready.copy(prefix = "P"), n(), "2026-12-11T10:00:00Z")
        assertEquals("P\n\nApp: Chat (com.chat)\nTitle: Bob\nText: hi\nPosted: 2026-12-11T10:00:00Z", m)
    }

    @Test fun messageOmitsBlankParts() {
        val m = Rules.message(ready.copy(prefix = ""), n(title = ""), "t")
        assertEquals("App: Chat (com.chat)\nText: hi\nPosted: t", m)
    }

    @Test fun webhookUrlNormalises() {
        assertEquals("https://z/webhook?agent=default", Rules.webhookUrl("https://z/", "default"))
        assertEquals("https://z/webhook?agent=a+b", Rules.webhookUrl("https://z/webhook", "a b"))
        assertEquals("https://z/webhook", Rules.webhookUrl("https://z", ""))
    }

    @Test fun sessionIdIsSafe() {
        assertEquals("notifclaw-com.chat", Rules.sessionId("com.chat"))
        assertEquals("notifclaw-a_b", Rules.sessionId("a/b"))
    }

    @Test fun dedupeDropsRepeatsWithinWindow() {
        val d0 = Dedupe(windowMs = 100)
        val (first, d1) = d0.check("k", 0)
        val (again, d2) = d1.check("k", 50)
        val (later, _) = d2.check("k", 200)
        assertTrue(first); assertFalse(again); assertTrue(later)
        assertTrue(d0.seen.isEmpty())
    }
}
