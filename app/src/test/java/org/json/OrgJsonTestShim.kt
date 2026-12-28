@file:Suppress("unused")

package org.json

/**
 * Lightweight test-only implementation of Android's org.json classes so local JVM unit tests
 * can exercise JSONObject / JSONArray serialization round-trips offline without android.jar stubs.
 */
class JSONException(message: String?) : Exception(message)

class JSONObject {
    private val entries = LinkedHashMap<String, Any>()

    constructor()

    constructor(json: String?) {
        val parsed = JsonParser(json).parse()
        if (parsed !is JSONObject) {
            throw JSONException("Expected JSONObject")
        }
        entries.putAll(parsed.entries)
    }

    fun put(name: String, value: Boolean): JSONObject {
        entries[name] = value
        return this
    }

    fun put(name: String, value: Double): JSONObject {
        if (value.isNaN() || value.isInfinite()) {
            throw JSONException("Forbidden numeric value: $value")
        }
        entries[name] = value
        return this
    }

    fun put(name: String, value: Int): JSONObject {
        entries[name] = value
        return this
    }

    fun put(name: String, value: Long): JSONObject {
        entries[name] = value
        return this
    }

    fun put(name: String, value: Any?): JSONObject {
        if (value == null) {
            entries.remove(name)
        } else {
            entries[name] = value
        }
        return this
    }

    fun has(name: String): Boolean = entries.containsKey(name)

    fun opt(name: String): Any? = entries[name]

    @JvmOverloads
    fun optString(name: String, fallback: String = ""): String {
        val value = entries[name]
        return if (value == null || value === NULL) fallback else value.toString()
    }

    @JvmOverloads
    fun optBoolean(name: String, fallback: Boolean = false): Boolean {
        val value = entries[name]
        return when (value) {
            is Boolean -> value
            is String -> when {
                value.equals("true", ignoreCase = true) -> true
                value.equals("false", ignoreCase = true) -> false
                else -> fallback
            }
            else -> fallback
        }
    }

    @JvmOverloads
    fun optDouble(name: String, fallback: Double = Double.NaN): Double {
        val value = entries[name]
        return when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: fallback
            else -> fallback
        }
    }

    @JvmOverloads
    fun optInt(name: String, fallback: Int = 0): Int {
        val value = entries[name]
        return when (value) {
            is Number -> value.toInt()
            is String -> value.toIntOrNull() ?: fallback
            else -> fallback
        }
    }

    @JvmOverloads
    fun optLong(name: String, fallback: Long = 0L): Long {
        val value = entries[name]
        return when (value) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull() ?: fallback
            else -> fallback
        }
    }

    fun optJSONObject(name: String): JSONObject? = entries[name] as? JSONObject

    fun optJSONArray(name: String): JSONArray? = entries[name] as? JSONArray

    override fun toString(): String {
        val sb = StringBuilder()
        sb.append('{')
        var first = true
        for ((k, v) in entries) {
            if (!first) sb.append(',')
            first = false
            JsonParser.appendQuotedString(sb, k)
            sb.append(':')
            JsonParser.appendValue(sb, v)
        }
        sb.append('}')
        return sb.toString()
    }

    companion object {
        @JvmField
        val NULL: Any = object : Any() {
            override fun toString(): String = "null"
        }
    }
}

class JSONArray {
    private val values = ArrayList<Any>()

    constructor()

    constructor(copyFrom: Collection<*>?) {
        copyFrom?.forEach { values.add(it ?: JSONObject.NULL) }
    }

    constructor(json: String?) {
        val parsed = JsonParser(json).parse()
        if (parsed !is JSONArray) {
            throw JSONException("Expected JSONArray")
        }
        values.addAll(parsed.values)
    }

    fun length(): Int = values.size

    fun put(value: Any?): JSONArray {
        values.add(value ?: JSONObject.NULL)
        return this
    }

    fun opt(index: Int): Any? = values.getOrNull(index)

    @JvmOverloads
    fun optString(index: Int, fallback: String = ""): String {
        val value = opt(index)
        return if (value == null || value === JSONObject.NULL) fallback else value.toString()
    }

    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject

    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    override fun toString(): String {
        val sb = StringBuilder()
        sb.append('[')
        for (i in values.indices) {
            if (i > 0) sb.append(',')
            JsonParser.appendValue(sb, values[i])
        }
        sb.append(']')
        return sb.toString()
    }
}

