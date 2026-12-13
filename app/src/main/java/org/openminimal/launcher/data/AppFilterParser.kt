package org.openminimal.launcher.data

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import org.xmlpull.v1.XmlPullParser

/**
 * Parsed contents of an ADW / Nova / Lawnchair icon pack `appfilter.xml`.
 *
 * [componentDrawables] keys are canonical `"package/full.class.Name"` strings so both short
 * (`pkg/.Main`) and full (`pkg/pkg.Main`) component keys match deterministically.
 */
data class IconPackFilter(
    val componentDrawables: Map<String, String> = emptyMap(),
    val packageFallbackDrawables: Map<String, String> = emptyMap(),
    val calendarComponentPrefixes: Map<String, String> = emptyMap(),
    val calendarPackagePrefixes: Map<String, String> = emptyMap(),
    val iconBacks: List<String> = emptyList(),
    val iconMask: String? = null,
    val iconUpon: String? = null,
    val scale: Float = 1f,
    val allDrawables: List<String> = emptyList(),
) {
    /** True when the pack provides at least one fallback masking asset for unthemed icons. */
    val hasMasking: Boolean
        get() = iconBacks.isNotEmpty() || iconMask != null || iconUpon != null

    /**
     * Looks up the `<calendar prefix="...">` drawable prefix for [appKey], checking exact
     * component match first and then package-level fallback.
     */
    fun findCalendarPrefix(appKey: String): String? {
        val normalized = AppFilterParser.normalizeComponentKey(AppProfileKey.decode(appKey)?.component ?: appKey) ?: return null
        val fullKey = "${normalized.first}/${normalized.second}"
        return calendarComponentPrefixes[fullKey] ?: calendarPackagePrefixes[normalized.first]
    }

    /**
     * Looks up the themed drawable name for [appKey] (a `ComponentName.flattenToString()` key).
     * When [dayOfMonth] (`1..31`) is supplied and the pack defines a `<calendar prefix="...">` entry,
     * returns `"<prefix><dayOfMonth>"`; otherwise tries exact component match and package fallback.
     */
    fun findDrawable(appKey: String, dayOfMonth: Int? = null): String? {
        if (dayOfMonth != null && dayOfMonth in 1..31) {
            findCalendarPrefix(appKey)?.let { prefix -> return "$prefix$dayOfMonth" }
        }
        val normalized = AppFilterParser.normalizeComponentKey(AppProfileKey.decode(appKey)?.component ?: appKey) ?: return null
        val fullKey = "${normalized.first}/${normalized.second}"
        return componentDrawables[fullKey] ?: packageFallbackDrawables[normalized.first]
    }
}

/**
 * Parses standard ADW / Nova / Lawnchair `appfilter.xml` and `drawable.xml` resources.
 * Supports both compiled Android [XmlPullParser] (`res/xml/appfilter.xml`) and plain XML streams
 * (`assets/appfilter.xml`, unit tests).
 */
object AppFilterParser {
    private const val COMPONENT_PREFIX = "ComponentInfo{"
    private const val COMPONENT_SUFFIX = "}"
    const val MIN_SCALE = 0.3f
    const val MAX_SCALE = 1.5f

