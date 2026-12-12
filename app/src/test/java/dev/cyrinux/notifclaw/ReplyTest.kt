package dev.cyrinux.notifclaw

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplyTest {
    @Test fun takesResponseField() {
        assertEquals("Noted.", Reply.summary("""{"response":"Noted.","model":"x"}"""))
    }

    @Test fun fallsBackToOtherFieldNames() {
        assertEquals("ok", Reply.summary("""{"reply":"ok"}"""))
        assertEquals("ok", Reply.summary("""{"message":"ok"}"""))
    }

    @Test fun nonJsonIsKeptRaw() {
        assertEquals("plain text", Reply.summary("plain text"))
    }

    @Test fun collapsesWhitespaceAndTruncates() {
        assertEquals("a b", Reply.summary("""{"response":"a\n\n  b"}"""))
        val long = "x".repeat(500)
        assertEquals(Reply.MAX + 1, Reply.summary(long).length)
        assertEquals('…', Reply.summary(long).last())
    }

    @Test fun blankIsEmpty() {
        assertEquals("", Reply.summary("   "))
    }
}
