package org.json

/**
 * JVM unit-test implementation of Android's built-in `org.json` classes so unit tests
 * execute real JSON parsing and formatting rather than `android.jar` no-op stubs.
 */
open class JSONException : Exception {
    constructor(s: String?) : super(s)
    constructor(message: String?, cause: Throwable?) : super(message, cause)
    constructor(cause: Throwable?) : super(cause)
}

open class JSONObject {
    internal val values = LinkedHashMap<String, Any>()

    constructor()

    constructor(copyFrom: Map<*, *>?) {
        if (copyFrom != null) {
            for ((k, v) in copyFrom) {
                if (k != null) {
                    values[k.toString()] = wrap(v) ?: NULL
                }
            }
        }
    }

    @Throws(JSONException::class)
    constructor(json: String) {
        val parsed = SimpleJsonParser(json).parseRoot()
        if (parsed !is JSONObject) throw JSONException("Value is not a JSONObject")
        values.putAll(parsed.values)
    }

    fun length(): Int = values.size

    @Throws(JSONException::class)
    fun put(name: String, value: Boolean): JSONObject {
        values[name] = value
        return this
    }

    @Throws(JSONException::class)
    fun put(name: String, value: Double): JSONObject {
        if (value.isNaN() || value.isInfinite()) throw JSONException("Forbidden numeric value: $value")
        values[name] = value
        return this
    }

    @Throws(JSONException::class)
    fun put(name: String, value: Int): JSONObject {
        values[name] = value
        return this
    }

    @Throws(JSONException::class)
    fun put(name: String, value: Long): JSONObject {
        values[name] = value
        return this
    }

    @Throws(JSONException::class)
    fun put(name: String, value: Any?): JSONObject {
        if (value == null) values.remove(name) else values[name] = value
        return this
    }

    @Throws(JSONException::class)
    fun putOpt(name: String?, value: Any?): JSONObject {
        if (name != null && value != null) put(name, value)
        return this
    }

    fun remove(name: String?): Any? = if (name == null) null else values.remove(name)

    fun has(name: String?): Boolean = name != null && values.containsKey(name)

    fun isNull(name: String?): Boolean {
        val v = if (name == null) null else values[name]
        return v == null || v === NULL
    }

    fun opt(name: String?): Any? = if (name == null) null else values[name]

    @Throws(JSONException::class)
    fun get(name: String): Any = values[name] ?: throw JSONException("No value for $name")

    @Throws(JSONException::class)
    fun getBoolean(name: String): Boolean = when (val v = get(name)) {
        is Boolean -> v
        is String -> when {
            v.equals("true", ignoreCase = true) -> true
            v.equals("false", ignoreCase = true) -> false
            else -> throw JSONException("Not a boolean: $name")
        }
        else -> throw JSONException("Not a boolean: $name")
    }

    fun optBoolean(name: String): Boolean = optBoolean(name, false)

    fun optBoolean(name: String, fallback: Boolean): Boolean =
        try {
            if (has(name) && !isNull(name)) getBoolean(name) else fallback
        } catch (_: JSONException) {
            fallback
        }

