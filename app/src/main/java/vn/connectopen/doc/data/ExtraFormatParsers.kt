package vn.connectopen.doc.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.Base64
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

object ExtraFormatParsers {

    private const val MAX_READ_BYTES = 12 * 1024 * 1024
    private const val MAX_STRUCTURED_ROWS = 4000
    private const val MAX_CODE_LINES = 8000

    private val VN_INVOICE_KEY_LABELS = mapOf(
        "KHMSHDon" to "Ký hiệu mẫu số",
        "KHHDon" to "Ký hiệu hóa đơn",
        "SHDon" to "Số hóa đơn",
        "NLap" to "Ngày lập",
        "DVTTe" to "Đơn vị tiền tệ",
        "HTTToan" to "Hình thức thanh toán",
        "Ten" to "Tên đơn vị / Hàng hóa",
        "MST" to "Mã số thuế",
        "DChi" to "Địa chỉ",
        "SDThoai" to "Điện thoại",
        "DCTDTu" to "Email",
        "STKNHang" to "Số tài khoản",
        "TNHang" to "Ngân hàng",
        "HVTNMHang" to "Người mua hàng",
        "THHDVu" to "Tên hàng hóa, dịch vụ",
        "DVTinh" to "Đơn vị tính",
        "SLuong" to "Số lượng",
        "DGia" to "Đơn giá",
        "ThTien" to "Thành tiền",
        "TSuat" to "Thuế suất",
        "TgTCThue" to "Tổng tiền chưa thuế",
        "TgTThue" to "Tổng tiền thuế",
        "TgTTTBSo" to "Tổng tiền thanh toán",
        "TgTTTBChu" to "Tổng tiền bằng chữ",
        "TTChung" to "Thông tin chung",
        "NDHDon" to "Nội dung hóa đơn",
        "NBan" to "Bên bán",
        "NMua" to "Bên mua",
        "DSHHDVu" to "Danh sách hàng hóa, dịch vụ",
        "TToan" to "Tổng hợp thanh toán",
        "HSoThueDTu" to "Hồ sơ thuế điện tử",
        "maTKhai" to "Mã tờ khai",
        "tenTKhai" to "Tên tờ khai",
        "kyKKhai" to "Kỳ kê khai",
        "tenNNT" to "Tên người nộp thuế",
        "mst" to "Mã số thuế"
    )

