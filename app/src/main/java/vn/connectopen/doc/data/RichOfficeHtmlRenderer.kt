package vn.connectopen.doc.data

import java.util.Base64
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% offline Rich HTML/CSS renderer for Word (.docx), Excel (.xlsx/.csv), and PowerPoint (.pptx).
 * Preserves A4 paper layout, text colors, highlights, indents, merged table cells, column widths,
 * spreadsheet color fills, and true 16:9/4:3 slide canvas element positioning.
 */
object RichOfficeHtmlRenderer {

    fun renderWordHtml(
        doc: ParsedDocument.WordDocument,
        a4PageMode: Boolean,
        darkCanvas: Boolean,
        sepiaCanvas: Boolean,
        fontSizeSp: Float,
        searchQuery: String
    ): String {
        val deskBg = when {
            darkCanvas -> "#0B0F19"
            sepiaCanvas -> "#EDE3D2"
            else -> "#E3EAF4"
        }
        val paperBg = when {
            darkCanvas -> "#131926"
            sepiaCanvas -> "#FBF6EC"
            else -> "#FFFFFF"
        }
        val fgColor = when {
            darkCanvas -> "#E5ECF6"
            sepiaCanvas -> "#3B2F23"
            else -> "#1E293B"
        }
        val borderColor = if (darkCanvas) "#334155" else "#94A3B8"
        val thBg = if (darkCanvas) "#1E3A5F" else "#DBEAFE"
        val thFg = if (darkCanvas) "#DBEAFE" else "#1E3A8A"
        val basePt = fontSizeSp.coerceIn(11f, 32f)

        val sb = StringBuilder(8192)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes"/>
            <style>
              * { box-sizing: border-box; }
              html, body {
                margin: 0; padding: 0;
                background: $deskBg; color: $fgColor;
                font-family: ${if (a4PageMode) "'Georgia', 'Times New Roman', serif" else "-apple-system, 'Roboto', sans-serif"};
                font-size: ${basePt}px; line-height: 1.56;
                -webkit-text-size-adjust: 100%;
              }
              .desk {
                padding: ${if (a4PageMode) "14px 10px 44px" else "14px 16px 44px"};
                display: flex; justify-content: center;
              }
              .paper {
                width: 100%;
                max-width: ${if (a4PageMode) "794px" else "760px"};
                background: $paperBg;
                ${if (a4PageMode) "padding: 28px 24px; border-radius: 6px; box-shadow: 0 8px 24px rgba(15,23,42,0.16), 0 1px 4px rgba(15,23,42,0.08);" else "padding: 16px 14px; border-radius: 12px;"}
                word-wrap: break-word; overflow-wrap: anywhere;
              }
              p { margin: 0 0 0.55em 0; }
              h1 { font-family: -apple-system, 'Roboto', sans-serif; font-size: 1.45em; font-weight: 800; color: ${if (darkCanvas) "#93C5FD" else "#1E3A8A"}; margin: 0.7em 0 0.35em; line-height: 1.28; }
              h2 { font-family: -apple-system, 'Roboto', sans-serif; font-size: 1.22em; font-weight: 800; color: ${if (darkCanvas) "#60A5FA" else "#004BE5"}; margin: 0.65em 0 0.3em; line-height: 1.32; }
              h3 { font-family: -apple-system, 'Roboto', sans-serif; font-size: 1.08em; font-weight: 700; margin: 0.55em 0 0.25em; }
              .tbl-wrap { width: 100%; overflow-x: auto; margin: 12px 0; }
              table { width: 100%; border-collapse: collapse; font-family: -apple-system, 'Roboto', sans-serif; font-size: 0.88em; }
              th, td { border: 1px solid $borderColor; padding: 7px 8px; vertical-align: top; }
              th { background: $thBg; color: $thFg; font-weight: 700; }
              img { max-width: 100%; height: auto; display: block; margin: 10px auto; border-radius: 4px; }
              mark { background: #FACC15; color: #111827; padding: 0 2px; border-radius: 2px; font-weight: 700; }
            </style></head><body><div class="desk"><div class="paper">
            """.trimIndent()
        )

        val needle = searchQuery.trim()
        doc.blocks.forEachIndexed { idx, block ->
            when (block) {
                is WordBlock.Paragraph -> {
                    val tag = when (block.headingLevel) {
                        1 -> "h1"
                        2 -> "h2"
                        3 -> "h3"
                        else -> "p"
                    }
                    val styles = ArrayList<String>()
                    when (block.align) {
                        WordAlign.CENTER -> styles.add("text-align:center")
                        WordAlign.END -> styles.add("text-align:right")
                        WordAlign.JUSTIFY -> styles.add("text-align:justify")
                        WordAlign.START -> Unit
                    }
                    val padLeft = block.indentStartPt + if (block.isListItem) 14f else 0f
                    if (padLeft > 0.5f) styles.add("padding-left:${padLeft.roundToInt()}px")
                    if (block.firstLineIndentPt > 0.5f && !block.isListItem) {
                        styles.add("text-indent:${block.firstLineIndentPt.roundToInt()}px")
                    }
                    if (!darkCanvas && !block.shadingHex.isNullOrBlank()) {
                        styles.add("background:${block.shadingHex};padding:6px 8px;border-radius:4px")
                    }
                    val styleAttr = if (styles.isNotEmpty()) " style=\"${styles.joinToString(";")}\"" else ""
                    sb.append("<$tag id=\"b$idx\"$styleAttr>")
                    if (block.listBullet.isNotEmpty()) {
                        sb.append(escapeHtml(block.listBullet))
                    }
                    for (run in block.runs) {
                        val rStyles = ArrayList<String>()
                        if (run.bold && block.headingLevel == 0) rStyles.add("font-weight:700")
                        if (run.italic) rStyles.add("font-style:italic")
                        val decors = ArrayList<String>()
                        if (run.underline) decors.add("underline")
                        if (run.strike) decors.add("line-through")
                        if (decors.isNotEmpty()) rStyles.add("text-decoration:${decors.joinToString(" ")}")
                        if (!darkCanvas && !run.colorHex.isNullOrBlank()) {
                            rStyles.add("color:${run.colorHex}")
                        }
                        if (!run.highlightHex.isNullOrBlank()) {
                            rStyles.add("background:${run.highlightHex};color:#0F172A;padding:0 2px;border-radius:2px")
                        }
                        if (a4PageMode && run.fontSizePt != null && block.headingLevel == 0) {
                            val scaled = (run.fontSizePt * (basePt / 13.5f)).coerceIn(10f, 44f)
                            rStyles.add("font-size:${scaled.roundToInt()}px")
                        }
                        val htmlText = highlightHtml(run.text, needle).replace("\n", "<br/>")
                        if (rStyles.isNotEmpty()) {
                            sb.append("<span style=\"${rStyles.joinToString(";")}\">$htmlText</span>")
                        } else {
                            sb.append(htmlText)
                        }
                    }
                    sb.append("</$tag>")
                }
                is WordBlock.Table -> {
                    sb.append("<div class=\"tbl-wrap\"><table>")
                    if (block.richRows.isNotEmpty()) {
                        block.richRows.forEachIndexed { rIdx, row ->
                            sb.append("<tr>")
                            for (cell in row) {
                                val cellTag = if (rIdx == 0) "th" else "td"
                                val attrs = StringBuilder()
                                if (cell.colSpan > 1) attrs.append(" colspan=\"${cell.colSpan}\"")
                                if (cell.rowSpan > 1) attrs.append(" rowspan=\"${cell.rowSpan}\"")
                                val cStyles = ArrayList<String>()
                                if (!darkCanvas && !cell.fillHex.isNullOrBlank()) cStyles.add("background:${cell.fillHex}")
                                if (!darkCanvas && !cell.textColorHex.isNullOrBlank()) cStyles.add("color:${cell.textColorHex}")
                                if (cell.bold) cStyles.add("font-weight:700")
                                when (cell.align) {
                                    WordAlign.CENTER -> cStyles.add("text-align:center")
                                    WordAlign.END -> cStyles.add("text-align:right")
                                    WordAlign.JUSTIFY -> cStyles.add("text-align:justify")
                                    WordAlign.START -> Unit
                                }
                                if (cStyles.isNotEmpty()) attrs.append(" style=\"${cStyles.joinToString(";")}\"")
                                val txt = highlightHtml(cell.text, needle).replace("\n", "<br/>")
                                sb.append("<$cellTag$attrs>$txt</$cellTag>")
                            }
                            sb.append("</tr>")
                        }
                    } else {
                        block.rows.forEachIndexed { rIdx, row ->
                            sb.append("<tr>")
                            val cellTag = if (rIdx == 0) "th" else "td"
                            for (cell in row) {
                                sb.append("<$cellTag>${highlightHtml(cell, needle).replace("\n", "<br/>")}</$cellTag>")
                            }
                            sb.append("</tr>")
                        }
                    }
                    sb.append("</table></div>")
                }
                is WordBlock.Image -> {
                    val bytes = doc.media[block.mediaKey]
                    if (bytes != null && bytes.size <= 3 * 1024 * 1024) {
                        val mime = guessImageMime(block.mediaKey)
                        val b64 = Base64.getEncoder().encodeToString(bytes)
                        sb.append("<img src=\"data:$mime;base64,$b64\" alt=\"\"/>")
                    }
                }
            }
        }
        sb.append("</div></div></body></html>")
        return sb.toString()
    }

    fun renderSpreadsheetHtml(
        sheet: SpreadsheetSheet,
        darkCanvas: Boolean,
        freezeHeader: Boolean,
        searchQuery: String
    ): String {
        val bg = if (darkCanvas) "#0B0F19" else "#FFFFFF"
        val fg = if (darkCanvas) "#E5ECF6" else "#0F172A"
        val headerBg = if (darkCanvas) "#162033" else "#F1F5F9"
        val headerFg = if (darkCanvas) "#94A3B8" else "#475569"
        val border = if (darkCanvas) "#293548" else "#CBD5E1"
        val zebraBg = if (darkCanvas) "#111827" else "#F8FAFC"
        val firstRowBg = if (darkCanvas) "#0F2B6B" else "#D1FAE5"
        val firstRowFg = if (darkCanvas) "#DBEAFE" else "#065F46"

        val maxCols = sheet.maxColumns.coerceAtLeast(1)
        val mergeByAnchor = HashMap<Long, SpreadsheetMerge>()
        val coveredCells = HashSet<Long>()
        for (m in sheet.merges) {
            mergeByAnchor[SpreadsheetSheet.cellKey(m.startRow, m.startCol)] = m
            for (r in m.startRow..m.endRow) {
                for (c in m.startCol..m.endCol) {
                    if (r != m.startRow || c != m.startCol) {
                        coveredCells.add(SpreadsheetSheet.cellKey(r, c))
                    }
                }
            }
        }

        // Compute smart column widths in px from explicit Excel col widths or content sampling
        val colPx = IntArray(maxCols) { c ->
            val explicit = sheet.colWidthsChars.getOrNull(c) ?: 0f
            if (explicit > 1f) {
                (explicit * 8.5f).roundToInt().coerceIn(58, 320)
            } else {
                var maxLen = 4
                val sampleLimit = minOf(sheet.rows.size, 45)
                for (r in 0 until sampleLimit) {
                    val len = sheet.rows[r].getOrNull(c)?.length ?: 0
                    if (len > maxLen) maxLen = len
                }
                (maxLen * 8 + 24).coerceIn(68, 260)
            }
        }

        val sb = StringBuilder(16384)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes"/>
            <style>
              * { box-sizing: border-box; }
              html, body {
                margin: 0; padding: 0;
                background: $bg; color: $fg;
                font-family: -apple-system, 'Roboto', sans-serif;
                font-size: 13px;
              }
              table { border-collapse: separate; border-spacing: 0; table-layout: fixed; }
              th, td {
                border-right: 1px solid $border;
                border-bottom: 1px solid $border;
                padding: 7px 8px;
                overflow: hidden;
                text-overflow: ellipsis;
                white-space: nowrap;
                vertical-align: middle;
              }
              thead th {
                position: sticky; top: 0; z-index: 3;
                background: $headerBg; color: $headerFg;
                font-weight: 800; font-size: 11.5px; text-align: center;
              }
              .rn {
                position: sticky; left: 0; z-index: 2;
                background: $headerBg; color: $headerFg;
                font-weight: 700; font-size: 11.5px; text-align: center;
                width: 42px;
              }
              thead .rn { z-index: 4; }
              ${if (freezeHeader) "tbody tr.r0 td:not(.rn) { position: sticky; top: 30px; z-index: 2; }" else ""}
              .zebra td:not(.rn) { background: $zebraBg; }
              .num { text-align: right; font-variant-numeric: tabular-nums; }
              .neg { color: ${if (darkCanvas) "#F87171" else "#DC2626"}; font-weight: 700; }
              .hit { background: rgba(250, 204, 21, 0.42) !important; font-weight: 800; color: #111827 !important; }
              td.sel { outline: 2px solid #059669; outline-offset: -2px; }
            </style>
            <script>
              let lastSel = null;
              function pickCell(td, ref, val) {
                if (lastSel) lastSel.classList.remove('sel');
                td.classList.add('sel');
                lastSel = td;
                if (window.DocBridge && window.DocBridge.onCellSelected) {
                  window.DocBridge.onCellSelected(ref, val);
                }
              }
            </script>
            </head><body><table><colgroup><col style="width:42px"/>
            """.trimIndent()
        )
        for (w in colPx) {
            sb.append("<col style=\"width:${w}px\"/>")
        }
        sb.append("</colgroup><thead><tr><th class=\"rn\">#</th>")
        for (c in 0 until maxCols) {
            sb.append("<th>${TextNormalizeUtils.columnIndexToName(c)}</th>")
        }
        sb.append("</tr></thead><tbody>")

        val needle = searchQuery.trim()
        val renderLimit = minOf(sheet.rows.size, 800)
        for (r in 0 until renderLimit) {
            val row = sheet.rows[r]
            val trClass = when {
                r == 0 -> "r0"
                r % 2 == 1 -> "zebra"
                else -> ""
            }
            sb.append("<tr${if (trClass.isNotEmpty()) " class=\"$trClass\"" else ""}><td class=\"rn\">${r + 1}</td>")
            for (c in 0 until maxCols) {
                val key = SpreadsheetSheet.cellKey(r, c)
                if (key in coveredCells) continue

                val value = row.getOrElse(c) { "" }
                val merge = mergeByAnchor[key]
                val style = sheet.cellStyles[key]
                val colSpan = merge?.let { it.endCol - it.startCol + 1 } ?: 1
                val rowSpan = merge?.let { it.endRow - it.startRow + 1 } ?: 1

                val classes = ArrayList<String>()
                if (style?.isNumber == true) classes.add("num")
                if (style?.isNumber == true && value.startsWith("-")) classes.add("neg")
                if (needle.isNotEmpty() && value.contains(needle, ignoreCase = true)) classes.add("hit")

                val inline = ArrayList<String>()
                if (r == 0 && style?.fillHex == null) {
                    inline.add("background:$firstRowBg;color:$firstRowFg;font-weight:800")
                } else {
                    if (!darkCanvas && !style?.fillHex.isNullOrBlank()) {
                        inline.add("background:${style!!.fillHex}")
                    }
                    if (!darkCanvas && !style?.textColorHex.isNullOrBlank()) {
                        inline.add("color:${style!!.textColorHex}")
                    }
                    if (style?.bold == true) inline.add("font-weight:700")
                    if (style?.italic == true) inline.add("font-style:italic")
                }
                if (style != null && style.align != "left") {
                    inline.add("text-align:${style.align}")
                }
                val ref = "${TextNormalizeUtils.columnIndexToName(c)}${r + 1}"
                val jsVal = escapeJsString(value)

                sb.append("<td")
                if (colSpan > 1) sb.append(" colspan=\"$colSpan\"")
                if (rowSpan > 1) sb.append(" rowspan=\"$rowSpan\"")
                if (classes.isNotEmpty()) sb.append(" class=\"${classes.joinToString(" ")}\"")
                if (inline.isNotEmpty()) sb.append(" style=\"${inline.joinToString(";")}\"")
                sb.append(" onclick=\"pickCell(this,'$ref','$jsVal')\">")
                sb.append(escapeHtml(value))
                sb.append("</td>")
            }
            sb.append("</tr>")
        }
        sb.append("</tbody></table></body></html>")
        return sb.toString()
    }

    fun renderSlideHtml(
        slide: PresentationSlide,
        media: Map<String, ByteArray>,
        darkStage: Boolean
    ): String {
        val stageBg = if (darkStage) "#090D16" else "#E3EAF4"
        val slideBg = slide.backgroundHex ?: "#FFFFFF"
        val darkSlideBg = isDarkHex(slideBg)
        val defaultFg = if (darkSlideBg) "#F8FAFC" else "#0F172A"
        val aspectW = 960
        val aspectH = (aspectW / slide.aspectRatio.coerceIn(1.2f, 2.2f)).roundToInt()

        val sb = StringBuilder(4096)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes"/>
            <style>
              * { box-sizing: border-box; margin: 0; padding: 0; }
              html, body {
                width: 100%; height: 100%;
                background: $stageBg;
                display: flex; align-items: center; justify-content: center;
                padding: 12px;
                font-family: -apple-system, 'Roboto', sans-serif;
              }
              .slide {
                width: 100%;
                max-width: ${aspectW}px;
                aspect-ratio: $aspectW / $aspectH;
                background: $slideBg;
                color: $defaultFg;
                border-radius: 10px;
                position: relative;
                overflow: hidden;
                box-shadow: 0 14px 32px rgba(0,0,0,0.34), 0 0 0 1px rgba(148,163,184,0.28);
              }
              .el { position: absolute; overflow: hidden; padding: 4px 6px; word-wrap: break-word; }
              .el img { width: 100%; height: 100%; object-fit: contain; display: block; }
              .fallback {
                width: 100%; height: 100%;
                padding: 7% 7%;
                display: flex; flex-direction: column; justify-content: center; gap: 10px;
                background: linear-gradient(135deg, #0F2354 0%, #004BE5 58%, #0284C7 100%);
                color: #FFFFFF;
              }
              .fb-kicker { font-size: 11px; font-weight: 800; color: #7DD3FC; letter-spacing: 0.8px; }
              .fb-title { font-size: 22px; font-weight: 800; line-height: 1.25; }
              .fb-body { font-size: 14px; line-height: 1.48; color: #E0F2FE; }
            </style></head><body><div class="slide">
            """.trimIndent()
        )

        if (slide.elements.isNotEmpty()) {
            for (el in slide.elements) {
                val styles = ArrayList<String>()
                styles.add("left:${fmtPct(el.leftFrac)}")
                styles.add("top:${fmtPct(el.topFrac)}")
                styles.add("width:${fmtPct(el.widthFrac)}")
                styles.add("height:${fmtPct(el.heightFrac)}")
                if (!el.fillHex.isNullOrBlank()) styles.add("background:${el.fillHex};border-radius:4px")
                if (!el.borderHex.isNullOrBlank()) styles.add("border:1px solid ${el.borderHex}")

                sb.append("<div class=\"el\" style=\"${styles.joinToString(";")}\">")
                if (el.imageKey != null) {
                    val bytes = media[el.imageKey]
                    if (bytes != null && bytes.size <= 3 * 1024 * 1024) {
                        val mime = guessImageMime(el.imageKey)
                        val b64 = Base64.getEncoder().encodeToString(bytes)
                        sb.append("<img src=\"data:$mime;base64,$b64\" alt=\"\"/>")
                    }
                } else {
                    for (p in el.paragraphs) {
                        val pStyles = ArrayList<String>()
                        pStyles.add("text-align:${p.align}")
                        pStyles.add("margin-bottom:3px")
                        if (p.isBold) pStyles.add("font-weight:700")
                        if (!p.colorHex.isNullOrBlank()) pStyles.add("color:${p.colorHex}")
                        val vwSize = ((p.fontSizePt ?: 16f) * 0.16f).coerceIn(1.6f, 6.2f)
                        pStyles.add("font-size:${String.format(Locale.US, "%.2f", vwSize)}vw")
                        if (p.level > 0) pStyles.add("padding-left:${p.level * 10}px")
                        sb.append("<div style=\"${pStyles.joinToString(";")}\">${escapeHtml(p.text)}</div>")
                    }
                }
                sb.append("</div>")
            }
        } else {
            // Structured commercial slide layout when PPTX has minimal XML bounds
            sb.append("<div class=\"fallback\">")
            sb.append("<div class=\"fb-kicker\">SLIDE ${slide.number}</div>")
            if (slide.title.isNotBlank()) {
                sb.append("<div class=\"fb-title\">${escapeHtml(slide.title)}</div>")
            }
            slide.body.take(8).forEach { p ->
                sb.append("<div class=\"fb-body\">• ${escapeHtml(p.text)}</div>")
            }
            sb.append("</div>")
        }

        sb.append("</div></body></html>")
        return sb.toString()
    }

    private fun fmtPct(v: Float): String = String.format(Locale.US, "%.2f%%", (v * 100f).coerceIn(0f, 100f))

    private fun guessImageMime(key: String): String = when {
        key.endsWith(".png", true) -> "image/png"
        key.endsWith(".webp", true) -> "image/webp"
        key.endsWith(".gif", true) -> "image/gif"
        else -> "image/jpeg"
    }

    internal fun isDarkHex(hex: String): Boolean {
        val clean = hex.removePrefix("#")
        if (clean.length != 6) return false
        val r = clean.substring(0, 2).toIntOrNull(16) ?: return false
        val g = clean.substring(2, 4).toIntOrNull(16) ?: return false
        val b = clean.substring(4, 6).toIntOrNull(16) ?: return false
        val luma = 0.299 * r + 0.587 * g + 0.114 * b
        return luma < 128.0
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun escapeJsString(raw: String): String = raw
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\n", "\\n")
        .replace("\r", "")

    private fun highlightHtml(raw: String, needle: String): String {
        val escaped = escapeHtml(raw)
        if (needle.isEmpty()) return escaped
        val escapedNeedle = escapeHtml(needle)
        val regex = Regex(Regex.escape(escapedNeedle), RegexOption.IGNORE_CASE)
        return regex.replace(escaped) { m -> "<mark>${m.value}</mark>" }
    }
}