    @Throws(JSONException::class)
    fun getDouble(name: String): Double = when (val v = get(name)) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull() ?: throw JSONException("Not a double: $name")
        else -> throw JSONException("Not a double: $name")
    }

    fun optDouble(name: String): Double = optDouble(name, Double.NaN)

    fun optDouble(name: String, fallback: Double): Double =
        try {
            if (has(name) && !isNull(name)) getDouble(name) else fallback
        } catch (_: JSONException) {
            fallback
        }

    @Throws(JSONException::class)
    fun getInt(name: String): Int = when (val v = get(name)) {
        is Number -> v.toInt()
        is String -> v.toDoubleOrNull()?.toInt() ?: throw JSONException("Not an int: $name")
        else -> throw JSONException("Not an int: $name")
    }

    fun optInt(name: String): Int = optInt(name, 0)

    fun optInt(name: String, fallback: Int): Int =
        try {
            if (has(name) && !isNull(name)) getInt(name) else fallback
        } catch (_: JSONException) {
            fallback
        }

    @Throws(JSONException::class)
    fun getLong(name: String): Long = when (val v = get(name)) {
        is Number -> v.toLong()
        is String -> v.toDoubleOrNull()?.toLong() ?: throw JSONException("Not a long: $name")
        else -> throw JSONException("Not a long: $name")
    }

    fun optLong(name: String): Long = optLong(name, 0L)

    fun optLong(name: String, fallback: Long): Long =
        try {
            if (has(name) && !isNull(name)) getLong(name) else fallback
        } catch (_: JSONException) {
            fallback
        }

    @Throws(JSONException::class)
    fun getString(name: String): String {
        val v = get(name)
        if (v === NULL) throw JSONException("Null string: $name")
        return v.toString()
    }

    fun optString(name: String): String = optString(name, "")

    fun optString(name: String, fallback: String): String {
        val v = values[name]
        return if (v == null || v === NULL) fallback else v.toString()
    }

    @Throws(JSONException::class)
    fun getJSONObject(name: String): JSONObject =
        get(name) as? JSONObject ?: throw JSONException("Not a JSONObject: $name")

    fun optJSONObject(name: String?): JSONObject? = opt(name) as? JSONObject

    @Throws(JSONException::class)
    fun getJSONArray(name: String): JSONArray =
        get(name) as? JSONArray ?: throw JSONException("Not a JSONArray: $name")

    fun optJSONArray(name: String?): JSONArray? = opt(name) as? JSONArray

    fun keys(): MutableIterator<String> = values.keys.iterator()

    override fun toString(): String = writeJson(0, 0)

    @Throws(JSONException::class)
    fun toString(indentSpaces: Int): String = writeJson(indentSpaces.coerceAtLeast(0), 0)

    internal fun writeJson(indent: Int, depth: Int): String {
        if (values.isEmpty()) return "{}"
        val sb = StringBuilder("{")
        val pretty = indent > 0
        val nextDepth = depth + 1
        var first = true
        for ((key, value) in values) {
            if (!first) sb.append(',')
            first = false
            if (pretty) {
                sb.append('\n')
                repeat(nextDepth * indent) { sb.append(' ') }
            }
            sb.append(quote(key))
            sb.append(if (pretty) ": " else ":")
            sb.append(valueToJson(value, indent, nextDepth))
        }
        if (pretty) {
            sb.append('\n')
            repeat(depth * indent) { sb.append(' ') }
        }
        sb.append('}')
        return sb.toString()
    }

    companion object {
        @JvmField
        val NULL: Any = object {
            override fun equals(other: Any?): Boolean = other === this || other == null
            override fun hashCode(): Int = 0
            override fun toString(): String = "null"
        }

        @JvmStatic
        fun quote(data: String?): String {
            if (data == null) return "\"\""
            val sb = StringBuilder("\"")
            for (c in data) {
                when (c) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> if (c.code < 0x20) {
                        sb.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(c)
                    }
                }
            }
            sb.append('"')
            return sb.toString()
        }

        @JvmStatic
        fun wrap(o: Any?): Any? = when (o) {
            null, NULL -> NULL
            is JSONObject, is JSONArray, is Boolean, is Number, is String -> o
            is Collection<*> -> JSONArray(o)
            is Map<*, *> -> JSONObject(o)
            else -> o.toString()
        }

        internal fun valueToJson(v: Any?, indent: Int, depth: Int): String = when {
            v == null || v === NULL -> "null"
            v is JSONObject -> v.writeJson(indent, depth)
            v is JSONArray -> v.writeJson(indent, depth)
            v is Boolean -> v.toString()
            v is Number -> {
                val d = v.toDouble()
                if (d.isNaN() || d.isInfinite()) throw JSONException("Forbidden numeric value: $d")
                v.toString()
            }
            else -> quote(v.toString())
        }
    }
}

open class JSONArray {
    internal val values = ArrayList<Any>()

    constructor()

    constructor(copyFrom: Collection<*>?) {
        copyFrom?.forEach { values.add(JSONObject.wrap(it) ?: JSONObject.NULL) }
    }

    @Throws(JSONException::class)
    constructor(json: String) {
        val parsed = SimpleJsonParser(json).parseRoot()
        if (parsed !is JSONArray) throw JSONException("Value is not a JSONArray")
        values.addAll(parsed.values)
    }

    fun length(): Int = values.size

    fun put(value: Boolean): JSONArray {
        values.add(value)
        return this
    }

    @Throws(JSONException::class)
    fun put(value: Double): JSONArray {
        if (value.isNaN() || value.isInfinite()) throw JSONException("Forbidden numeric value: $value")
        values.add(value)
        return this
    }

    fun put(value: Int): JSONArray {
        values.add(value)
        return this
    }

    fun put(value: Long): JSONArray {
        values.add(value)
        return this
    }

    fun put(value: Any?): JSONArray {
        values.add(value ?: JSONObject.NULL)
        return this
    }

    fun isNull(index: Int): Boolean {
        val v = opt(index)
        return v == null || v === JSONObject.NULL
    }

    fun opt(index: Int): Any? = if (index in values.indices) values[index] else null

    @Throws(JSONException::class)
    fun get(index: Int): Any = opt(index) ?: throw JSONException("Index $index out of range")

    @Throws(JSONException::class)
    fun getString(index: Int): String {
        val v = get(index)
        if (v === JSONObject.NULL) throw JSONException("Null at $index")
        return v.toString()
    }

    fun optString(index: Int): String = optString(index, "")

    fun optString(index: Int, fallback: String): String {
        val v = opt(index)
        return if (v == null || v === JSONObject.NULL) fallback else v.toString()
    }

    @Throws(JSONException::class)
    fun getInt(index: Int): Int = when (val v = get(index)) {
        is Number -> v.toInt()
        is String -> v.toDoubleOrNull()?.toInt() ?: throw JSONException("Not an int at $index")
        else -> throw JSONException("Not an int at $index")
    }

