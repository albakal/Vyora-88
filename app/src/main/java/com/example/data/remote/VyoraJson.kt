package com.example.data.remote

/**
 * Pure-Kotlin strict RFC 8259 JSON parser/encoder with zero Android framework dependency
 * so storage protocol handling and error diagnostics behave identically on Android and JVM tests.
 */
internal class VyoraJsonObject(private val entries: Map<String, Any?>) {
    fun has(key: String): Boolean = entries.containsKey(key)

    fun isNull(key: String): Boolean = entries[key] == null

    fun optString(key: String, fallback: String = ""): String {
        val v = entries[key] ?: return fallback
        return when (v) {
            is String -> v
            is Number, is Boolean -> v.toString()
            else -> fallback
        }
    }

    fun optBoolean(key: String, fallback: Boolean = false): Boolean {
        return when (val v = entries[key]) {
            is Boolean -> v
            is String -> when (v.lowercase()) {
                "true" -> true
                "false" -> false
                else -> fallback
            }
            else -> fallback
        }
    }

    fun optLong(key: String, fallback: Long = 0L): Long =
        optLongOrNullSigned(key) ?: fallback

    fun optLongOrNull(key: String): Long? =
        optLongOrNullSigned(key)?.takeIf { it >= 0L }

    private fun optLongOrNullSigned(key: String): Long? {
        return when (val v = entries[key]) {
            is Number -> v.toLong()
            is String -> v.trim().toLongOrNull()
            else -> null
        }
    }

    fun optInt(key: String, fallback: Int = 0): Int =
        optLongOrNullSigned(key)?.toInt() ?: fallback

    fun optIntOrNull(key: String): Int? =
        optLongOrNullSigned(key)?.takeIf { it >= 0L && it <= Int.MAX_VALUE }?.toInt()

    fun optJSONObject(key: String): VyoraJsonObject? = entries[key] as? VyoraJsonObject

    fun optJSONArray(key: String): VyoraJsonArray? = entries[key] as? VyoraJsonArray
}

internal class VyoraJsonArray(private val items: List<Any?>) {
    fun length(): Int = items.size
    fun optJSONObject(index: Int): VyoraJsonObject? = items.getOrNull(index) as? VyoraJsonObject
}

internal object VyoraJson {

    fun parseObject(raw: String): VyoraJsonObject? {
        return runCatching {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{")) return null
            val parser = Parser(trimmed)
            val obj = parser.parseObject()
            parser.skipWhitespace()
            if (!parser.isAtEnd()) return null
            obj
        }.getOrNull()
    }

    fun parseArray(raw: String): VyoraJsonArray? {
        return runCatching {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("[")) return null
            val parser = Parser(trimmed)
            val arr = parser.parseArray()
            parser.skipWhitespace()
            if (!parser.isAtEnd()) return null
            arr
        }.getOrNull()
    }

    fun encodeObject(entries: Map<String, Any?>): String {
        val sb = StringBuilder()
        sb.append('{')
        var first = true
        for ((k, v) in entries) {
            if (!first) sb.append(',')
            first = false
            appendEscapedString(sb, k)
            sb.append(':')
            appendValue(sb, v)
        }
        sb.append('}')
        return sb.toString()
    }

    private fun appendValue(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Number -> sb.append(value.toString())
            else -> appendEscapedString(sb, value.toString())
        }
    }

    private fun appendEscapedString(sb: StringBuilder, text: String) {
        sb.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val src: String) {
        private var pos: Int = 0

        fun isAtEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }

        private fun expect(ch: Char) {
            skipWhitespace()
            if (pos >= src.length || src[pos] != ch) {
                throw IllegalArgumentException("Expected '$ch' at $pos")
            }
            pos++
        }

        fun parseObject(): VyoraJsonObject {
            expect('{')
            skipWhitespace()
            val map = linkedMapOf<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return VyoraJsonObject(map)
            }
            while (true) {
                skipWhitespace()
                val key = parseString()
                expect(':')
                skipWhitespace()
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return VyoraJsonObject(map)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        fun parseArray(): VyoraJsonArray {
            expect('[')
            skipWhitespace()
            val list = mutableListOf<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return VyoraJsonArray(list)
            }
            while (true) {
                skipWhitespace()
                list.add(parseValue())
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return VyoraJsonArray(list)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    if (!src.startsWith("true", pos)) throw IllegalArgumentException("Invalid literal at $pos")
                    pos += 4
                    true
                }
                'f' -> {
                    if (!src.startsWith("false", pos)) throw IllegalArgumentException("Invalid literal at $pos")
                    pos += 5
                    false
                }
                'n' -> {
                    if (!src.startsWith("null", pos)) throw IllegalArgumentException("Invalid literal at $pos")
                    pos += 4
                    null
                }
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '$ch' at $pos")
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Unknown escape '\\$esc'")
                        }
                    }
                    else -> {
                        if (ch.code < 0x20) throw IllegalArgumentException("Control char in string")
                        sb.append(ch)
                    }
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            if (pos >= src.length || src[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid number at $start")
            }
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                if (pos >= src.length || src[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid fraction at $pos")
                }
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                if (pos >= src.length || src[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent at $pos")
                }
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }
    }
}
