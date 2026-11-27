package dev.spike.desalute.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JsonTest {
    @Test
    fun roundTrip() {
        val value = mapOf(
            "s" to "quote \" backslash \\ newline \n tab \t ctrl \u0001 è ☕",
            "n" to 1_790_000_000_000L,
            "neg" to -5L,
            "b" to true,
            "z" to null,
            "list" to listOf(1L, "two", listOf<Any?>(), mapOf<String, Any?>()),
        )
        assertEquals(value, Json.parse(Json.write(value)))
    }

    @Test
    fun whitespaceAndEscapes() {
        assertEquals(mapOf("a" to listOf(1L, 2L), "b" to "é/"), Json.parse(" { \"a\" : [ 1 , 2 ] ,\n\"b\":\"\\u00e9\\/\" } "))
    }

    @Test
    fun rejectsMalformedInput() {
        for (bad in listOf("", "{", "[1,]", "{\"a\"}", "{\"a\":1,}", "\"open", "tru", "1.5", "1e3", "{} x", "\"a\u0001\"", "\"\\x\"")) {
            assertThrows(bad, Json.ParseException::class.java) { Json.parse(bad) }
        }
    }

    @Test
    fun rejectsDeepNesting() {
        assertThrows(Json.ParseException::class.java) { Json.parse("[".repeat(100) + "]".repeat(100)) }
    }
}