private class JsonParser(input: String?) {
    private val src: String = input ?: throw JSONException("Null JSON input")
    private var pos: Int = 0

    fun parse(): Any {
        skipWhitespace()
        val value = parseValue()
        skipWhitespace()
        if (pos != src.length) {
            throw JSONException("Unexpected trailing content at index $pos")
        }
        return value
    }

    private fun parseValue(): Any {
        skipWhitespace()
        if (pos >= src.length) throw JSONException("Unexpected end of JSON")
        return when (val ch = src[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> { expectLiteral("true"); true }
            'f' -> { expectLiteral("false"); false }
            'n' -> { expectLiteral("null"); JSONObject.NULL }
            '-', in '0'..'9' -> parseNumber()
            else -> throw JSONException("Unexpected character '$ch' at index $pos")
        }
    }

    private fun parseObject(): JSONObject {
        pos++
        val obj = JSONObject()
        skipWhitespace()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return obj
        }
        while (true) {
            skipWhitespace()
            if (pos >= src.length || src[pos] != '"') {
                throw JSONException("Expected string key at index $pos")
            }
            val key = parseString()
            skipWhitespace()
            if (pos >= src.length || src[pos] != ':') {
                throw JSONException("Expected ':' at index $pos")
            }
            pos++
            obj.put(key, parseValue())
            skipWhitespace()
            if (pos >= src.length) throw JSONException("Unterminated object")
            when (src[pos++]) {
                '}' -> return obj
                ',' -> continue
                else -> throw JSONException("Expected ',' or '}' at index ${pos - 1}")
            }
        }
    }

    private fun parseArray(): JSONArray {
        pos++
        val arr = JSONArray()
        skipWhitespace()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return arr
        }
        while (true) {
            arr.put(parseValue())
            skipWhitespace()
            if (pos >= src.length) throw JSONException("Unterminated array")
            when (src[pos++]) {
                ']' -> return arr
                ',' -> continue
                else -> throw JSONException("Expected ',' or ']' at index ${pos - 1}")
            }
        }
    }

    private fun parseString(): String {
        pos++
        val sb = StringBuilder()
        while (pos < src.length) {
            when (val ch = src[pos++]) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) throw JSONException("Unterminated escape sequence")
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
                            if (pos + 4 > src.length) throw JSONException("Invalid unicode escape")
                            val hex = src.substring(pos, pos + 4)
                            pos += 4
                            val code = hex.toIntOrNull(16) ?: throw JSONException("Invalid unicode escape: $hex")
                            sb.append(code.toChar())
                        }
                        else -> throw JSONException("Invalid escape character: \\$esc")
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw JSONException("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (src[pos] == '-') pos++
        while (pos < src.length && src[pos].isDigit()) pos++
        var isFloat = false
        if (pos < src.length && src[pos] == '.') {
            isFloat = true
            pos++
            while (pos < src.length && src[pos].isDigit()) pos++
        }
        if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
            isFloat = true
            pos++
            if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
            while (pos < src.length && src[pos].isDigit()) pos++
        }
        val raw = src.substring(start, pos)
        return try {
            if (isFloat) {
                raw.toDouble()
            } else {
                val l = raw.toLong()
                if (l in Int.MIN_VALUE..Int.MAX_VALUE) l.toInt() else l
            }
        } catch (e: NumberFormatException) {
            throw JSONException("Invalid number: $raw")
        }
    }

    private fun expectLiteral(literal: String) {
        if (!src.startsWith(literal, pos)) {
            throw JSONException("Expected '$literal' at index $pos")
        }
        pos += literal.length
    }

    private fun skipWhitespace() {
        while (pos < src.length && src[pos] in charArrayOf(' ', '\t', '\r', '\n')) {
            pos++
        }
    }

    companion object {
        fun appendValue(sb: StringBuilder, value: Any?) {
            when {
                value == null || value === JSONObject.NULL -> sb.append("null")
                value is JSONObject || value is JSONArray || value is Boolean || value is Number -> sb.append(value.toString())
                else -> appendQuotedString(sb, value.toString())
            }
        }

        fun appendQuotedString(sb: StringBuilder, text: String) {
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
                    else -> if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
            sb.append('"')
        }
    }
}
