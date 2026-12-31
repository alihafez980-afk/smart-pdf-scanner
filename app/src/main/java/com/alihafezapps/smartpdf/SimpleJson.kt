package com.alihafezapps.smartpdf

/**
 * Tiny pure-Kotlin JSON object/array parser & serializer so all model & storage logic
 * runs cleanly on both Android and standard JVM JUnit tests with zero external dependencies.
 */
class JsonObj {
    private val map = LinkedHashMap<String, Any?>()

    fun put(key: String, value: Any?): JsonObj {
        map[key] = value
        return this
    }

    fun keys(): Set<String> = map.keys
    fun optString(key: String, fallback: String = ""): String = (map[key] as? String) ?: fallback
    fun optDouble(key: String, fallback: Double = 0.0): Double = when (val v = map[key]) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull() ?: fallback
        else -> fallback
    }
    fun optFloat(key: String, fallback: Float = 0f): Float = optDouble(key, fallback.toDouble()).toFloat()
    fun optLong(key: String, fallback: Long = 0L): Long = when (val v = map[key]) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull() ?: fallback
        else -> fallback
    }
    fun optInt(key: String, fallback: Int = 0): Int = optLong(key, fallback.toLong()).toInt()
    fun optBoolean(key: String, fallback: Boolean = false): Boolean = when (val v = map[key]) {
        is Boolean -> v
        is String -> v.equals("true", ignoreCase = true)
        else -> fallback
    }
    fun optObj(key: String): JsonObj? = map[key] as? JsonObj
    fun optArr(key: String): JsonArr? = map[key] as? JsonArr

    override fun toString(): String = buildString { appendJsonValue(this, this@JsonObj) }

    companion object {
        fun parse(raw: String): JsonObj? = runCatching {
            val p = JsonParser(raw)
            val v = p.parseValue()
            p.skipWs()
            if (p.pos != raw.length) null else v as? JsonObj
        }.getOrNull()
    }
}

class JsonArr {
    private val list = ArrayList<Any?>()
    fun put(value: Any?): JsonArr {
        list.add(value)
        return this
    }
    fun length(): Int = list.size
    fun optObj(index: Int): JsonObj? = list.getOrNull(index) as? JsonObj
    fun optString(index: Int): String? = list.getOrNull(index) as? String
    override fun toString(): String = buildString { appendJsonValue(this, this@JsonArr) }
}

private fun appendJsonValue(sb: StringBuilder, v: Any?) {
    when (v) {
        null -> sb.append("null")
        is Boolean -> sb.append(if (v) "true" else "false")
        is Int, is Long -> sb.append(v.toString())
        is Double -> {
            if (v.isNaN() || v.isInfinite()) sb.append("0")
            else if (v == v.toLong().toDouble()) sb.append(v.toLong())
            else sb.append(v)
        }
        is Float -> {
            if (v.isNaN() || v.isInfinite()) sb.append("0")
            else sb.append(v)
        }
        is String -> appendQuoted(sb, v)
        is JsonObj -> {
            sb.append('{')
            var first = true
            for (k in v.keys()) {
                if (!first) sb.append(',')
                first = false
                appendQuoted(sb, k)
                sb.append(':')
                val field = v.javaClass.getDeclaredField("map").apply { isAccessible = true }.get(v) as Map<*, *>
                appendJsonValue(sb, field[k])
            }
            sb.append('}')
        }
        is JsonArr -> {
            sb.append('[')
            val items = v.javaClass.getDeclaredField("list").apply { isAccessible = true }.get(v) as List<*>
            items.forEachIndexed { idx, item ->
                if (idx > 0) sb.append(',')
                appendJsonValue(sb, item)
            }
            sb.append(']')
        }
        else -> appendQuoted(sb, v.toString())
    }
}

private fun appendQuoted(sb: StringBuilder, s: String) {
    sb.append('"')
    for (ch in s) {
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

private class JsonParser(private val s: String) {
    var pos = 0

    fun skipWs() {
        while (pos < s.length && s[pos].isWhitespace()) pos++
    }

    fun parseValue(): Any? {
        skipWs()
        if (pos >= s.length) error("eof")
        return when (s[pos]) {
            '{' -> parseObj()
            '[' -> parseArr()
            '"' -> parseStr()
            't' -> { expect("true"); true }
            'f' -> { expect("false"); false }
            'n' -> { expect("null"); null }
            else -> parseNumber()
        }
    }

    private fun expect(lit: String) {
        if (!s.startsWith(lit, pos)) error("expected $lit")
        pos += lit.length
    }

    private fun parseObj(): JsonObj {
        pos++ // '{'
        val obj = JsonObj()
        skipWs()
        if (pos < s.length && s[pos] == '}') {
            pos++
            return obj
        }
        while (true) {
            skipWs()
            if (pos >= s.length || s[pos] != '"') error("expected key")
            val key = parseStr()
            skipWs()
            if (pos >= s.length || s[pos] != ':') error("expected :")
            pos++
            obj.put(key, parseValue())
            skipWs()
            if (pos >= s.length) error("unclosed obj")
            when (s[pos]) {
                ',' -> pos++
                '}' -> { pos++; return obj }
                else -> error("expected , or }")
            }
        }
    }

    private fun parseArr(): JsonArr {
        pos++ // '['
        val arr = JsonArr()
        skipWs()
        if (pos < s.length && s[pos] == ']') {
            pos++
            return arr
        }
        while (true) {
            arr.put(parseValue())
            skipWs()
            if (pos >= s.length) error("unclosed arr")
            when (s[pos]) {
                ',' -> pos++
                ']' -> { pos++; return arr }
                else -> error("expected , or ]")
            }
        }
    }

    private fun parseStr(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < s.length) {
            val ch = s[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= s.length) error("eof escape")
                    when (val esc = s[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = s.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> error("bad escape $esc")
                    }
                }
                else -> sb.append(ch)
            }
        }
        error("unclosed string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (pos < s.length && s[pos] == '-') pos++
        while (pos < s.length && s[pos].isDigit()) pos++
        var isFloat = false
        if (pos < s.length && s[pos] == '.') {
            isFloat = true
            pos++
            while (pos < s.length && s[pos].isDigit()) pos++
        }
        if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
            isFloat = true
            pos++
            if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
            while (pos < s.length && s[pos].isDigit()) pos++
        }
        val numStr = s.substring(start, pos)
        return if (isFloat) numStr.toDouble() else numStr.toLongOrNull() ?: numStr.toDouble()
    }
}