    fun optInt(index: Int): Int = optInt(index, 0)

    fun optInt(index: Int, fallback: Int): Int =
        try {
            if (isNull(index)) fallback else getInt(index)
        } catch (_: JSONException) {
            fallback
        }

    @Throws(JSONException::class)
    fun getJSONObject(index: Int): JSONObject =
        get(index) as? JSONObject ?: throw JSONException("Not a JSONObject at $index")

    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject

    @Throws(JSONException::class)
    fun getJSONArray(index: Int): JSONArray =
        get(index) as? JSONArray ?: throw JSONException("Not a JSONArray at $index")

    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    override fun equals(other: Any?): Boolean = other is JSONArray && values == other.values

    override fun hashCode(): Int = values.hashCode()

    override fun toString(): String = writeJson(0, 0)

    @Throws(JSONException::class)
    fun toString(indentSpaces: Int): String = writeJson(indentSpaces.coerceAtLeast(0), 0)

    internal fun writeJson(indent: Int, depth: Int): String {
        if (values.isEmpty()) return "[]"
        val sb = StringBuilder("[")
        val pretty = indent > 0
        val nextDepth = depth + 1
        for (i in values.indices) {
            if (i > 0) sb.append(',')
            if (pretty) {
                sb.append('\n')
                repeat(nextDepth * indent) { sb.append(' ') }
            }
            sb.append(JSONObject.valueToJson(values[i], indent, nextDepth))
        }
        if (pretty) {
            sb.append('\n')
            repeat(depth * indent) { sb.append(' ') }
        }
        sb.append(']')
        return sb.toString()
    }
}

private class SimpleJsonParser(private val src: String) {
    private var pos = 0

    fun parseRoot(): Any {
        skipWhitespace()
        val value = parseValue()
        skipWhitespace()
        if (pos != src.length) throw JSONException("Unexpected trailing characters at $pos")
        return value
    }

    private fun parseValue(): Any {
        skipWhitespace()
        if (pos >= src.length) throw JSONException("Unexpected end of input")
        return when (val c = src[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> {
                expectLiteral("true")
                true
            }
            'f' -> {
                expectLiteral("false")
                false
            }
            'n' -> {
                expectLiteral("null")
                JSONObject.NULL
            }
            '-', in '0'..'9' -> parseNumber()
            else -> throw JSONException("Unexpected character '$c' at $pos")
        }
    }

    private fun parseObject(): JSONObject {
        pos++ // '{'
        val obj = JSONObject()
        skipWhitespace()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return obj
        }
        while (true) {
            skipWhitespace()
            if (pos >= src.length || src[pos] != '"') throw JSONException("Expected string key at $pos")
            val key = parseString()
            skipWhitespace()
            if (pos >= src.length || src[pos] != ':') throw JSONException("Expected ':' at $pos")
            pos++
            val value = parseValue()
            obj.values[key] = value
            skipWhitespace()
            if (pos >= src.length) throw JSONException("Unterminated object")
            when (val sep = src[pos++]) {
                '}' -> break
                ',' -> Unit
                else -> throw JSONException("Expected ',' or '}' at ${pos - 1}, got '$sep'")
            }
        }
        return obj
    }

    private fun parseArray(): JSONArray {
        pos++ // '['
        val arr = JSONArray()
        skipWhitespace()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return arr
        }
        while (true) {
            arr.values.add(parseValue())
            skipWhitespace()
            if (pos >= src.length) throw JSONException("Unterminated array")
            when (val sep = src[pos++]) {
                ']' -> break
                ',' -> Unit
                else -> throw JSONException("Expected ',' or ']' at ${pos - 1}, got '$sep'")
            }
        }
        return arr
    }

    private fun parseString(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < src.length) {
            when (val c = src[pos++]) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) throw JSONException("Unterminated escape")
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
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
                        else -> throw JSONException("Invalid escape: \\$esc")
                    }
                }
                else -> sb.append(c)
            }
        }
        throw JSONException("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (src[pos] == '-') pos++
        var isFloat = false
        while (pos < src.length) {
            val c = src[pos]
            if (c in '0'..'9') {
                pos++
            } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                isFloat = true
                pos++
            } else {
                break
            }
        }
        val token = src.substring(start, pos)
        if (!isFloat) {
            val l = token.toLongOrNull() ?: throw JSONException("Invalid number: $token")
            return if (l in Int.MIN_VALUE..Int.MAX_VALUE) l.toInt() else l
        }
        return token.toDoubleOrNull() ?: throw JSONException("Invalid number: $token")
    }

    private fun expectLiteral(literal: String) {
        if (!src.startsWith(literal, pos)) throw JSONException("Expected '$literal' at $pos")
        pos += literal.length
    }

    private fun skipWhitespace() {
        while (pos < src.length && (src[pos] == ' ' || src[pos] == '\t' || src[pos] == '\n' || src[pos] == '\r')) {
            pos++
        }
    }
}