    /**
     * Normalizes either `"ComponentInfo{pkg/cls}"` or `"pkg/cls"` (including short `pkg/.Cls`)
     * into `(packageName, fullClassName)`. Returns null if malformed.
     */
    fun normalizeComponentKey(raw: String?): Pair<String, String>? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val inner = if (trimmed.startsWith(COMPONENT_PREFIX) && trimmed.endsWith(COMPONENT_SUFFIX)) {
            trimmed.substring(COMPONENT_PREFIX.length, trimmed.length - COMPONENT_SUFFIX.length).trim()
        } else {
            trimmed
        }
        val slash = inner.indexOf('/')
        if (slash <= 0 || slash >= inner.lastIndex) return null
        val pkg = inner.substring(0, slash).trim()
        val clsRaw = inner.substring(slash + 1).trim()
        if (pkg.isEmpty() || clsRaw.isEmpty()) return null
        val fullCls = if (clsRaw.startsWith(".")) pkg + clsRaw else clsRaw
        return pkg to fullCls
    }

    fun parseXml(xml: String): IconPackFilter =
        parseStream(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))

    fun parseStream(stream: InputStream): IconPackFilter {
        val acc = Accumulator()
        runCatching {
            val factory = safeSaxFactory()
            val parser = factory.newSAXParser()
            parser.parse(
                stream,
                object : DefaultHandler() {
                    override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                        val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()).lowercase()
                        acc.onStartTag(
                            tag = tag,
                            attrCount = attributes.length,
                            attrNameAt = { i -> attributes.getLocalName(i).ifEmpty { attributes.getQName(i) } },
                            attrValueAt = { i -> attributes.getValue(i) },
                        )
                    }
                },
            )
        }
        return acc.build()
    }

    fun parse(parser: XmlPullParser): IconPackFilter {
        val acc = Accumulator()
        runCatching {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = parser.name.orEmpty().lowercase()
                    acc.onStartTag(
                        tag = tag,
                        attrCount = parser.attributeCount,
                        attrNameAt = { i -> parser.getAttributeName(i) },
                        attrValueAt = { i -> parser.getAttributeValue(i) },
                    )
                }
                event = parser.next()
            }
        }
        return acc.build()
    }

    /** Parses a standard icon-pack `drawable.xml` stream into distinct drawable names. */
    fun parseDrawableCatalogStream(stream: InputStream): List<String> {
        val names = LinkedHashSet<String>()
        runCatching {
            val parser = safeSaxFactory().newSAXParser()
            parser.parse(
                stream,
                object : DefaultHandler() {
                    override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                        val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()).lowercase()
                        if (tag == "item") {
                            attributes.getValue("drawable")?.trim()?.takeIf { it.isNotEmpty() }?.let(names::add)
                        }
                    }
                },
            )
        }
        return names.toList()
    }

    /** Parses a compiled Android `res/xml/drawable.xml` via [XmlPullParser]. */
    fun parseDrawableCatalog(parser: XmlPullParser): List<String> {
        val names = LinkedHashSet<String>()
        runCatching {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.equals("item", ignoreCase = true)) {
                    for (i in 0 until parser.attributeCount) {
                        if (parser.getAttributeName(i).equals("drawable", ignoreCase = true)) {
                            parser.getAttributeValue(i)?.trim()?.takeIf { it.isNotEmpty() }?.let(names::add)
                        }
                    }
                }
                event = parser.next()
            }
        }
        return names.toList()
    }

    private fun safeSaxFactory(): SAXParserFactory = SAXParserFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
    }

    private class Accumulator {
        private val componentDrawables = LinkedHashMap<String, String>()
        private val packageFallbacks = LinkedHashMap<String, String>()
        private val calendarComponentPrefixes = LinkedHashMap<String, String>()
        private val calendarPackagePrefixes = LinkedHashMap<String, String>()
        private val iconBacks = mutableListOf<String>()
        private var iconMask: String? = null
        private var iconUpon: String? = null
        private var scale: Float = 1f
        private val allDrawables = LinkedHashSet<String>()

        fun onStartTag(
            tag: String,
            attrCount: Int,
            attrNameAt: (Int) -> String?,
            attrValueAt: (Int) -> String?,
        ) {
            when (tag) {
                "item" -> {
                    var component: String? = null
                    var drawable: String? = null
                    for (i in 0 until attrCount) {
                        when (attrNameAt(i)?.lowercase()) {
                            "component" -> component = attrValueAt(i)
                            "drawable" -> drawable = attrValueAt(i)
                        }
                    }
                    val cleanDrawable = drawable?.trim()?.takeIf { it.isNotEmpty() } ?: return
                    allDrawables.add(cleanDrawable)
                    val normalized = normalizeComponentKey(component) ?: return
                    val fullKey = "${normalized.first}/${normalized.second}"
                    componentDrawables[fullKey] = cleanDrawable
                    packageFallbacks.putIfAbsent(normalized.first, cleanDrawable)
                }
                "calendar" -> {
                    var component: String? = null
                    var prefix: String? = null
                    for (i in 0 until attrCount) {
                        when (attrNameAt(i)?.lowercase()) {
                            "component" -> component = attrValueAt(i)
                            "prefix" -> prefix = attrValueAt(i)
                        }
                    }
                    val cleanPrefix = prefix?.trim()?.takeIf { it.isNotEmpty() } ?: return
                    val normalized = normalizeComponentKey(component) ?: return
                    val fullKey = "${normalized.first}/${normalized.second}"
                    calendarComponentPrefixes[fullKey] = cleanPrefix
                    calendarPackagePrefixes.putIfAbsent(normalized.first, cleanPrefix)
                }
                "iconback" -> {
                    for (i in 0 until attrCount) {
                        val name = attrNameAt(i)?.lowercase().orEmpty()
                        if (name == "img" || name.startsWith("img")) {
                            attrValueAt(i)?.trim()?.takeIf { it.isNotEmpty() }?.let { img ->
                                if (img !in iconBacks) iconBacks.add(img)
                            }
                        }
                    }
                }
                "iconmask" -> {
                    firstImageAttr(attrCount, attrNameAt, attrValueAt)?.let { iconMask = it }
                }
                "iconupon" -> {
                    firstImageAttr(attrCount, attrNameAt, attrValueAt)?.let { iconUpon = it }
                }
                "scale" -> {
                    for (i in 0 until attrCount) {
                        if (attrNameAt(i).equals("factor", ignoreCase = true)) {
                            attrValueAt(i)?.trim()?.toFloatOrNull()?.let { parsed ->
                                if (parsed.isFinite() && parsed > 0f) {
                                    scale = parsed.coerceIn(MIN_SCALE, MAX_SCALE)
                                }
                            }
                        }
                    }
                }
            }
        }

        private fun firstImageAttr(
            attrCount: Int,
            attrNameAt: (Int) -> String?,
            attrValueAt: (Int) -> String?,
        ): String? {
            var fallback: String? = null
            for (i in 0 until attrCount) {
                val name = attrNameAt(i)?.lowercase().orEmpty()
                val value = attrValueAt(i)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                if (name == "img1") return value
                if (fallback == null && (name == "img" || name.startsWith("img"))) fallback = value
            }
            return fallback
        }

        fun build(): IconPackFilter = IconPackFilter(
            componentDrawables = componentDrawables,
            packageFallbackDrawables = packageFallbacks,
            calendarComponentPrefixes = calendarComponentPrefixes,
            calendarPackagePrefixes = calendarPackagePrefixes,
            iconBacks = iconBacks,
            iconMask = iconMask,
            iconUpon = iconUpon,
            scale = scale,
            allDrawables = allDrawables.toList(),
        )
    }
}
