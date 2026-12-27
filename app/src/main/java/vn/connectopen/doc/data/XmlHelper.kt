package vn.connectopen.doc.data

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

internal object XmlHelper {

    fun unzipEntries(
        inputStream: InputStream,
        maxEntryBytes: Long = 16L * 1024L * 1024L,
        maxTotalBytes: Long = 64L * 1024L * 1024L
    ): Map<String, ByteArray> {
        val entries = LinkedHashMap<String, ByteArray>()
        var totalRead = 0L
        ZipInputStream(inputStream).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                    val bytes = zip.readBytesLimited(maxEntryBytes)
                    totalRead += bytes.size
                    if (totalRead > maxTotalBytes) {
                        throw IllegalStateException("Archive exceeds safe memory limit")
                    }
                    entries[normalizedName] = bytes
                }
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun InputStream.readBytesLimited(maxBytes: Long): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val read = read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalStateException("Entry exceeds safe memory limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun parseXml(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { isXIncludeAware = false }
            runCatching { isExpandEntityReferences = false }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    fun parseRelationships(bytes: ByteArray?, baseFolder: String): Map<String, String> {
        if (bytes == null) return emptyMap()
        val doc = runCatching { parseXml(bytes) }.getOrNull() ?: return emptyMap()
        val rels = LinkedHashMap<String, String>()
        val elements = doc.documentElement.childElements("Relationship")
        for (el in elements) {
            val id = el.getAttribute("Id")
            val target = el.getAttribute("Target")
            val targetMode = el.getAttribute("TargetMode")
            if (id.isNotBlank() && target.isNotBlank() && !targetMode.equals("External", ignoreCase = true)) {
                rels[id] = resolveZipTarget(baseFolder, target)
            }
        }
        return rels
    }

    fun parseExternalRelationships(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val doc = runCatching { parseXml(bytes) }.getOrNull() ?: return emptyMap()
        val rels = LinkedHashMap<String, String>()
        val elements = doc.documentElement.childElements("Relationship")
        for (el in elements) {
            val id = el.getAttribute("Id")
            val target = el.getAttribute("Target").trim()
            val targetMode = el.getAttribute("TargetMode")
            val lower = target.lowercase()
            if (id.isNotBlank() &&
                targetMode.equals("External", ignoreCase = true) &&
                (lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("mailto:"))
            ) {
                rels[id] = target
            }
        }
        return rels
    }

    fun resolveZipTarget(baseFolder: String, target: String): String {
        val cleanTarget = target.replace('\\', '/')
        if (cleanTarget.startsWith("/")) {
            return cleanTarget.trimStart('/')
        }
        val stack = ArrayDeque<String>()
        if (baseFolder.isNotBlank()) {
            baseFolder.split('/').filter { it.isNotBlank() }.forEach { stack.addLast(it) }
        }
        cleanTarget.split('/').filter { it.isNotBlank() && it != "." }.forEach { seg ->
            if (seg == "..") {
                if (stack.isNotEmpty()) stack.removeLast()
            } else {
                stack.addLast(seg)
            }
        }
        return stack.joinToString("/")
    }
}

internal fun Element.localTagName(): String =
    localName ?: tagName.substringAfter(':')

internal fun Element.childElements(localNameFilter: String? = null): List<Element> {
    val result = ArrayList<Element>()
    var node: Node? = firstChild
    while (node != null) {
        if (node is Element && (localNameFilter == null || node.localTagName() == localNameFilter)) {
            result.add(node)
        }
        node = node.nextSibling
    }
    return result
}

internal fun Element.firstChildElement(localName: String): Element? {
    var node: Node? = firstChild
    while (node != null) {
        if (node is Element && node.localTagName() == localName) {
            return node
        }
        node = node.nextSibling
    }
    return null
}

internal fun Element.descendantsByLocalName(localName: String): List<Element> {
    val result = ArrayList<Element>()
    val list = getElementsByTagNameNS("*", localName)
    for (i in 0 until list.length) {
        val item = list.item(i)
        if (item is Element) result.add(item)
    }
    if (result.isEmpty()) {
        val fallback = getElementsByTagName(localName)
        for (i in 0 until fallback.length) {
            val item = fallback.item(i)
            if (item is Element) result.add(item)
        }
    }
    return result
}

internal fun Element.attrByLocalName(localName: String): String {
    val direct = getAttribute(localName)
    if (direct.isNotBlank()) return direct
    val attrs = attributes
    for (i in 0 until attrs.length) {
        val attr = attrs.item(i)
        val attrLocal = attr.localName ?: attr.nodeName.substringAfter(':')
        if (attrLocal == localName && !attr.nodeValue.isNullOrBlank()) {
            return attr.nodeValue
        }
    }
    return ""
}
