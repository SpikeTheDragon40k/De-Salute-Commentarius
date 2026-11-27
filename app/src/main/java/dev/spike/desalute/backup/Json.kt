package dev.spike.desalute.backup

/**
 * Minimal JSON writer and parser for the backup payload (objects, arrays, strings, integers,
 * booleans, null). Kept in-house so backup code runs and is tested on a plain JVM without
 * Android's org.json and without a serialization library.
 */
object Json {
    fun write(value: Any?): String = StringBuilder().also { write(value, it) }.toString()

    private fun write(value: Any?, sb: StringBuilder) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(value)
            is Int, is Long -> sb.append(value)
            is String -> string(value, sb)
            is Map<*, *> -> {
                sb.append('{')
                value.entries.forEachIndexed { i, (k, v) ->
                    if (i > 0) sb.append(',')
                    string(k as String, sb)
                    sb.append(':')
                    write(v, sb)
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                value.forEachIndexed { i, v ->
                    if (i > 0) sb.append(',')
                    write(v, sb)
                }
                sb.append(']')
            }
            else -> throw IllegalArgumentException("Unsupported JSON value: ${value::class}")
        }
    }

    private fun string(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    class ParseException(message: String) : Exception(message)

    fun parse(text: String): Any? = Parser(text).run {
        val v = value(0)
        skipWs()
        if (pos != text.length) fail("Trailing characters")
        v
    }

    private class Parser(val s: String) {
        var pos = 0

        fun fail(msg: String): Nothing = throw ParseException("$msg at $pos")

        fun skipWs() {
            while (pos < s.length && s[pos] in " \t\r\n") pos++
        }

        fun value(depth: Int): Any? {
            if (depth > 32) fail("Too deep")
            skipWs()
            if (pos >= s.length) fail("Unexpected end")
            return when (s[pos]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> number()
            }
        }

        fun literal(word: String, v: Any?): Any? {
            if (!s.startsWith(word, pos)) fail("Bad literal")
            pos += word.length
            return v
        }

        fun number(): Long {
            val start = pos
            if (pos < s.length && s[pos] == '-') pos++
            while (pos < s.length && s[pos].isDigit()) pos++
            val text = s.substring(start, pos)
            if (pos < s.length && s[pos] in ".eE") fail("Only integers are supported")
            return text.toLongOrNull() ?: fail("Bad number")
        }

        fun str(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (pos >= s.length) fail("Unterminated string")
                val c = s[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (pos >= s.length) fail("Bad escape")
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (pos + 4 > s.length) fail("Bad unicode escape")
                                sb.append(s.substring(pos, pos + 4).toIntOrNull(16)?.toChar() ?: fail("Bad unicode escape"))
                                pos += 4
                            }
                            else -> fail("Bad escape \\$e")
                        }
                    }
                    c < ' ' -> fail("Control character in string")
                    else -> sb.append(c)
                }
            }
        }

        fun obj(depth: Int): Map<String, Any?> {
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < s.length && s[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                if (pos >= s.length || s[pos] != '"') fail("Expected key")
                val key = str()
                skipWs()
                if (pos >= s.length || s[pos] != ':') fail("Expected :")
                pos++
                map[key] = value(depth + 1)
                skipWs()
                if (pos >= s.length) fail("Unterminated object")
                when (s[pos++]) {
                    ',' -> continue
                    '}' -> return map
                    else -> fail("Expected , or }")
                }
            }
        }

        fun arr(depth: Int): List<Any?> {
            pos++
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list += value(depth + 1)
                skipWs()
                if (pos >= s.length) fail("Unterminated array")
                when (s[pos++]) {
                    ',' -> continue
                    ']' -> return list
                    else -> fail("Expected , or ]")
                }
            }
        }
    }
}