    fun isProbablyReadableText(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val sampleLen = minOf(bytes.size, 4096)
        // UTF-16 BOM
        if (sampleLen >= 2 && ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) ||
                (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))
        ) {
            return true
        }
        var printable = 0
        for (i in 0 until sampleLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b == 9 || b == 10 || b == 13 || b >= 32) printable++
        }
        return printable.toFloat() / sampleLen.toFloat() >= 0.88f
    }

    fun detectTextFormatFromMagic(bytes: ByteArray): DocFormat? {
        if (bytes.isEmpty()) return null
        val text = decodeTextBytes(bytes.copyOf(minOf(bytes.size, 2048))).trimStart()
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("<!doctype html") || lower.startsWith("<html") -> DocFormat.HTML
            lower.startsWith("<svg") || (lower.startsWith("<?xml") && lower.contains("<svg")) -> DocFormat.SVG
            lower.startsWith("<?xml") && lower.contains("<fictionbook") -> DocFormat.EPUB
            lower.startsWith("<?xml") -> DocFormat.XML
            lower.startsWith("begin:vcalendar") || lower.startsWith("begin:vcard") -> DocFormat.CODE
            (lower.startsWith("from:") || lower.startsWith("received:") || lower.startsWith("mime-version:")) &&
                (lower.contains("content-type:") || lower.contains("subject:")) -> {
                if (lower.contains("multipart/related") && lower.contains("text/html")) DocFormat.HTML
                else DocFormat.EMAIL
            }
            (text.startsWith("{") && text.contains("\"") && text.contains(":")) ||
                (text.startsWith("[") && text.contains("{")) -> DocFormat.JSON
            else -> null
        }
    }

    fun parseXml(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.StructuredTextDocument {
        val bytes = readLimited(input)
        val rawText = decodeTextBytes(bytes).trim()
        val dom = runCatching { parseDomAllowDoctype(rawText.toByteArray(Charsets.UTF_8)) }.getOrNull()
        val rows = ArrayList<StructuredFieldRow>()
        val pretty = StringBuilder()

        if (dom?.documentElement != null) {
            val root = dom.documentElement
            extractXmlTree(root, depth = 0, rows = rows, pretty = pretty)
        } else {
            pretty.append(rawText)
            rawText.lines().take(MAX_CODE_LINES).forEachIndexed { idx, line ->
                if (line.isNotBlank()) rows.add(StructuredFieldRow("Dòng ${idx + 1}", line.trim(), depth = 0))
            }
        }

        val (summaryTitle, summaryBadges) = buildXmlSmartSummary(dom)
        val plainLines = buildPlainLinesFromRows(rows, rawText)
        return ParsedDocument.StructuredTextDocument(
            title = title,
            format = DocFormat.XML,
            sizeBytes = sizeBytes,
            extensionLabel = "XML",
            summaryTitle = summaryTitle,
            summaryBadges = summaryBadges,
            rows = rows,
            prettySource = pretty.toString().ifBlank { rawText },
            plainTextLines = plainLines,
            supportsDualView = true
        )
    }

    fun parseJson(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.StructuredTextDocument {
        val bytes = readLimited(input)
        val rawText = decodeTextBytes(bytes).trim()
        val rows = ArrayList<StructuredFieldRow>()
        var prettySource = rawText
        var summaryBadges = emptyList<Pair<String, String>>()

        runCatching {
            val tok = JSONTokener(rawText).nextValue()
            when (tok) {
                is JSONObject -> {
                    prettySource = tok.toString(2)
                    summaryBadges = listOf("Loại" to "JSON Object", "Trường gốc" to "${tok.length()}")
                    extractJsonObjectRows(tok, depth = 0, rows = rows)
                }
                is JSONArray -> {
                    prettySource = tok.toString(2)
                    summaryBadges = listOf("Loại" to "JSON Array", "Phần tử" to "${tok.length()}")
                    extractJsonArrayRows(tok, depth = 0, labelPrefix = "", rows = rows)
                }
            }
        }.onFailure {
            rawText.lines().take(MAX_CODE_LINES).forEachIndexed { idx, line ->
                if (line.isNotBlank()) rows.add(StructuredFieldRow("${idx + 1}", line.trim(), 0))
            }
        }

        return ParsedDocument.StructuredTextDocument(
            title = title,
            format = DocFormat.JSON,
            sizeBytes = sizeBytes,
            extensionLabel = "JSON",
            summaryTitle = if (rows.isNotEmpty()) "Dữ liệu JSON" else null,
            summaryBadges = summaryBadges,
            rows = rows,
            prettySource = prettySource,
            plainTextLines = buildPlainLinesFromRows(rows, prettySource),
            supportsDualView = rows.isNotEmpty()
        )
    }

    fun parseCodeOrUtility(
        input: InputStream,
        title: String,
        format: DocFormat,
        extension: String,
        sizeBytes: Long
    ): ParsedDocument.StructuredTextDocument {
        val bytes = readLimited(input)
        val rawText = decodeTextBytes(bytes)
        val lines = rawText.lines().take(MAX_CODE_LINES)
        val extLower = extension.lowercase(Locale.ROOT)
        val rows = ArrayList<StructuredFieldRow>()
        var summaryTitle: String? = null
        val summaryBadges = ArrayList<Pair<String, String>>()
        var supportsDual = false

        when (extLower) {
            "ics" -> {
                supportsDual = true
                summaryTitle = "Lịch hẹn iCalendar (.ics)"
                var eventIdx = 0
                for (line in lines) {
                    val t = line.trim()
                    if (t.equals("BEGIN:VEVENT", ignoreCase = true)) {
                        eventIdx++
                        rows.add(StructuredFieldRow("Sự kiện #$eventIdx", "", depth = 0, isSection = true))
                    } else if (t.contains(':')) {
                        val rawKey = t.substringBefore(':').substringBefore(';').uppercase(Locale.ROOT)
                        val v = t.substringAfter(':').replace("\\n", " ").replace("\\,", ",")
                        val label = when (rawKey) {
                            "SUMMARY" -> "Tiêu đề"
                            "DTSTART" -> "Bắt đầu"
                            "DTEND" -> "Kết thúc"
                            "LOCATION" -> "Địa điểm"
                            "DESCRIPTION" -> "Nội dung"
                            "ORGANIZER" -> "Người tổ chức"
                            else -> null
                        }
                        if (label != null && v.isNotBlank()) {
                            rows.add(StructuredFieldRow(label, v, depth = 1))
                        }
                    }
                }
                if (eventIdx > 0) summaryBadges.add("Sự kiện" to "$eventIdx")
            }
            "vcf" -> {
                supportsDual = true
                summaryTitle = "Danh bạ vCard (.vcf)"
                var cardIdx = 0
                for (line in lines) {
                    val t = line.trim()
                    if (t.equals("BEGIN:VCARD", ignoreCase = true)) {
                        cardIdx++
                        rows.add(StructuredFieldRow("Liên hệ #$cardIdx", "", depth = 0, isSection = true))
                    } else if (t.contains(':')) {
                        val rawKey = t.substringBefore(':').substringBefore(';').uppercase(Locale.ROOT)
                        val v = t.substringAfter(':').replace(';', ' ').trim()
                        val label = when (rawKey) {
                            "FN" -> "Họ tên"
                            "TEL" -> "Điện thoại"
                            "EMAIL" -> "Email"
                            "ORG" -> "Đơn vị"
                            "TITLE" -> "Chức danh"
                            "ADR" -> "Địa chỉ"
                            "NOTE" -> "Ghi chú"
                            else -> null
                        }
                        if (label != null && v.isNotBlank()) {
                            rows.add(StructuredFieldRow(label, v, depth = 1))
                        }
                    }
                }
                if (cardIdx > 0) summaryBadges.add("Liên hệ" to "$cardIdx")
            }
            "srt", "vtt" -> {
                supportsDual = true
                summaryTitle = "Phụ đề ${extLower.uppercase(Locale.ROOT)}"
                var currentTime = ""
                val textBuf = ArrayList<String>()
                fun flushCue() {
                    if (currentTime.isNotBlank() && textBuf.isNotEmpty()) {
                        rows.add(StructuredFieldRow(currentTime, textBuf.joinToString(" "), depth = 0))
                    }
                    currentTime = ""
                    textBuf.clear()
                }
                for (line in lines) {
                    val t = line.trim()
                    when {
                        t.isEmpty() -> flushCue()
                        t == "WEBVTT" || t.all { it.isDigit() } -> Unit
                        t.contains("-->") -> currentTime = t
                        currentTime.isNotBlank() -> textBuf.add(t.replace(Regex("<[^>]+>"), ""))
                    }
                }
                flushCue()
                summaryBadges.add("Câu phụ đề" to "${rows.size}")
            }
            "yaml", "yml", "ini", "conf", "cfg", "properties", "toml", "env" -> {
                supportsDual = true
                summaryTitle = "Cấu hình ${extLower.uppercase(Locale.ROOT)}"
                for (line in lines) {
                    if (rows.size >= MAX_STRUCTURED_ROWS) break
                    val t = line.trim()
                    if (t.isEmpty() || t.startsWith("#") || t.startsWith(";")) continue
                    if (t.startsWith("[") && t.endsWith("]")) {
                        rows.add(StructuredFieldRow(t.removeSurrounding("[", "]"), "", depth = 0, isSection = true))
                    } else if (t.contains('=') || t.contains(':')) {
                        val sep = if (t.contains('=') && (!t.contains(':') || t.indexOf('=') < t.indexOf(':'))) '=' else ':'
                        val k = t.substringBefore(sep).trim()
                        val v = t.substringAfter(sep).trim()
                        val indentDepth = (line.takeWhile { it == ' ' }.length / 2).coerceIn(0, 4)
                        if (k.isNotEmpty()) {
                            rows.add(StructuredFieldRow(k, v, depth = indentDepth, isSection = v.isEmpty()))
                        }
                    }
                }
                if (rows.isEmpty()) supportsDual = false
            }
        }

        return ParsedDocument.StructuredTextDocument(
            title = title,
            format = format,
            sizeBytes = sizeBytes,
            extensionLabel = extLower.ifBlank { format.badge }.uppercase(Locale.ROOT),
            summaryTitle = summaryTitle,
            summaryBadges = summaryBadges,
            rows = rows,
            prettySource = lines.joinToString("\n"),
            plainTextLines = if (rows.isNotEmpty()) buildPlainLinesFromRows(rows, lines.joinToString("\n")) else lines,
            supportsDualView = supportsDual
        )
    }

    fun parseHtmlOrMhtml(
        input: InputStream,
        title: String,
        extension: String,
        sizeBytes: Long
    ): ParsedDocument.WebHtmlDocument {
        val bytes = readLimited(input)
        val raw = decodeTextBytes(bytes)
        val lowerExt = extension.lowercase(Locale.ROOT)
        if (lowerExt == "mhtml" || lowerExt == "mht" || raw.contains("MIME-Version:", ignoreCase = true) && raw.contains("multipart/related", ignoreCase = true)) {
            val parsedMime = parseMimePackage(raw)
            val safeBody = sanitizeHtmlBody(parsedMime.htmlBody.ifBlank { "<pre>${escapeHtmlText(parsedMime.plainBody)}</pre>" })
            val resolvedHtml = rewriteMediaRefs(safeBody, parsedMime.media)
            return ParsedDocument.WebHtmlDocument(
                title = title,
                format = DocFormat.HTML,
                sizeBytes = sizeBytes,
                htmlBody = resolvedHtml,
                media = parsedMime.media,
                plainTextLines = extractPlainLinesFromHtml(resolvedHtml),
                headers = parsedMime.headers
            )
        }
        val safeHtml = sanitizeHtmlBody(raw)
        return ParsedDocument.WebHtmlDocument(
            title = title,
            format = DocFormat.HTML,
            sizeBytes = sizeBytes,
            htmlBody = safeHtml,
            media = emptyMap(),
            plainTextLines = extractPlainLinesFromHtml(safeHtml)
        )
    }

    fun parseEml(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.WebHtmlDocument {
        val bytes = readLimited(input)
        val raw = decodeTextBytes(bytes)
        val pkg = parseMimePackage(raw)
        val bodyHtml = if (pkg.htmlBody.isNotBlank()) {
            rewriteMediaRefs(sanitizeHtmlBody(pkg.htmlBody), pkg.media)
        } else {
            val plain = pkg.plainBody.ifBlank { raw }
            "<div style=\"white-space:pre-wrap;line-height:1.6\">${escapeHtmlText(plain)}</div>"
        }
        val plainLines = pkg.headers.map { "${it.first}: ${it.second}" } + extractPlainLinesFromHtml(bodyHtml)
        return ParsedDocument.WebHtmlDocument(
            title = pkg.subject ?: title,
            format = DocFormat.EMAIL,
            sizeBytes = sizeBytes,
            htmlBody = bodyHtml,
            media = pkg.media,
            plainTextLines = plainLines,
            headers = pkg.headers
        )
    }

    fun parseEpub(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.EpubDocument {
        val entries = XmlHelper.unzipEntries(input)
        val normalizedMap = entries.mapKeys { it.key.lowercase(Locale.ROOT) }

        val containerBytes = normalizedMap["meta-inf/container.xml"]
            ?: throw IllegalStateException("Invalid EPUB: missing container.xml")
        val containerDom = parseDomAllowDoctype(containerBytes)
        val rootFiles = containerDom.getElementsByTagName("rootfile")
        val opfPathRaw = if (rootFiles.length > 0) {
            (rootFiles.item(0) as? Element)?.getAttribute("full-path").orEmpty()
        } else ""
        val opfKey = opfPathRaw.replace('\\', '/').trimStart('/')
        val opfBytes = entries[opfKey] ?: normalizedMap[opfKey.lowercase(Locale.ROOT)]
            ?: entries.entries.firstOrNull { it.key.endsWith(".opf", ignoreCase = true) }?.value
            ?: throw IllegalStateException("Invalid EPUB: missing OPF")
        val opfFolder = opfKey.substringBeforeLast('/', "")
        val opfDom = parseDomAllowDoctype(opfBytes)

        var bookTitle = title
        var author = ""
        val titleNodes = opfDom.getElementsByTagNameNS("*", "title")
        if (titleNodes.length > 0) {
            titleNodes.item(0).textContent?.trim()?.takeIf { it.isNotEmpty() }?.let { bookTitle = it }
        } else {
            val fallbackTitle = opfDom.getElementsByTagName("dc:title")
            if (fallbackTitle.length > 0) {
                fallbackTitle.item(0).textContent?.trim()?.takeIf { it.isNotEmpty() }?.let { bookTitle = it }
            }
        }
        val creatorNodes = opfDom.getElementsByTagNameNS("*", "creator")
        if (creatorNodes.length > 0) {
            author = creatorNodes.item(0).textContent?.trim().orEmpty()
        }

        val manifestHrefById = LinkedHashMap<String, String>()
        val manifestTypeById = LinkedHashMap<String, String>()
        val items = opfDom.getElementsByTagName("item")
        var ncxId: String? = null
        var navHref: String? = null
        val media = LinkedHashMap<String, ByteArray>()

        for (i in 0 until items.length) {
            val el = items.item(i) as? Element ?: continue
            val id = el.getAttribute("id")
            val href = el.getAttribute("href")
            val mediaType = el.getAttribute("media-type")
            val props = el.getAttribute("properties")
            val resolvedPath = XmlHelper.resolveZipTarget(opfFolder, href)
            if (id.isNotBlank() && href.isNotBlank()) {
                manifestHrefById[id] = resolvedPath
                manifestTypeById[id] = mediaType
            }
            if (mediaType.equals("application/x-dtbncx+xml", ignoreCase = true) || href.endsWith(".ncx", ignoreCase = true)) {
                ncxId = id
            }
            if (props.contains("nav", ignoreCase = true)) {
                navHref = resolvedPath
            }
            if (mediaType.startsWith("image/", ignoreCase = true)) {
                val imgBytes = entries[resolvedPath] ?: normalizedMap[resolvedPath.lowercase(Locale.ROOT)]
                if (imgBytes != null) {
                    media[resolvedPath] = imgBytes
                }
            }
        }

        val ncxTitlesByPath = LinkedHashMap<String, String>()
        val ncxPath = ncxId?.let { manifestHrefById[it] }
        val ncxBytes = ncxPath?.let { entries[it] ?: normalizedMap[it.lowercase(Locale.ROOT)] }
        if (ncxBytes != null) {
            runCatching {
                val ncxDom = parseDomAllowDoctype(ncxBytes)
                val ncxFolder = ncxPath.substringBeforeLast('/', "")
                val navPoints = ncxDom.getElementsByTagName("navPoint")
                for (i in 0 until navPoints.length) {
                    val np = navPoints.item(i) as? Element ?: continue
                    val label = np.getElementsByTagName("text").let {
                        if (it.length > 0) it.item(0).textContent?.trim().orEmpty() else ""
                    }
                    val src = np.getElementsByTagName("content").let {
                        if (it.length > 0) (it.item(0) as? Element)?.getAttribute("src").orEmpty() else ""
                    }
                    val cleanSrc = XmlHelper.resolveZipTarget(ncxFolder, src.substringBefore('#'))
                    if (label.isNotBlank() && cleanSrc.isNotBlank() && !ncxTitlesByPath.containsKey(cleanSrc)) {
                        ncxTitlesByPath[cleanSrc] = label
                    }
                }
            }
        }
        if (ncxTitlesByPath.isEmpty() && navHref != null) {
            val navBytes = entries[navHref] ?: normalizedMap[navHref.lowercase(Locale.ROOT)]
            if (navBytes != null) {
                runCatching {
                    val navDom = parseDomAllowDoctype(navBytes)
                    val navFolder = navHref.substringBeforeLast('/', "")
                    val anchors = navDom.getElementsByTagName("a")
                    for (i in 0 until anchors.length) {
                        val a = anchors.item(i) as? Element ?: continue
                        val label = a.textContent?.trim().orEmpty()
                        val href = a.getAttribute("href").substringBefore('#')
                        val resolved = XmlHelper.resolveZipTarget(navFolder, href)
                        if (label.isNotBlank() && resolved.isNotBlank() && !ncxTitlesByPath.containsKey(resolved)) {
                            ncxTitlesByPath[resolved] = label
                        }
                    }
                }
            }
        }

        val itemRefs = opfDom.getElementsByTagName("itemref")
        val chapters = ArrayList<EpubChapter>()
        for (i in 0 until itemRefs.length) {
            val ref = itemRefs.item(i) as? Element ?: continue
            val idref = ref.getAttribute("idref")
            val chapterPath = manifestHrefById[idref] ?: continue
            val rawBytes = entries[chapterPath] ?: normalizedMap[chapterPath.lowercase(Locale.ROOT)] ?: continue
            val rawHtml = decodeTextBytes(rawBytes)
            val chapterFolder = chapterPath.substringBeforeLast('/', "")
            val sanitized = sanitizeHtmlBody(extractBodyInnerHtml(rawHtml))
            val resolvedBody = rewriteRelativeEpubImages(sanitized, chapterFolder, media)
            val plain = extractPlainLinesFromHtml(resolvedBody).joinToString("\n")
            if (plain.isBlank() && !resolvedBody.contains("<img", ignoreCase = true)) continue

            val headingFallback = Regex("<h[1-3][^>]*>(.*?)</h[1-3]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(resolvedBody)?.groupValues?.getOrNull(1)
                ?.replace(Regex("<[^>]+>"), "")?.trim()?.takeIf { it.isNotBlank() }
            val chapterTitle = ncxTitlesByPath[chapterPath]
                ?: headingFallback
                ?: "Chương ${chapters.size + 1}"

            chapters.add(EpubChapter(title = chapterTitle, htmlBody = resolvedBody, plainText = plain))
        }

        if (chapters.isEmpty()) {
            throw IllegalStateException("EPUB contains no readable chapters")
        }

        return ParsedDocument.EpubDocument(
            title = bookTitle,
            sizeBytes = sizeBytes,
            author = author,
            chapters = chapters,
            media = media
        )
    }

    private fun parseDomAllowDoctype(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { isXIncludeAware = false }
            runCatching { isExpandEntityReferences = false }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun extractXmlTree(
        el: Element,
        depth: Int,
        rows: MutableList<StructuredFieldRow>,
        pretty: StringBuilder
    ) {
        val indent = "  ".repeat(depth)
        val tagName = el.tagName
        val attrs = el.attributes
        val attrParts = ArrayList<String>()
        for (i in 0 until attrs.length) {
            val a = attrs.item(i)
            if (!a.nodeName.startsWith("xmlns")) {
                attrParts.add("${a.nodeName}=\"${a.nodeValue}\"")
            }
        }
        val attrInline = if (attrParts.isNotEmpty()) " " + attrParts.joinToString(" ") else ""

        val childEls = ArrayList<Element>()
        val directText = StringBuilder()
        val children = el.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            when (child.nodeType) {
                Node.ELEMENT_NODE -> childEls.add(child as Element)
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                    val t = child.textContent?.trim().orEmpty()
                    if (t.isNotEmpty()) {
                        if (directText.isNotEmpty()) directText.append(' ')
                        directText.append(t)
                    }
                }
            }
        }

        val friendlyLabel = VN_INVOICE_KEY_LABELS[tagName.substringAfter(':')] ?: tagName
        if (childEls.isEmpty()) {
            val valStr = directText.toString()
            if (pretty.length < 350_000) {
                if (valStr.isEmpty()) {
                    pretty.append("$indent<$tagName$attrInline/>\n")
                } else {
                    pretty.append("$indent<$tagName$attrInline>${escapeHtmlEntitiesMinimal(valStr)}</$tagName>\n")
                }
            }
            if (rows.size < MAX_STRUCTURED_ROWS && (valStr.isNotEmpty() || attrParts.isNotEmpty())) {
                val combinedVal = if (valStr.isNotEmpty()) valStr else attrParts.joinToString(" · ")
                rows.add(StructuredFieldRow(friendlyLabel, combinedVal, depth = depth.coerceAtMost(5), isSection = false))
            }
        } else {
            if (pretty.length < 350_000) {
                pretty.append("$indent<$tagName$attrInline>\n")
            }
            if (rows.size < MAX_STRUCTURED_ROWS && depth > 0) {
                rows.add(
                    StructuredFieldRow(
                        key = friendlyLabel,
                        value = attrParts.joinToString(" · "),
                        depth = depth.coerceAtMost(5),
                        isSection = true
                    )
                )
            }
            for (c in childEls) {
                extractXmlTree(c, depth + 1, rows, pretty)
            }
            if (pretty.length < 350_000) {
                pretty.append("$indent</$tagName>\n")
            }
        }
    }

    private fun buildXmlSmartSummary(dom: Document?): Pair<String?, List<Pair<String, String>>> {
        if (dom?.documentElement == null) return null to emptyList()
        val rootName = dom.documentElement.tagName.substringAfter(':')
        val badges = ArrayList<Pair<String, String>>()

        fun firstTagValue(name: String): String? {
            val nl = dom.getElementsByTagName(name)
            if (nl.length > 0) {
                val v = nl.item(0).textContent?.trim()
                if (!v.isNullOrBlank()) return v
            }
            return null
        }

        if (rootName.equals("HDon", ignoreCase = true) || firstTagValue("SHDon") != null) {
            firstTagValue("SHDon")?.let { badges.add("Số HĐ" to it) }
            firstTagValue("KHHDon")?.let { badges.add("Ký hiệu" to it) }
            firstTagValue("NLap")?.let { badges.add("Ngày lập" to it) }
            firstTagValue("TgTTTBSo")?.let { badges.add("Tổng thanh toán" to it) }
            return "Hóa đơn điện tử (XML)" to badges
        }
        if (rootName.equals("HSoThueDTu", ignoreCase = true) || firstTagValue("tenTKhai") != null) {
            firstTagValue("tenTKhai")?.let { badges.add("Tờ khai" to it) }
            firstTagValue("kyKKhai")?.let { badges.add("Kỳ" to it) }
            firstTagValue("mst")?.let { badges.add("MST" to it) }
            return "Hồ sơ thuế điện tử (XML)" to badges
        }
        badges.add("Thẻ gốc" to "<$rootName>")
        return "Tệp cấu trúc XML" to badges
    }

    private fun extractJsonObjectRows(
        obj: JSONObject,
        depth: Int,
        rows: MutableList<StructuredFieldRow>
    ) {
        val keys = obj.keys()
        while (keys.hasNext() && rows.size < MAX_STRUCTURED_ROWS) {
            val k = keys.next()
            val v = obj.opt(k)
            when (v) {
                is JSONObject -> {
                    rows.add(StructuredFieldRow(k, "{${v.length()}}", depth.coerceAtMost(5), isSection = true))
                    extractJsonObjectRows(v, depth + 1, rows)
                }
                is JSONArray -> {
                    rows.add(StructuredFieldRow(k, "[${v.length()}]", depth.coerceAtMost(5), isSection = true))
                    extractJsonArrayRows(v, depth + 1, k, rows)
                }
                else -> {
                    rows.add(StructuredFieldRow(k, v?.toString() ?: "null", depth.coerceAtMost(5), isSection = false))
                }
            }
        }
    }

    private fun extractJsonArrayRows(
        arr: JSONArray,
        depth: Int,
        labelPrefix: String,
        rows: MutableList<StructuredFieldRow>
    ) {
        for (i in 0 until arr.length()) {
            if (rows.size >= MAX_STRUCTURED_ROWS) break
            val item = arr.opt(i)
            val keyLabel = if (labelPrefix.isBlank()) "[$i]" else "#${i + 1}"
            when (item) {
                is JSONObject -> {
                    rows.add(StructuredFieldRow(keyLabel, "", depth.coerceAtMost(5), isSection = true))
                    extractJsonObjectRows(item, depth + 1, rows)
                }
                is JSONArray -> {
                    rows.add(StructuredFieldRow(keyLabel, "[${item.length()}]", depth.coerceAtMost(5), isSection = true))
                    extractJsonArrayRows(item, depth + 1, keyLabel, rows)
                }
                else -> rows.add(StructuredFieldRow(keyLabel, item?.toString() ?: "null", depth.coerceAtMost(5)))
            }
        }
    }

    private data class MimePackageResult(
        val headers: List<Pair<String, String>>,
        val subject: String?,
        val htmlBody: String,
        val plainBody: String,
        val media: Map<String, ByteArray>
    )

    private fun parseMimePackage(raw: String): MimePackageResult {
        val normalized = raw.replace("\r\n", "\n")
        val splitIdx = normalized.indexOf("\n\n")
        val headerBlock = if (splitIdx > 0) normalized.substring(0, splitIdx) else ""
        val bodyBlock = if (splitIdx > 0) normalized.substring(splitIdx + 2) else normalized
        val headersMap = parseMimeHeaders(headerBlock)

        val headersOut = ArrayList<Pair<String, String>>()
        val subject = headersMap["subject"]?.let { decodeRfc2047(it) }
        headersMap["from"]?.let { headersOut.add("Từ" to decodeRfc2047(it)) }
        headersMap["to"]?.let { headersOut.add("Đến" to decodeRfc2047(it)) }
        headersMap["date"]?.let { headersOut.add("Ngày" to it.trim()) }
        subject?.let { headersOut.add("Chủ đề" to it) }

        val media = LinkedHashMap<String, ByteArray>()
        var htmlPart = ""
        var plainPart = ""

        fun handlePart(partHeadersRaw: String, partBody: String) {
            val ph = parseMimeHeaders(partHeadersRaw)
            val cType = ph["content-type"].orEmpty().lowercase(Locale.ROOT)
            val encoding = ph["content-transfer-encoding"].orEmpty().trim().lowercase(Locale.ROOT)
            val boundaryMatch = Regex("boundary=\"?([^\";\\s]+)\"?").find(cType)
            if (cType.contains("multipart/") && boundaryMatch != null) {
                val boundary = boundaryMatch.groupValues[1]
                val segments = partBody.split("--$boundary")
                for (seg in segments) {
                    val trimmed = seg.trimStart('\n', '\r')
                    if (trimmed.isBlank() || trimmed.startsWith("--")) continue
                    val pSplit = trimmed.indexOf("\n\n")
                    if (pSplit > 0) {
                        handlePart(trimmed.substring(0, pSplit), trimmed.substring(pSplit + 2))
                    }
                }
                return
            }

            val charset = Regex("charset=\"?([^\";\\s]+)\"?").find(cType)?.groupValues?.getOrNull(1) ?: "UTF-8"
            val decodedBytes = decodeTransferEncoding(partBody, encoding)
            when {
                cType.contains("text/html") && htmlPart.isBlank() -> {
                    htmlPart = runCatching { String(decodedBytes, Charset.forName(charset)) }
                        .getOrElse { String(decodedBytes, Charsets.UTF_8) }
                }
                cType.contains("text/plain") && plainPart.isBlank() -> {
                    plainPart = runCatching { String(decodedBytes, Charset.forName(charset)) }
                        .getOrElse { String(decodedBytes, Charsets.UTF_8) }
                }
                cType.startsWith("image/") -> {
                    val cid = ph["content-id"]?.trim('<', '>', ' ').orEmpty()
                    val loc = ph["content-location"]?.trim().orEmpty()
                    if (cid.isNotBlank()) media["cid:$cid"] = decodedBytes
                    if (loc.isNotBlank()) media[loc] = decodedBytes
                }
            }
        }

        handlePart(headerBlock, bodyBlock)
        return MimePackageResult(headersOut, subject, htmlPart, plainPart, media)
    }

    private fun parseMimeHeaders(headerBlock: String): Map<String, String> {
        val unfolded = headerBlock.replace(Regex("\n[ \t]+"), " ")
        val map = LinkedHashMap<String, String>()
        for (line in unfolded.lines()) {
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase(Locale.ROOT)
                val value = line.substring(idx + 1).trim()
                map[key] = value
            }
        }
        return map
    }

    private fun decodeTransferEncoding(body: String, encoding: String): ByteArray {
        return when (encoding) {
            "base64" -> {
                val clean = body.replace(Regex("\\s+"), "")
                runCatching { Base64.getDecoder().decode(clean) }.getOrElse { body.toByteArray(Charsets.UTF_8) }
            }
            "quoted-printable" -> decodeQuotedPrintable(body)
            else -> body.toByteArray(Charsets.UTF_8)
        }
    }

    private fun decodeQuotedPrintable(input: String): ByteArray {
        val cleaned = input.replace("=\n", "")
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < cleaned.length) {
            val c = cleaned[i]
            if (c == '=' && i + 2 < cleaned.length) {
                val hex = cleaned.substring(i + 1, i + 3)
                val byteVal = hex.toIntOrNull(16)
                if (byteVal != null) {
                    out.write(byteVal)
                    i += 3
                    continue
                }
            }
            out.write(c.code)
            i++
        }
        return out.toByteArray()
    }

    internal fun decodeRfc2047(value: String): String {
        val regex = Regex("=\\?([^?]+)\\?([BbQq])\\?([^?]+)\\?=")
        return regex.replace(value.replace(Regex("\\?=\\s+=\\?"), "?==?")) { match ->
            val charsetName = match.groupValues[1]
            val mode = match.groupValues[2].uppercase(Locale.ROOT)
            val payload = match.groupValues[3]
            val bytes = if (mode == "B") {
                runCatching { Base64.getDecoder().decode(payload) }.getOrNull()
            } else {
                decodeQuotedPrintable(payload.replace('_', ' '))
            }
            if (bytes != null) {
                runCatching { String(bytes, Charset.forName(charsetName)) }.getOrElse { match.value }
            } else {
                match.value
            }
        }
    }

    private fun sanitizeHtmlBody(rawHtml: String): String {
        return rawHtml
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("\\son\\w+\\s*=\\s*\"[^\"]*\"", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\son\\w+\\s*=\\s*'[^']*'", RegexOption.IGNORE_CASE), "")
    }

    private fun extractBodyInnerHtml(html: String): String {
        val match = Regex("<body[^>]*>(.*?)</body>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
        return match?.groupValues?.getOrNull(1) ?: html
    }

    private fun rewriteMediaRefs(html: String, media: Map<String, ByteArray>): String {
        if (media.isEmpty()) return html
        var out = html
        for (key in media.keys) {
            val encoded = URLEncoder.encode(key, "UTF-8")
            out = out.replace(key, "https://offline.docconnect.local/media/$encoded")
        }
        return out
    }

    private fun rewriteRelativeEpubImages(
        html: String,
        chapterFolder: String,
        media: Map<String, ByteArray>
    ): String {
        if (media.isEmpty()) return html
        val imgRegex = Regex("(src|xlink:href)\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
        return imgRegex.replace(html) { m ->
            val attr = m.groupValues[1]
            val rawTarget = m.groupValues[2]
            if (rawTarget.startsWith("http://") || rawTarget.startsWith("https://") || rawTarget.startsWith("data:")) {
                m.value
            } else {
                val resolved = XmlHelper.resolveZipTarget(chapterFolder, rawTarget)
                val keyMatch = media.keys.firstOrNull { it.equals(resolved, ignoreCase = true) }
                    ?: media.keys.firstOrNull { it.endsWith("/${rawTarget.substringAfterLast('/')}", ignoreCase = true) }
                if (keyMatch != null) {
                    val encoded = URLEncoder.encode(keyMatch, "UTF-8")
                    "$attr=\"https://offline.docconnect.local/media/$encoded\""
                } else {
                    m.value
                }
            }
        }
    }

    private fun extractPlainLinesFromHtml(html: String): List<String> {
        val stripped = html
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<(br|p|div|li|tr|h[1-6])[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
        return stripped.lines().map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotEmpty() }
    }

    private fun buildPlainLinesFromRows(rows: List<StructuredFieldRow>, fallback: String): List<String> {
        if (rows.isEmpty()) return fallback.lines().filter { it.isNotBlank() }.take(MAX_CODE_LINES)
        return rows.map { row ->
            if (row.value.isBlank()) row.key else "${row.key}: ${row.value}"
        }
    }

    private fun decodeTextBytes(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun readLimited(input: InputStream): ByteArray {
        val buf = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            val allowed = minOf(n, MAX_READ_BYTES - total)
            if (allowed <= 0) break
            out.write(buf, 0, allowed)
            total += allowed
        }
        return out.toByteArray()
    }

    private fun escapeHtmlEntitiesMinimal(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun escapeHtmlText(s: String): String =
        escapeHtmlEntitiesMinimal(s).replace("\"", "&quot;")

    fun parseZipArchive(
        input: InputStream,
        sourceFilePath: String,
        title: String,
        sizeBytes: Long
    ): ParsedDocument.ZipArchiveDocument {
        val entries = ArrayList<ZipArchiveEntryItem>()
        val sourceFile = File(sourceFilePath)
        if (sourceFilePath.isNotBlank() && sourceFile.exists()) {
            runCatching {
                ZipFile(sourceFile).use { zf ->
                    val enumEntries = zf.entries()
                    while (enumEntries.hasMoreElements() && entries.size < 2000) {
                        val ze = enumEntries.nextElement()
                        if (ze.isDirectory) continue
                        val name = ze.name.trimStart('/')
                        if (shouldSkipArchiveMetaPath(name)) continue
                        val fileName = name.substringAfterLast('/')
                        val fmt = TextNormalizeUtils.detectFormat(fileName, null)
                        entries.add(
                            ZipArchiveEntryItem(
                                entryPath = ze.name,
                                displayName = fileName.ifBlank { ze.name },
                                sizeBytes = ze.size.coerceAtLeast(0L),
                                format = fmt,
                                isSupported = fmt != DocFormat.UNKNOWN
                            )
                        )
                    }
                }
            }
        }
        if (entries.isEmpty()) {
            ZipInputStream(input).use { zis ->
                while (entries.size < 2000) {
                    val ze = zis.nextEntry ?: break
                    if (!ze.isDirectory) {
                        val name = ze.name.trimStart('/')
                        if (!shouldSkipArchiveMetaPath(name)) {
                            val fileName = name.substringAfterLast('/')
                            val fmt = TextNormalizeUtils.detectFormat(fileName, null)
                            entries.add(
                                ZipArchiveEntryItem(
                                    entryPath = ze.name,
                                    displayName = fileName.ifBlank { ze.name },
                                    sizeBytes = ze.size.coerceAtLeast(0L),
                                    format = fmt,
                                    isSupported = fmt != DocFormat.UNKNOWN
                                )
                            )
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        val sorted = entries.sortedWith(
            compareByDescending<ZipArchiveEntryItem> { it.isSupported }
                .thenBy { it.entryPath.lowercase(Locale.ROOT) }
        )
        return ParsedDocument.ZipArchiveDocument(
            title = title,
            sizeBytes = sizeBytes,
            sourceFilePath = sourceFilePath,
            entries = sorted
        )
    }

    fun extractZipEntryToTempFile(zipFile: File, entryPath: String, outDir: File): File? {
        if (!zipFile.exists()) return null
        outDir.mkdirs()
        val canonicalOut = outDir.canonicalPath + File.separator
        return runCatching {
            ZipFile(zipFile).use { zf ->
                val ze = zf.getEntry(entryPath) ?: return@use null
                if (ze.isDirectory || ze.size > 32L * 1024L * 1024L) return@use null
                val rawName = entryPath.substringAfterLast('/').ifBlank { "entry.bin" }
                val safeName = rawName.replace(Regex("[^A-Za-z0-9._\\-\\p{L} ]"), "_")
                val target = File(outDir, "${System.currentTimeMillis()}_$safeName")
                if (!target.canonicalPath.startsWith(canonicalOut)) return@use null
                zf.getInputStream(ze).use { inp ->
                    FileOutputStream(target).use { out ->
                        val buf = ByteArray(8192)
                        var copied = 0L
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            copied += n
                            if (copied > 32L * 1024L * 1024L) {
                                return@use null
                            }
                            out.write(buf, 0, n)
                        }
                    }
                }
                target.takeIf { it.exists() && it.length() > 0L }
            }
        }.getOrNull()
    }

    private fun shouldSkipArchiveMetaPath(path: String): Boolean {
        if (path.isBlank()) return true
        val lower = path.lowercase(Locale.ROOT)
        return lower.startsWith("__macosx/") || lower.endsWith("/.ds_store") || lower == ".ds_store"
    }

    fun parseXps(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.WebHtmlDocument {
        val zipEntries = XmlHelper.unzipEntries(input, maxTotalBytes = 18L * 1024L * 1024L)
        val media = LinkedHashMap<String, ByteArray>()
        val pageEntries = ArrayList<Pair<String, ByteArray>>()
        zipEntries.forEach { (name, bytes) ->
            val lower = name.lowercase(Locale.ROOT)
            when {
                lower.endsWith(".fpage") -> pageEntries.add(name to bytes)
                lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                    lower.endsWith(".gif") || lower.endsWith(".webp") -> {
                    media[name.trimStart('/')] = bytes
                }
            }
        }
        pageEntries.sortWith { a, b -> naturalCompare(a.first, b.first) }

        val sb = StringBuilder(8192)
        val plainLines = ArrayList<String>()
        if (pageEntries.isEmpty()) {
            sb.append("<p>Không tìm thấy nội dung trang FixedPage trong tệp XPS.</p>")
        } else {
            pageEntries.take(80).forEachIndexed { idx, (_, fpageBytes) ->
                val dom = runCatching { parseDomAllowDoctype(fpageBytes) }.getOrNull()
                sb.append("<div style=\"background:#fff;border:1px solid #cbd5e1;border-radius:10px;padding:16px 18px;margin-bottom:14px;color:#0f172a;\">")
                sb.append("<div style=\"font-size:11px;font-weight:700;color:#64748b;margin-bottom:8px;border-bottom:1px solid #e2e8f0;padding-bottom:4px;\">Trang ${idx + 1} / ${pageEntries.size}</div>")
                if (dom != null) {
                    data class GlyphRun(val y: Double, val x: Double, val text: String)
                    val runs = ArrayList<GlyphRun>()
                    val glyphNodes = dom.getElementsByTagName("*")
                    val pageImages = ArrayList<String>()
                    for (i in 0 until glyphNodes.length) {
                        val el = glyphNodes.item(i) as? Element ?: continue
                        val local = el.localName ?: el.tagName.substringAfter(':')
                        if (local == "Glyphs") {
                            val str = el.getAttribute("UnicodeString").trim()
                            if (str.isNotEmpty()) {
                                val y = el.getAttribute("OriginY").toDoubleOrNull() ?: 0.0
                                val x = el.getAttribute("OriginX").toDoubleOrNull() ?: 0.0
                                runs.add(GlyphRun(y, x, str))
                            }
                        } else if (local == "ImageBrush") {
                            val src = el.getAttribute("ImageSource").trim().trimStart('/')
                            if (src.isNotEmpty() && src !in pageImages) {
                                media.keys.firstOrNull { it.equals(src, ignoreCase = true) }?.let { pageImages.add(it) }
                            }
                        }
                    }
                    runs.sortWith(compareBy<GlyphRun> { kotlin.math.round(it.y / 5.0) }.thenBy { it.x })
                    val groupedLines = ArrayList<String>()
                    var lastY = Double.NaN
                    val lineBuf = StringBuilder()
                    for (run in runs) {
                        if (!lastY.isNaN() && kotlin.math.abs(run.y - lastY) > 5.5) {
                            val lineText = lineBuf.toString().trim()
                            if (lineText.isNotEmpty()) groupedLines.add(lineText)
                            lineBuf.clear()
                        }
                        if (lineBuf.isNotEmpty()) lineBuf.append(' ')
                        lineBuf.append(run.text)
                        lastY = run.y
                    }
                    if (lineBuf.isNotEmpty()) {
                        val tail = lineBuf.toString().trim()
                        if (tail.isNotEmpty()) groupedLines.add(tail)
                    }
                    groupedLines.forEach { l ->
                        plainLines.add(l)
                        sb.append("<p style=\"margin:3px 0;line-height:1.45;\">${escapeHtmlText(l)}</p>")
                    }
                    pageImages.forEach { key ->
                        val encoded = URLEncoder.encode(key, "UTF-8")
                        sb.append("<img src=\"https://offline.docconnect.local/media/$encoded\" style=\"margin:8px auto;\"/>")
                    }
                }
                sb.append("</div>")
            }
        }
        return ParsedDocument.WebHtmlDocument(
            title = title,
            format = DocFormat.XPS,
            sizeBytes = sizeBytes,
            htmlBody = sb.toString(),
            media = media,
            plainTextLines = plainLines.take(5000)
        )
    }

    fun parseOdp(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.PresentationDocument {
        val zipEntries = XmlHelper.unzipEntries(input, maxTotalBytes = 16L * 1024L * 1024L)
        val media = LinkedHashMap<String, ByteArray>()
        zipEntries.forEach { (name, bytes) ->
            val lower = name.lowercase(Locale.ROOT)
            if (lower.startsWith("pictures/") &&
                (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") || lower.endsWith(".gif"))
            ) {
                media[name] = bytes
            }
        }
        val contentBytes = zipEntries["content.xml"] ?: ByteArray(0)
        val slides = ArrayList<PresentationSlide>()
        val dom = if (contentBytes.isNotEmpty()) runCatching { parseDomAllowDoctype(contentBytes) }.getOrNull() else null
        if (dom != null) {
            val allNodes = dom.getElementsByTagName("*")
            var slideNum = 0
            for (i in 0 until allNodes.length) {
                val el = allNodes.item(i) as? Element ?: continue
                val local = el.localName ?: el.tagName.substringAfter(':')
                if (local == "page" && el.tagName.contains("draw", ignoreCase = true)) {
                    slideNum++
                    val drawName = el.getAttribute("draw:name").trim()
                    val bodyParas = ArrayList<PresentationParagraph>()
                    val slideImages = ArrayList<String>()
                    val tables = ArrayList<List<List<String>>>()
                    val notes = StringBuilder()

                    val descendants = el.getElementsByTagName("*")
                    for (j in 0 until descendants.length) {
                        val sub = descendants.item(j) as? Element ?: continue
                        val subLocal = sub.localName ?: sub.tagName.substringAfter(':')
                        val parentLocal = (sub.parentNode as? Element)?.let { it.localName ?: it.tagName.substringAfter(':') }.orEmpty()
                        when {
                            (subLocal == "p" || subLocal == "h") && parentLocal != "table-cell" -> {
                                val text = sub.textContent?.trim().orEmpty()
                                if (text.isNotEmpty()) {
                                    // Check if inside presentation:notes
                                    var isInNotes = false
                                    var pNode: Node? = sub.parentNode
                                    while (pNode is Element) {
                                        val pName = pNode.localName ?: pNode.tagName.substringAfter(':')
                                        if (pName == "notes") {
                                            isInNotes = true
                                            break
                                        }
                                        pNode = pNode.parentNode
                                    }
                                    if (isInNotes) {
                                        notes.append(text).append('\n')
                                    } else {
                                        bodyParas.add(
                                            PresentationParagraph(
                                                text = text,
                                                fontSizePt = if (subLocal == "h" || bodyParas.isEmpty()) 18f else 13.5f,
                                                runs = listOf(SlideTextRun(text = text, bold = subLocal == "h" || bodyParas.isEmpty()))
                                            )
                                        )
                                    }
                                }
                            }
                            subLocal == "image" -> {
                                val href = sub.getAttribute("xlink:href").trim().trimStart('/')
                                if (href.isNotEmpty() && media.containsKey(href) && href !in slideImages) {
                                    slideImages.add(href)
                                }
                            }
                            subLocal == "table" -> {
                                val rowsOut = ArrayList<List<String>>()
                                val trList = sub.getElementsByTagName("*")
                                for (k in 0 until trList.length) {
                                    val trEl = trList.item(k) as? Element ?: continue
                                    val trLocal = trEl.localName ?: trEl.tagName.substringAfter(':')
                                    if (trLocal == "table-row") {
                                        val cellsOut = ArrayList<String>()
                                        var cellChild = trEl.firstChild
                                        while (cellChild != null) {
                                            if (cellChild is Element) {
                                                val cLocal = cellChild.localName ?: cellChild.tagName.substringAfter(':')
                                                if (cLocal == "table-cell") {
                                                    cellsOut.add(cellChild.textContent?.trim().orEmpty())
                                                }
                                            }
                                            cellChild = cellChild.nextSibling
                                        }
                                        if (cellsOut.isNotEmpty()) rowsOut.add(cellsOut)
                                    }
                                }
                                if (rowsOut.isNotEmpty()) tables.add(rowsOut)
                            }
                        }
                    }

                    val titleLine = bodyParas.firstOrNull()?.text ?: drawName.ifBlank { "Slide $slideNum" }
                    val remainingBody = if (bodyParas.size > 1) bodyParas.drop(1) else emptyList()
                    slides.add(
                        PresentationSlide(
                            number = slideNum,
                            title = titleLine,
                            body = remainingBody,
                            tables = tables,
                            imageKeys = slideImages,
                            speakerNotes = notes.toString().trim()
                        )
                    )
                }
            }
        }
        return ParsedDocument.PresentationDocument(
            title = title,
            sizeBytes = sizeBytes,
            slides = slides,
            media = media
        )
    }

    fun parseMsg(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.WebHtmlDocument {
        val bytes = readLimited(input)
        // Decode readable UTF-16LE & ASCII segments from Outlook OLE2 .msg streams
        val utf16Runs = extractUtf16Strings(bytes)
        val rawUtf8Text = String(bytes, Charsets.UTF_8)

        // Check if UTF-8 HTML body exists inside MAPI PR_HTML stream
        val htmlMatch = Regex("<html[\\s\\S]{10,400000}?</html>", RegexOption.IGNORE_CASE).find(rawUtf8Text)
        val headers = ArrayList<Pair<String, String>>()
        val cleaned = utf16Runs
            .map { it.trim() }
            .filter { s ->
                s.length >= 2 &&
                    !s.startsWith("__substg", ignoreCase = true) &&
                    !s.startsWith("__properties", ignoreCase = true) &&
                    !s.startsWith("__nameid", ignoreCase = true) &&
                    !s.startsWith("__attach", ignoreCase = true) &&
                    !s.startsWith("__recip", ignoreCase = true) &&
                    !s.equals("Root Entry", ignoreCase = true) &&
                    !s.startsWith("IPM.Note", ignoreCase = true)
            }
            .distinct()

        val emailRegex = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
        val emailHits = cleaned.flatMap { emailRegex.findAll(it).map { m -> m.value } }.distinct().take(4)
        if (emailHits.isNotEmpty()) {
            headers.add("Liên hệ" to emailHits.joinToString(", "))
        }
        val subjectGuess = cleaned.firstOrNull { s ->
            s.length in 5..140 && !s.contains('@') && !s.startsWith("http", ignoreCase = true) && s.contains(' ')
        }
        if (subjectGuess != null) {
            headers.add("Chủ đề" to subjectGuess)
        }

        val bodyHtml = if (htmlMatch != null) {
            sanitizeHtmlBody(htmlMatch.value)
        } else {
            val bodyLines = cleaned.take(400)
            buildString {
                append("<div style=\"white-space:pre-wrap;line-height:1.58;\">")
                bodyLines.forEach { line ->
                    append("<p style=\"margin:5px 0;\">${escapeHtmlText(line)}</p>")
                }
                append("</div>")
            }
        }
        val plain = headers.map { "${it.first}: ${it.second}" } +
            (if (htmlMatch != null) extractPlainLinesFromHtml(bodyHtml) else cleaned.take(400))

        return ParsedDocument.WebHtmlDocument(
            title = subjectGuess ?: title,
            format = DocFormat.EMAIL,
            sizeBytes = sizeBytes,
            htmlBody = bodyHtml,
            plainTextLines = plain,
            headers = headers
        )
    }

    fun parseSvg(
        input: InputStream,
        title: String,
        extension: String,
        sizeBytes: Long
    ): ParsedDocument.WebHtmlDocument {
        val rawBytes = readLimited(input)
        val xmlBytes = if (extension.equals("svgz", ignoreCase = true) ||
            (rawBytes.size >= 2 && rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte())
        ) {
            runCatching {
                GZIPInputStream(ByteArrayInputStream(rawBytes)).use { gz -> readLimited(gz) }
            }.getOrDefault(rawBytes)
        } else {
            rawBytes
        }
        val svgText = decodeTextBytes(xmlBytes)
        val safeSvg = sanitizeHtmlBody(svgText)
        val svgBody = """
            <div style="display:flex;justify-content:center;align-items:center;padding:12px;overflow:auto;">
              $safeSvg
            </div>
        """.trimIndent()
        val labels = extractPlainLinesFromHtml(safeSvg).ifEmpty { listOf(title) }
        return ParsedDocument.WebHtmlDocument(
            title = title,
            format = DocFormat.SVG,
            sizeBytes = sizeBytes,
            htmlBody = svgBody,
            plainTextLines = labels
        )
    }

    fun parseFb2(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.EpubDocument {
        val bytes = readLimited(input)
        val dom = runCatching { parseDomAllowDoctype(bytes) }.getOrNull()
        val media = LinkedHashMap<String, ByteArray>()
        var bookTitle = title
        var author = ""
        val chapters = ArrayList<EpubChapter>()

        if (dom != null) {
            val titleNodes = dom.getElementsByTagName("*")
            for (i in 0 until titleNodes.length) {
                val el = titleNodes.item(i) as? Element ?: continue
                val local = el.localName ?: el.tagName.substringAfter(':')
                when (local) {
                    "book-title" -> if (bookTitle == title && !el.textContent.isNullOrBlank()) {
                        bookTitle = el.textContent.trim()
                    }
                    "author" -> if (author.isBlank()) {
                        val fn = el.getElementsByTagName("first-name").item(0)?.textContent?.trim().orEmpty()
                        val ln = el.getElementsByTagName("last-name").item(0)?.textContent?.trim().orEmpty()
                        val combined = listOf(fn, ln).filter { it.isNotBlank() }.joinToString(" ")
                        if (combined.isNotBlank()) author = combined
                    }
                    "binary" -> {
                        val id = el.getAttribute("id").trim()
                        if (id.isNotBlank()) {
                            runCatching {
                                val cleanedB64 = el.textContent.orEmpty().replace(Regex("\\s+"), "")
                                Base64.getDecoder().decode(cleanedB64)
                            }.getOrNull()?.let { imgBytes ->
                                if (imgBytes.isNotEmpty() && media.size < 200) media[id] = imgBytes
                            }
                        }
                    }
                }
            }

            fun renderFb2Node(node: Element, outHtml: StringBuilder, outPlain: StringBuilder) {
                var child = node.firstChild
                while (child != null) {
                    if (child is Element) {
                        val local = child.localName ?: child.tagName.substringAfter(':')
                        when (local) {
                            "title", "subtitle" -> {
                                val t = child.textContent?.trim().orEmpty()
                                if (t.isNotEmpty()) {
                                    outHtml.append("<h2>${escapeHtmlText(t)}</h2>")
                                    outPlain.appendLine(t)
                                }
                            }
                            "p", "v" -> {
                                val t = child.textContent?.trim().orEmpty()
                                if (t.isNotEmpty()) {
                                    outHtml.append("<p>${escapeHtmlText(t)}</p>")
                                    outPlain.appendLine(t)
                                }
                            }
                            "cite", "epigraph" -> {
                                outHtml.append("<blockquote style=\"border-left:3px solid #94a3b8;padding-left:10px;opacity:0.88;\">")
                                renderFb2Node(child, outHtml, outPlain)
                                outHtml.append("</blockquote>")
                            }
                            "image" -> {
                                val href = (child.getAttribute("l:href").ifBlank { child.getAttribute("xlink:href") }).trimStart('#')
                                if (href.isNotBlank() && media.containsKey(href)) {
                                    val enc = URLEncoder.encode(href, "UTF-8")
                                    outHtml.append("<img src=\"https://offline.docconnect.local/media/$enc\"/>")
                                }
                            }
                            "section" -> renderFb2Node(child, outHtml, outPlain)
                            else -> {
                                val t = child.textContent?.trim().orEmpty()
                                if (t.isNotEmpty()) {
                                    outHtml.append("<p>${escapeHtmlText(t)}</p>")
                                    outPlain.appendLine(t)
                                }
                            }
                        }
                    }
                    child = child.nextSibling
                }
            }

            val bodyEl = dom.getElementsByTagName("body").item(0) as? Element
            if (bodyEl != null) {
                var chIdx = 0
                var child = bodyEl.firstChild
                val topSections = ArrayList<Element>()
                while (child != null) {
                    if (child is Element && (child.localName ?: child.tagName.substringAfter(':')) == "section") {
                        topSections.add(child)
                    }
                    child = child.nextSibling
                }
                if (topSections.isNotEmpty()) {
                    for (sec in topSections) {
                        chIdx++
                        val secTitle = sec.getElementsByTagName("title").item(0)?.textContent?.trim()?.replace(Regex("\\s+"), " ")
                            ?.takeIf { it.isNotBlank() } ?: "Chương $chIdx"
                        val htmlOut = StringBuilder()
                        val plainOut = StringBuilder()
                        renderFb2Node(sec, htmlOut, plainOut)
                        if (htmlOut.isNotEmpty()) {
                            chapters.add(EpubChapter(secTitle, htmlOut.toString(), plainOut.toString().trim()))
                        }
                    }
                } else {
                    val htmlOut = StringBuilder()
                    val plainOut = StringBuilder()
                    renderFb2Node(bodyEl, htmlOut, plainOut)
                    if (htmlOut.isNotEmpty()) {
                        chapters.add(EpubChapter(bookTitle, htmlOut.toString(), plainOut.toString().trim()))
                    }
                }
            }
        }
        return ParsedDocument.EpubDocument(
            title = bookTitle,
            sizeBytes = sizeBytes,
            author = author,
            chapters = chapters.ifEmpty { listOf(EpubChapter(bookTitle, "<p>Không có nội dung hiển thị.</p>", "")) },
            media = media
        )
    }

    fun parseCbz(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.EpubDocument {
        val rawMap = XmlHelper.unzipEntries(input, maxTotalBytes = 28L * 1024L * 1024L)
        val imageKeys = rawMap.keys
            .filter { k ->
                val lower = k.lowercase(Locale.ROOT)
                !lower.startsWith("__macosx/") &&
                    (lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                        lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif"))
            }
            .sortedWith { a, b -> naturalCompare(a, b) }

        val media = LinkedHashMap<String, ByteArray>()
        imageKeys.forEach { k -> rawMap[k]?.let { media[k] = it } }

        val pageSize = 10
        val chapters = ArrayList<EpubChapter>()
        imageKeys.chunked(pageSize).forEachIndexed { batchIdx, chunk ->
            val startNum = batchIdx * pageSize + 1
            val endNum = startNum + chunk.size - 1
            val chTitle = if (imageKeys.size <= pageSize) title else "Trang $startNum–$endNum"
            val html = buildString {
                chunk.forEach { key ->
                    val encoded = URLEncoder.encode(key, "UTF-8")
                    append("<img src=\"https://offline.docconnect.local/media/$encoded\" style=\"width:100%;height:auto;margin:6px auto;border-radius:4px;\"/>")
                }
            }
            chapters.add(EpubChapter(chTitle, html, "$chTitle (${chunk.size} ảnh)"))
        }
        return ParsedDocument.EpubDocument(
            title = title,
            sizeBytes = sizeBytes,
            author = "CBZ · ${imageKeys.size} trang",
            chapters = chapters.ifEmpty { listOf(EpubChapter(title, "<p>Tệp CBZ không chứa ảnh.</p>", "")) },
            media = media
        )
    }

    fun parseNdjson(input: InputStream, title: String, sizeBytes: Long): ParsedDocument.StructuredTextDocument {
        val bytes = readLimited(input)
        val raw = decodeTextBytes(bytes)
        val rows = ArrayList<StructuredFieldRow>()
        val prettySb = StringBuilder()
        var recCount = 0
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            recCount++
            if (recCount > 400) break
            val parsed = runCatching { JSONTokener(trimmed).nextValue() }.getOrNull()
            rows.add(StructuredFieldRow("Dòng #$recCount", "", 0, isSection = true))
            when (parsed) {
                is JSONObject -> {
                    prettySb.appendLine(parsed.toString(2))
                    extractJsonObjectRows(parsed, 1, rows)
                }
                is JSONArray -> {
                    prettySb.appendLine(parsed.toString(2))
                    extractJsonArrayRows(parsed, 1, "Dòng #$recCount", rows)
                }
                else -> {
                    prettySb.appendLine(trimmed)
                    rows.add(StructuredFieldRow("Giá trị", trimmed, 1))
                }
            }
        }
        val pretty = prettySb.toString().ifBlank { raw }
        return ParsedDocument.StructuredTextDocument(
            title = title,
            format = DocFormat.JSON,
            sizeBytes = sizeBytes,
            extensionLabel = "NDJSON",
            summaryTitle = "Nhật ký JSON theo dòng ($recCount bản ghi)",
            summaryBadges = listOf("Định dạng" to "NDJSON", "Số dòng" to "$recCount"),
            rows = rows.take(MAX_STRUCTURED_ROWS),
            prettySource = pretty,
            plainTextLines = buildPlainLinesFromRows(rows, pretty),
            supportsDualView = true
        )
    }

    private fun extractUtf16Strings(bytes: ByteArray): List<String> {
        val result = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val code = (bytes[i].toInt() and 0xFF) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
            val ch = code.toChar()
            if (ch == '\n' || ch == '\r' || ch == '\t' || ch == ' ' || Character.isLetterOrDigit(ch) ||
                ch in ".,:;!?@#%&*()[]{}+=-_/\\'\""
            ) {
                sb.append(ch)
            } else {
                if (sb.length >= 3) result.add(sb.toString())
                sb.clear()
            }
            i += 2
        }
        if (sb.length >= 3) result.add(sb.toString())
        return result
    }

    private fun naturalCompare(a: String, b: String): Int {
        val regex = Regex("(\\d+|\\D+)")
        val partsA = regex.findAll(a.lowercase(Locale.ROOT)).map { it.value }.toList()
        val partsB = regex.findAll(b.lowercase(Locale.ROOT)).map { it.value }.toList()
        val len = minOf(partsA.size, partsB.size)
        for (i in 0 until len) {
            val pa = partsA[i]
            val pb = partsB[i]
            val na = pa.toLongOrNull()
            val nb = pb.toLongOrNull()
            val cmp = if (na != null && nb != null) na.compareTo(nb) else pa.compareTo(pb)
            if (cmp != 0) return cmp
        }
        return partsA.size.compareTo(partsB.size)
    }
}
