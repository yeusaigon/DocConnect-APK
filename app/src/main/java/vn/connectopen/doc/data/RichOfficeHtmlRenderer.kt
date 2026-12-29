package vn.connectopen.doc.data

import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% offline Rich HTML/CSS renderer (v5.2 Original Fidelity + WYSIWYG Print/PDF).
 * - ZERO Base64 image bloat: streams media via https://offline.docconnect.local/media/<key>
 * - Word (ODT/RTF/Fallback): exact alignments, indents, borderless tables, metric-compatible VN fonts, print mode
 * - Excel (.xlsx/.csv): per-cell fontFamily, OOXML exact column widths, natural text spill across empty adjacent cells,
 *   full Theme/Tint/Indexed colors, borders, wrapText, exact pt sizes, original formulas, and multi-sheet Print HTML
 * - PowerPoint (.pptx): theme fontScheme + slideMaster txStyles, mixed inline runs, bodyPr vertical alignment & insets,
 *   exact line spacing, SVG shapes/tables/gradients/backgrounds, and all-slides Print HTML
 */
object RichOfficeHtmlRenderer {

    private const val LOCAL_ORIGIN = "https://offline.docconnect.local"

    private fun mediaUrl(key: String): String {
        val encoded = URLEncoder.encode(key, "UTF-8").replace("+", "%20")
        return "$LOCAL_ORIGIN/media/$encoded"
    }

    internal fun buildFontStack(family: String?): String {
        val clean = family?.replace(Regex("[\"'\\\\;<>\\r\\n]"), "")?.trim().orEmpty()
        if (clean.isEmpty()) return "'Calibri', 'Carlito', 'Arial', 'Arimo', sans-serif"
        val lower = clean.lowercase(Locale.ROOT)
        return when {
            lower == "times new roman" || lower == "times" ->
                "'Times New Roman', 'Tinos', Georgia, serif"
            lower.contains("times") || lower.contains("cambria") || lower.contains("georgia") ||
                lower.contains("serif") || lower.contains("garamond") || lower.contains("palatino") ||
                lower.contains("vntime") || lower.contains("vni-times") ->
                "'$clean', 'Times New Roman', 'Tinos', Georgia, serif"
            lower == "courier new" ->
                "'Courier New', 'Cousine', monospace"
            lower.contains("courier") || lower.contains("consolas") || lower.contains("mono") ->
                "'$clean', 'Courier New', 'Cousine', monospace"
            lower == "calibri" ->
                "'Calibri', 'Carlito', 'Arial', 'Arimo', sans-serif"
            lower == "arial" ->
                "'Arial', 'Arimo', sans-serif"
            else ->
                "'$clean', 'Calibri', 'Carlito', 'Arial', 'Arimo', sans-serif"
        }
    }

    fun renderWordHtml(
        doc: ParsedDocument.WordDocument,
        a4PageMode: Boolean,
        darkCanvas: Boolean,
        sepiaCanvas: Boolean,
        fontSizeSp: Float,
        searchQuery: String,
        fontPreset: ReaderFontPreset = ReaderFontPreset.DOCUMENT_DEFAULT,
        printMode: Boolean = false
    ): String {
        val effectiveDark = darkCanvas && !printMode
        val effectiveSepia = sepiaCanvas && !printMode
        val effectiveA4 = a4PageMode || printMode

        val deskBg = when {
            printMode -> "#FFFFFF"
            effectiveDark -> "#0B0F19"
            effectiveSepia -> "#E5D9C3"
            else -> "#DCE3EE"
        }
        val paperBg = when {
            printMode -> "#FFFFFF"
            effectiveDark -> "#131A26"
            effectiveSepia -> "#FAF3E3"
            else -> "#FFFFFF"
        }
        val fgColor = when {
            printMode -> "#111827"
            effectiveDark -> "#E5ECF6"
            effectiveSepia -> "#2E2419"
            else -> "#111827"
        }
        val borderColor = if (effectiveDark) "#334155" else "#94A3B8"
        val basePt = if (printMode) 13.5f else fontSizeSp.coerceIn(11f, 32f)

        val wordFontCss = when (fontPreset) {
            ReaderFontPreset.SYSTEM_ANDROID -> "system-ui, -apple-system, 'Roboto', sans-serif"
            ReaderFontPreset.BE_VIETNAM_PRO -> "'Be Vietnam Pro', 'Arimo', sans-serif"
            ReaderFontPreset.CLASSIC_SERIF -> "'Times New Roman', 'Tinos', Georgia, serif"
            ReaderFontPreset.DOCUMENT_DEFAULT -> if (effectiveA4) {
                "'Times New Roman', 'Tinos', Georgia, serif"
            } else {
                "'Be Vietnam Pro', 'Calibri', 'Carlito', 'Arimo', sans-serif"
            }
        }

        val sb = StringBuilder(8192)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/assets/engines/fonts.css"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/user-fonts/custom.css"/>
            <style>
              * { box-sizing: border-box; }
              html, body {
                margin: 0; padding: 0;
                background: $deskBg; color: $fgColor;
                font-family: $wordFontCss;
                font-size: ${if (printMode) "13pt" else "${basePt}px"}; line-height: 1.5;
                -webkit-text-size-adjust: 100%;
                text-rendering: geometricPrecision;
                -webkit-font-smoothing: antialiased;
                -webkit-print-color-adjust: exact;
                print-color-adjust: exact;
              }
              .desk {
                padding: ${if (printMode) "0" else if (effectiveA4) "132px 10px 56px" else "132px 12px 56px"};
                display: ${if (printMode) "block" else "flex"}; justify-content: center;
              }
              .paper {
                width: ${if (printMode) "794px" else "100%"};
                max-width: ${if (effectiveA4) "794px" else "760px"};
                background: $paperBg;
                ${
                    when {
                        printMode -> "padding: 64px 72px; border-radius: 0; box-shadow: none;"
                        effectiveA4 -> "padding: 28px 26px; border-radius: 5px; box-shadow: 0 8px 24px rgba(15,23,42,0.16), 0 1px 4px rgba(15,23,42,0.08);"
                        else -> "padding: 16px 14px; border-radius: 12px;"
                    }
                }
                word-wrap: break-word; overflow-wrap: break-word;
                hyphens: none;
              }
              p { margin: 0 0 0.45em 0; }
              h1 { font-size: 1.38em; font-weight: 700; color: ${if (effectiveDark) "#93C5FD" else "#111827"}; margin: 0.65em 0 0.3em; line-height: 1.28; }
              h2 { font-size: 1.18em; font-weight: 700; color: ${if (effectiveDark) "#60A5FA" else "#1E293B"}; margin: 0.58em 0 0.25em; line-height: 1.32; }
              h3 { font-size: 1.06em; font-weight: 700; margin: 0.5em 0 0.22em; }
              .tbl-wrap { width: 100%; overflow-x: ${if (printMode) "visible" else "auto"}; margin: 10px 0; }
              table { width: 100%; border-collapse: collapse; font-size: 0.96em; }
              table.bordered th, table.bordered td { border: 1px solid $borderColor; padding: 6px 8px; vertical-align: top; }
              table.borderless th, table.borderless td { border: none; padding: 3px 6px; vertical-align: top; }
              img { max-width: 100%; height: auto; display: block; margin: 10px auto; border-radius: 3px; }
              mark.dc-hit { background: #FDE047; color: #111827; padding: 0 2px; border-radius: 2px; font-weight: 700; }
              mark.dc-hit.active { background: #FB923C; color: #FFFFFF; outline: 2px solid #EA580C; }
              ${WebEngineBridgeJs.TTS_AND_POINTER_CSS}
              @media print {
                @page { size: A4 portrait; margin: 16mm 18mm; }
                html, body { background: #FFFFFF !important; }
                .desk { padding: 0 !important; display: block !important; }
                .paper { width: 100% !important; max-width: none !important; padding: 0 !important; box-shadow: none !important; border-radius: 0 !important; }
              }
            </style>
            <script>
              let hits = [];
              let activeHit = -1;
              function reportHits() {
                if (window.DocBridge && window.DocBridge.onSearchMatches) {
                  window.DocBridge.onSearchMatches(activeHit >= 0 ? activeHit + 1 : 0, hits.length);
                }
              }
              function focusHit(i) {
                if (!hits.length) return;
                hits.forEach(e => e.classList.remove('active'));
                activeHit = ((i % hits.length) + hits.length) % hits.length;
                hits[activeHit].classList.add('active');
                hits[activeHit].scrollIntoView({ behavior: 'smooth', block: 'center' });
                reportHits();
              }
              window.nextSearchHit = function() { focusHit(activeHit + 1); };
              window.prevSearchHit = function() { focusHit(activeHit - 1); };
              window.scrollToHeading = function(title) {
                const q = (title || '').trim().toLowerCase();
                if (!q) return;
                const nodes = document.querySelectorAll('h1,h2,h3,p');
                for (const el of nodes) {
                  if ((el.textContent || '').trim().toLowerCase().indexOf(q) >= 0) {
                    el.scrollIntoView({ behavior: 'smooth', block: 'start' });
                    break;
                  }
                }
              };
              window.getPrintPageMetrics = function() {
                const paper = document.querySelector('.paper');
                const w = paper ? Math.max(794, Math.round(paper.scrollWidth)) : 794;
                const h = paper ? Math.max(1123, Math.round(paper.scrollHeight)) : 1123;
                const pageH = Math.round(w * (842 / 595));
                const pages = [];
                for (let y = 0; y < h; y += pageH) {
                  pages.push({ x: 0, y: y, width: w, height: Math.min(pageH, h - y) });
                }
                return { totalWidth: w, totalHeight: h, pages: pages };
              };
              window.addEventListener('load', async function() {
                hits = Array.prototype.slice.call(document.querySelectorAll('mark.dc-hit'));
                if (hits.length) focusHit(0); else reportHits();
                ${
                    if (printMode) {
                        """
                        try { if (document.fonts && document.fonts.ready) await Promise.race([document.fonts.ready, new Promise(r => setTimeout(r, 1500))]); } catch (e) {}
                        if (window.DocBridge && window.DocBridge.onPrintReady) {
                          requestAnimationFrame(function() {
                            window.DocBridge.onPrintReady(JSON.stringify(window.getPrintPageMetrics()));
                          });
                        }
                        """.trimIndent()
                    } else ""
                }
              });
            </script>
            ${if (!printMode) "<script>${WebEngineBridgeJs.buildScript("document.querySelector('.paper')")}</script>" else ""}
            </head><body><div class="desk"><div class="paper">
            """.trimIndent()
        )

        val needle = if (printMode) "" else searchQuery.trim()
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
                    if (padLeft > 0.5f) styles.add("padding-left:${padLeft.roundToInt()}pt")
                    if (block.firstLineIndentPt > 0.5f && !block.isListItem) {
                        styles.add("text-indent:${block.firstLineIndentPt.roundToInt()}pt")
                    }
                    if (!effectiveDark && !block.shadingHex.isNullOrBlank()) {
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
                        if (!effectiveDark && !run.colorHex.isNullOrBlank()) {
                            rStyles.add("color:${run.colorHex}")
                        }
                        if (!run.highlightHex.isNullOrBlank()) {
                            rStyles.add("background:${run.highlightHex};color:#0F172A;padding:0 2px;border-radius:2px")
                        }
                        if (effectiveA4 && run.fontSizePt != null && block.headingLevel == 0) {
                            if (printMode) {
                                rStyles.add("font-size:${String.format(Locale.US, "%.1f", run.fontSizePt.coerceIn(8f, 48f))}pt")
                            } else {
                                val scaled = (run.fontSizePt * (basePt / 13.5f)).coerceIn(10f, 44f)
                                rStyles.add("font-size:${scaled.roundToInt()}px")
                            }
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
                    val tblClass = if (block.hasBorders) "bordered" else "borderless"
                    val tblStyle = if (block.indentPt > 10f && effectiveA4) {
                        " style=\"margin-left:${block.indentPt.roundToInt()}pt;width:auto\""
                    } else ""
                    sb.append("<div class=\"tbl-wrap\"><table class=\"$tblClass\"$tblStyle>")
                    if (block.richRows.isNotEmpty()) {
                        block.richRows.forEach { row ->
                            sb.append("<tr>")
                            for (cell in row) {
                                val attrs = StringBuilder()
                                if (cell.colSpan > 1) attrs.append(" colspan=\"${cell.colSpan}\"")
                                if (cell.rowSpan > 1) attrs.append(" rowspan=\"${cell.rowSpan}\"")
                                val cStyles = ArrayList<String>()
                                if (!effectiveDark && !cell.fillHex.isNullOrBlank()) cStyles.add("background:${cell.fillHex}")
                                if (!effectiveDark && !cell.textColorHex.isNullOrBlank()) cStyles.add("color:${cell.textColorHex}")
                                if (cell.bold) cStyles.add("font-weight:700")
                                when (cell.align) {
                                    WordAlign.CENTER -> cStyles.add("text-align:center")
                                    WordAlign.END -> cStyles.add("text-align:right")
                                    WordAlign.JUSTIFY -> cStyles.add("text-align:justify")
                                    WordAlign.START -> Unit
                                }
                                if (cStyles.isNotEmpty()) attrs.append(" style=\"${cStyles.joinToString(";")}\"")
                                val txt = highlightHtml(cell.text, needle).replace("\n", "<br/>")
                                sb.append("<td$attrs>$txt</td>")
                            }
                            sb.append("</tr>")
                        }
                    } else {
                        block.rows.forEach { row ->
                            sb.append("<tr>")
                            for (cell in row) {
                                sb.append("<td>${highlightHtml(cell, needle).replace("\n", "<br/>")}</td>")
                            }
                            sb.append("</tr>")
                        }
                    }
                    sb.append("</table></div>")
                }
                is WordBlock.Image -> {
                    if (doc.media.containsKey(block.mediaKey)) {
                        sb.append("<img src=\"${mediaUrl(block.mediaKey)}\" alt=\"\"/>")
                    }
                }
            }
        }
        sb.append("</div></div></body></html>")
        return sb.toString()
    }

    private val urlRegex = Regex("""https?://[^\s<>"')\]}]+""", RegexOption.IGNORE_CASE)

    internal fun extractFirstUrl(text: String): String? =
        urlRegex.find(text)?.value?.trimEnd('.', ',', ';', ')', ']')

    internal fun computeColumnWidthsPx(
        sheet: SpreadsheetSheet,
        effectiveCols: List<Int>,
        mergeByAnchor: Map<Long, SpreadsheetMerge>,
        coveredCells: Set<Long>
    ): Map<Int, Int> {
        val colPx = HashMap<Int, Int>(effectiveCols.size)
        val sampleLimit = minOf(sheet.rows.size, 100)
        for (c in effectiveCols) {
            val explicit = sheet.colWidthsChars.getOrNull(c) ?: 0f
            val isExplicitWide = explicit >= 14f || (explicit > 0.5f && c in sheet.customWidthCols)
            val explicitPx = if (explicit > 0.5f) {
                ((explicit * 8.5f) + 18f).roundToInt().coerceIn(50, 640)
            } else 0

            var maxLineLen = 4
            var maxProseLen = 0
            var hasMultiLineWrap = false
            var hasUrl = false

            for (r in 0 until sampleLimit) {
                if (r in sheet.hiddenRows) continue
                val key = SpreadsheetSheet.cellKey(r, c)
                if (mergeByAnchor.containsKey(key) || coveredCells.contains(key)) continue
                val value = sheet.rows[r].getOrNull(c).orEmpty()
                if (value.isEmpty()) continue
                val st = sheet.cellStyles[key]
                val isWrap = st?.wrapText == true || value.contains('\n')

                // Skip row 0/1 un-wrapped banner titles that naturally spill across empty neighbors
                val spillsBanner = !isWrap && r <= 1 && sheet.rows[r].getOrNull(c + 1).isNullOrEmpty()
                if (spillsBanner) continue

                if (sheet.hyperlinks.containsKey(key) || value.contains("http://", true) || value.contains("https://", true)) {
                    hasUrl = true
                }
                if (isWrap && value.length > 50) {
                    hasMultiLineWrap = true
                    if (value.length > maxProseLen) maxProseLen = value.length
                }
                val longestLine = value.split('\n').maxOfOrNull { it.length } ?: 0
                if (longestLine > maxLineLen) maxLineLen = longestLine
            }

            val computed = if (isExplicitWide) {
                // Keep intentional explicit widths, but still rescue narrow wrapped narrative columns unless user explicitly sized tiny col
                if (hasMultiLineWrap && maxProseLen > 90 && explicit < 14f) {
                    maxOf(explicitPx, 240)
                } else {
                    explicitPx
                }
            } else {
                val heuristic = when {
                    hasMultiLineWrap && maxProseLen > 100 ->
                        ((maxOf(maxLineLen, minOf(maxProseLen / 3, 52)) * 8.0f) + 28f).roundToInt().coerceIn(250, 400)
                    hasMultiLineWrap ->
                        ((maxLineLen * 8.0f) + 28f).roundToInt().coerceIn(180, 360)
                    hasUrl ->
                        ((minOf(maxLineLen, 30) * 7.8f) + 26f).roundToInt().coerceIn(140, 240)
                    else ->
                        ((minOf(maxLineLen, 42) * 8.0f) + 26f).roundToInt().coerceIn(72, 310)
                }
                maxOf(explicitPx, heuristic)
            }
            colPx[c] = computed
        }
        return colPx
    }

    fun renderSpreadsheetHtml(
        sheet: SpreadsheetSheet,
        darkCanvas: Boolean,
        freezeHeader: Boolean,
        searchQuery: String,
        fontPreset: ReaderFontPreset = ReaderFontPreset.DOCUMENT_DEFAULT,
        topInsetDp: Int = 98
    ): String {
        val bg = if (darkCanvas) "#0B0F19" else "#FFFFFF"
        val fg = if (darkCanvas) "#E5ECF6" else "#1F2937"
        val headerBg = if (darkCanvas) "#162033" else "#F8F9FA"
        val headerFg = if (darkCanvas) "#94A3B8" else "#5F6368"
        val activeHdrBg = if (darkCanvas) "#1E3A5F" else "#D2E3FC"
        val activeHdrFg = if (darkCanvas) "#93C5FD" else "#1967D2"
        val gridBorder = if (darkCanvas) "#293548" else "#E0E3E7"
        val frozenSep = if (darkCanvas) "#475569" else "#9AA0A6"
        val linkColor = if (darkCanvas) "#60A5FA" else "#1A73E8"
        val selBorder = if (darkCanvas) "#34D399" else "#0F9D58"
        val zebraBg = if (darkCanvas) "#111827" else "#FAFBFC"
        val autoR0Bg = if (darkCanvas) "#0F2B6B" else "#E6F4EA"
        val autoR0Fg = if (darkCanvas) "#DBEAFE" else "#137333"

        val sheetFontCss = resolveSheetFontCss(sheet, fontPreset)
        val safeTopPad = topInsetDp.coerceIn(0, 180)

        val sb = StringBuilder(24576)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/assets/engines/fonts.css"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/user-fonts/custom.css"/>
            <style>
              * { box-sizing: border-box; }
              html { margin: 0; padding: 0; }
              body {
                margin: 0; padding: ${safeTopPad}px 0 36px 0;
                width: max-content; min-width: 100%;
                background: $bg; color: $fg;
                font-family: $sheetFontCss;
                font-size: 10.5pt;
                -webkit-text-size-adjust: 100%;
                text-rendering: geometricPrecision;
                -webkit-font-smoothing: antialiased;
              }
              #gsTable {
                border-collapse: separate;
                border-spacing: 0;
                table-layout: fixed;
              }
              th, td {
                border-right: 1px solid $gridBorder;
                border-bottom: 1px solid $gridBorder;
                padding: 5px 8px;
                overflow: hidden;
                text-overflow: ellipsis;
                white-space: nowrap;
                vertical-align: middle;
                line-height: 1.38;
              }
              td.spill {
                overflow: visible;
                text-overflow: clip;
                position: relative;
                z-index: 2;
              }
              td.wrap {
                white-space: pre-wrap;
                word-break: normal;
                overflow-wrap: break-word;
                vertical-align: top;
              }
              td.link-cell {
                color: $linkColor !important;
                text-decoration: underline;
                word-break: break-word;
                overflow-wrap: anywhere;
              }
              thead th {
                position: sticky; top: 0; z-index: 6;
                background: $headerBg; color: $headerFg;
                font-weight: 700; font-size: 11px; text-align: center; height: 26px;
                border-top: 1px solid $gridBorder;
                border-bottom: 1px solid $frozenSep;
                user-select: none;
              }
              .rn {
                position: sticky; left: 0; z-index: 5;
                background: $headerBg; color: $headerFg;
                font-weight: 700; font-size: 11px; text-align: center;
                width: 44px;
                border-right: 1px solid $frozenSep;
                user-select: none;
              }
              thead .rn { z-index: 7; border-right: 1px solid $frozenSep; }
              th.hdr-active, td.rn.hdr-active {
                background: $activeHdrBg !important;
                color: $activeHdrFg !important;
              }
              tbody tr.frozen-row td:not(.rn) {
                position: sticky;
                z-index: 3;
                background-clip: padding-box;
              }
              tbody tr.frozen-row td.spill {
                z-index: 4;
              }
              tbody tr.frozen-last td {
                border-bottom: 2px solid $frozenSep !important;
              }
              tbody td.frozen-col {
                position: sticky;
                z-index: 3;
              }
              tbody td.frozen-col.spill {
                z-index: 4;
              }
              .zebra td:not(.rn) { background: $zebraBg; }
              .num { text-align: right; font-variant-numeric: tabular-nums; }
              .neg { color: ${if (darkCanvas) "#F87171" else "#DC2626"} !important; font-weight: 700; }
              .hit { background: rgba(250, 204, 21, 0.45) !important; font-weight: 700; color: #111827 !important; }
              .hit.active { outline: 2px solid #EA580C !important; outline-offset: -2px; }
              td.sel {
                outline: 2px solid $selBorder !important;
                outline-offset: -2px;
                position: relative;
                z-index: 2;
              }
              tr.deferred { display: none; }
              #moreBar { padding: 14px 16px; text-align: left; }
              #moreBtn {
                background: $headerBg; color: $fg; border: 1px solid $gridBorder;
                border-radius: 10px; padding: 9px 18px; font-weight: 700; font-size: 13px;
              }
            </style>
            <script>
              let lastSel = null;
              let hits = [];
              let activeHit = -1;
              function clearHdrHighlights() {
                document.querySelectorAll('.hdr-active').forEach(el => el.classList.remove('hdr-active'));
              }
              function pickCell(td, ref, val, url) {
                if (lastSel) lastSel.classList.remove('sel');
                clearHdrHighlights();
                td.classList.add('sel');
                lastSel = td;
                const r = td.getAttribute('data-r');
                const c = td.getAttribute('data-c');
                if (c != null) {
                  const th = document.querySelector('thead th[data-col="' + c + '"]');
                  if (th) th.classList.add('hdr-active');
                }
                if (r != null) {
                  const rn = document.querySelector('td.rn[data-row="' + r + '"]');
                  if (rn) rn.classList.add('hdr-active');
                }
                if (window.DocBridge && window.DocBridge.onCellSelectedDetail) {
                  window.DocBridge.onCellSelectedDetail(ref, val, url || '');
                } else if (window.DocBridge && window.DocBridge.onCellSelected) {
                  window.DocBridge.onCellSelected(ref, val);
                }
              }
              function layoutFrozenPanes() {
                const thead = document.querySelector('#gsTable thead');
                const baseTop = thead ? thead.offsetHeight : 26;
                let accTop = baseTop;
                const frozenRows = document.querySelectorAll('#gsTable tbody tr.frozen-row');
                const maxAllowed = Math.max(120, Math.round((window.innerHeight || 640) * 0.42));
                frozenRows.forEach((tr, idx) => {
                  const h = tr.offsetHeight || 28;
                  if (accTop + h <= maxAllowed) {
                    tr.querySelectorAll('td:not(.rn)').forEach(td => {
                      td.style.position = 'sticky';
                      td.style.top = accTop + 'px';
                    });
                    if (idx === frozenRows.length - 1) tr.classList.add('frozen-last');
                    accTop += h;
                  } else {
                    tr.classList.remove('frozen-row', 'frozen-last');
                    tr.querySelectorAll('td:not(.rn)').forEach(td => {
                      td.style.position = '';
                      td.style.top = '';
                    });
                  }
                });
              }
              function reportHits() {
                if (window.DocBridge && window.DocBridge.onSearchMatches) {
                  window.DocBridge.onSearchMatches(activeHit >= 0 ? activeHit + 1 : 0, hits.length);
                }
              }
              function focusHit(i) {
                if (!hits.length) return;
                hits.forEach(e => e.classList.remove('active'));
                activeHit = ((i % hits.length) + hits.length) % hits.length;
                const tr = hits[activeHit].closest('tr');
                if (tr && tr.classList.contains('deferred')) tr.classList.remove('deferred');
                hits[activeHit].classList.add('active');
                hits[activeHit].scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' });
                reportHits();
              }
              window.nextSearchHit = function() { focusHit(activeHit + 1); };
              window.prevSearchHit = function() { focusHit(activeHit - 1); };
              function showMoreRows() {
                const hidden = document.querySelectorAll('tr.deferred');
                const batch = Math.min(hidden.length, 500);
                for (let i = 0; i < batch; i++) hidden[i].classList.remove('deferred');
                const rem = hidden.length - batch;
                const bar = document.getElementById('moreBar');
                const btn = document.getElementById('moreBtn');
                if (rem <= 0 && bar) bar.style.display = 'none';
                else if (btn) btn.textContent = 'Tải thêm dòng (còn ' + rem + ' dòng)';
              }
              window.addEventListener('DOMContentLoaded', function() {
                layoutFrozenPanes();
                hits = Array.prototype.slice.call(document.querySelectorAll('td.hit'));
                if (hits.length) focusHit(0); else reportHits();
              });
              window.addEventListener('resize', layoutFrozenPanes);
            </script>
            </head><body>
            """.trimIndent()
        )

        val deferredRows = appendSpreadsheetTable(
            sb = sb,
            sheet = sheet,
            darkCanvas = darkCanvas,
            freezeHeader = freezeHeader,
            autoR0Bg = autoR0Bg,
            autoR0Fg = autoR0Fg,
            defaultCellBg = bg,
            searchQuery = searchQuery,
            fontPreset = fontPreset,
            printMode = false,
            initialVisibleLimit = 450,
            maxRows = 6000
        )
        if (deferredRows > 0) {
            sb.append("<div id=\"moreBar\"><button id=\"moreBtn\" type=\"button\" onclick=\"showMoreRows()\">Tải thêm dòng (còn $deferredRows dòng)</button></div>")
        }
        sb.append("</body></html>")
        return sb.toString()
    }

    /**
     * Clean multi-sheet Print / Export-to-PDF HTML for Excel (.xlsx/.csv) preserving original
     * fonts, colors, borders, merges, column widths, and natural text overflow.
     */
    fun renderSpreadsheetPrintHtml(
        doc: ParsedDocument.SpreadsheetDocument,
        fontPreset: ReaderFontPreset = ReaderFontPreset.DOCUMENT_DEFAULT
    ): String {
        val defaultFont = doc.sheets.firstOrNull()?.let { resolveSheetFontCss(it, fontPreset) }
            ?: "'Calibri', 'Carlito', 'Arial', 'Arimo', sans-serif"
        val sb = StringBuilder(24576)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/assets/engines/fonts.css"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/user-fonts/custom.css"/>
            <style>
              * { box-sizing: border-box; }
              @page { size: A4 landscape; margin: 10mm; }
              html, body {
                margin: 0; padding: 16px;
                background: #FFFFFF; color: #0F172A;
                font-family: $defaultFont;
                font-size: 10.5pt;
                text-rendering: geometricPrecision;
                -webkit-font-smoothing: antialiased;
                -webkit-print-color-adjust: exact;
                print-color-adjust: exact;
              }
              .sheet-section { page-break-after: always; break-after: page; margin-bottom: 18px; }
              .sheet-section:last-child { page-break-after: auto; break-after: auto; margin-bottom: 0; }
              .sheet-title {
                font-size: 11pt; font-weight: 700; color: #1E293B;
                margin: 0 0 8px 0; padding-bottom: 4px; border-bottom: 1px solid #CBD5E1;
              }
              table { border-collapse: collapse; table-layout: fixed; }
              td {
                border: 1px solid #E2E8F0;
                padding: 4px 6px;
                overflow: hidden;
                text-overflow: ellipsis;
                white-space: nowrap;
                vertical-align: middle;
                line-height: 1.3;
              }
              td.spill { overflow: visible; text-overflow: clip; position: relative; z-index: 2; }
              td.wrap { white-space: pre-wrap; word-break: break-word; overflow-wrap: break-word; }
              .zebra td { background: #F8FAFC; }
              .num { text-align: right; font-variant-numeric: tabular-nums; }
              .neg { color: #DC2626 !important; font-weight: 700; }
              @media print {
                html, body { padding: 0 !important; background: #FFFFFF !important; }
              }
            </style>
            <script>
              window.getPrintPageMetrics = function() {
                const targetW = 1122;
                const pageH = Math.round(targetW * (595 / 842));
                const sections = Array.prototype.slice.call(document.querySelectorAll('.sheet-section'));
                sections.forEach(sec => {
                  const tbl = sec.querySelector('table');
                  if (tbl && tbl.scrollWidth > targetW - 32) {
                    const ratio = (targetW - 32) / tbl.scrollWidth;
                    if (ratio >= 0.45 && ratio < 1) {
                      tbl.style.transformOrigin = 'top left';
                      tbl.style.transform = 'scale(' + ratio.toFixed(4) + ')';
                      sec.style.height = Math.ceil(tbl.scrollHeight * ratio + 36) + 'px';
                    }
                  }
                });
                const totalW = Math.max(targetW, document.documentElement.scrollWidth || targetW);
                const totalH = Math.max(pageH, document.documentElement.scrollHeight || pageH);
                const pages = [];
                for (let y = 0; y < totalH; y += pageH) {
                  pages.push({ x: 0, y: y, width: targetW, height: Math.min(pageH, totalH - y) });
                }
                return { totalWidth: totalW, totalHeight: totalH, pages: pages };
              };
              window.addEventListener('load', async function() {
                try { if (document.fonts && document.fonts.ready) await Promise.race([document.fonts.ready, new Promise(r => setTimeout(r, 1500))]); } catch (e) {}
                if (window.DocBridge && window.DocBridge.onPrintReady) {
                  requestAnimationFrame(function() {
                    window.DocBridge.onPrintReady(JSON.stringify(window.getPrintPageMetrics()));
                  });
                }
              });
            </script>
            </head><body>
            """.trimIndent()
        )
        doc.sheets.forEach { sheet ->
            if (sheet.rows.isEmpty()) return@forEach
            val sFont = resolveSheetFontCss(sheet, fontPreset)
            sb.append("<div class=\"sheet-section\" style=\"font-family:$sFont\">")
            if (doc.sheets.size > 1) {
                sb.append("<div class=\"sheet-title\">${escapeHtml(sheet.name)}</div>")
            }
            appendSpreadsheetTable(
                sb = sb,
                sheet = sheet,
                darkCanvas = false,
                freezeHeader = false,
                autoR0Bg = "#E6F4EA",
                autoR0Fg = "#137333",
                defaultCellBg = "#FFFFFF",
                searchQuery = "",
                fontPreset = fontPreset,
                printMode = true,
                initialVisibleLimit = 1500,
                maxRows = 1500
            )
            sb.append("</div>")
        }
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun resolveSheetFontCss(sheet: SpreadsheetSheet, fontPreset: ReaderFontPreset): String = when (fontPreset) {
        ReaderFontPreset.SYSTEM_ANDROID -> "system-ui, -apple-system, 'Roboto', sans-serif"
        ReaderFontPreset.BE_VIETNAM_PRO -> "'Be Vietnam Pro', 'Arimo', sans-serif"
        ReaderFontPreset.CLASSIC_SERIF -> "'Times New Roman', 'Tinos', Georgia, serif"
        ReaderFontPreset.DOCUMENT_DEFAULT -> buildFontStack(sheet.defaultFontFamily)
    }

    private fun appendSpreadsheetTable(
        sb: StringBuilder,
        sheet: SpreadsheetSheet,
        darkCanvas: Boolean,
        freezeHeader: Boolean,
        autoR0Bg: String,
        autoR0Fg: String,
        defaultCellBg: String,
        searchQuery: String,
        fontPreset: ReaderFontPreset,
        printMode: Boolean,
        initialVisibleLimit: Int,
        maxRows: Int
    ): Int {
        val maxCols = sheet.maxColumns.coerceAtLeast(1)
        val visibleCols = (0 until maxCols).filter { it !in sheet.hiddenCols }
        val effectiveCols = if (visibleCols.isEmpty()) (0 until maxCols).toList() else visibleCols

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

        val colPx = computeColumnWidthsPx(sheet, effectiveCols, mergeByAnchor, coveredCells)
        val colsSumPx = effectiveCols.sumOf { colPx[it] ?: 110 }
        val totalTablePx = (if (printMode) 0 else 44) + colsSumPx

        val effectiveFrozenRows = when {
            printMode || !freezeHeader -> 0
            sheet.frozenRows > 0 -> sheet.frozenRows.coerceAtMost(5)
            else -> 1
        }

        sb.append("<table id=\"gsTable\" style=\"width:${totalTablePx}px;min-width:${totalTablePx}px\"><colgroup>")
        if (!printMode) sb.append("<col style=\"width:44px\"/>")
        for (c in effectiveCols) {
            sb.append("<col style=\"width:${colPx[c] ?: 110}px\"/>")
        }
        sb.append("</colgroup>")
        if (!printMode) {
            sb.append("<thead><tr><th class=\"rn\">#</th>")
            for (c in effectiveCols) {
                sb.append("<th data-col=\"$c\">${TextNormalizeUtils.columnIndexToName(c)}</th>")
            }
            sb.append("</tr></thead>")
        }
        sb.append("<tbody>")

        val needle = if (printMode) "" else searchQuery.trim()
        val totalRows = minOf(sheet.rows.size, maxRows)
        var visibleRowCounter = 0
        var deferredRows = 0

        for (r in 0 until totalRows) {
            if (r in sheet.hiddenRows) continue
            val row = sheet.rows[r]
            val isDeferred = !printMode && visibleRowCounter >= initialVisibleLimit
            if (isDeferred) deferredRows++
            visibleRowCounter++

            val isFrozenRow = !printMode && r < effectiveFrozenRows
            val trClasses = ArrayList<String>()
            if (r == 0) trClasses.add("r0")
            else if (!sheet.hasExplicitStyles && r % 2 == 1) trClasses.add("zebra")
            if (isFrozenRow) trClasses.add("frozen-row")
            if (isDeferred) trClasses.add("deferred")

            val rowHeight = sheet.rowHeightsPt[r]
            val trStyle = if (rowHeight != null) " style=\"height:${(rowHeight * 1.333f).roundToInt()}px\"" else ""

            sb.append("<tr")
            if (trClasses.isNotEmpty()) sb.append(" class=\"${trClasses.joinToString(" ")}\"")
            sb.append("$trStyle>")
            if (!printMode) sb.append("<td class=\"rn\" data-row=\"$r\">${r + 1}</td>")

            for (pos in effectiveCols.indices) {
                val c = effectiveCols[pos]
                val key = SpreadsheetSheet.cellKey(r, c)
                if (key in coveredCells) continue

                val value = row.getOrElse(c) { "" }
                val merge = mergeByAnchor[key]
                val style = sheet.cellStyles[key]
                val colSpan = merge?.let { it.endCol - it.startCol + 1 } ?: 1
                val rowSpan = merge?.let { it.endRow - it.startRow + 1 } ?: 1

                val isWrap = style?.wrapText == true || value.contains('\n')
                val isNum = style?.isNumber == true
                val align = style?.align ?: if (isNum) "right" else "left"
                val explicitUrl = sheet.hyperlinks[key] ?: extractFirstUrl(value)
                val hasLink = !explicitUrl.isNullOrBlank()

                // Natural Excel text overflow across empty adjacent cells (never spills if cell wraps or neighbor is styled)
                val canSpillRight = !isWrap && !isNum && align == "left" && value.isNotEmpty() && run {
                    val nextColIdx = c + colSpan
                    val nextPos = effectiveCols.indexOf(nextColIdx)
                    if (nextPos < 0) false
                    else {
                        val nextKey = SpreadsheetSheet.cellKey(r, nextColIdx)
                        val nextVal = row.getOrElse(nextColIdx) { "" }
                        nextVal.isEmpty() && nextKey !in coveredCells && sheet.cellStyles[nextKey]?.fillHex == null
                    }
                }

                val classes = ArrayList<String>()
                if (isNum) classes.add("num")
                if (isNum && value.startsWith("-")) classes.add("neg")
                if (isWrap) classes.add("wrap")
                if (canSpillRight) classes.add("spill")
                if (hasLink && !printMode) classes.add("link-cell")
                if (needle.isNotEmpty() && value.contains(needle, ignoreCase = true)) classes.add("hit")

                val inline = ArrayList<String>()
                val hasFill = !darkCanvas && !style?.fillHex.isNullOrBlank()
                if (r == 0 && !sheet.hasExplicitStyles && style?.fillHex == null) {
                    inline.add("background:$autoR0Bg;color:$autoR0Fg;font-weight:700")
                } else if (style != null) {
                    if (hasFill) {
                        inline.add("background:${style.fillHex}")
                        if (style.textColorHex.isNullOrBlank() && isDarkHex(style.fillHex!!)) {
                            inline.add("color:#FFFFFF")
                        }
                    } else if (isFrozenRow) {
                        inline.add("background:$defaultCellBg")
                    }
                    if (!darkCanvas && !style.textColorHex.isNullOrBlank()) {
                        inline.add("color:${style.textColorHex}")
                    }
                    if (style.bold) inline.add("font-weight:700")
                    if (style.italic) inline.add("font-style:italic")
                    if (style.underline) inline.add("text-decoration:underline")
                    if (style.fontSizePt != null) {
                        inline.add("font-size:${String.format(Locale.US, "%.1f", style.fontSizePt)}pt")
                    }
                    if (fontPreset == ReaderFontPreset.DOCUMENT_DEFAULT && !style.fontFamily.isNullOrBlank()) {
                        inline.add("font-family:${buildFontStack(style.fontFamily)}")
                    }
                    if (style.vAlign != "middle") inline.add("vertical-align:${style.vAlign}")
                    if (!darkCanvas) {
                        style.borderTop?.let { inline.add("border-top:$it") }
                        style.borderRight?.let { inline.add("border-right:$it") }
                        style.borderBottom?.let { inline.add("border-bottom:$it") }
                        style.borderLeft?.let { inline.add("border-left:$it") }
                    }
                } else if (isFrozenRow) {
                    inline.add("background:$defaultCellBg")
                }
                if (style != null && style.align != "left") {
                    inline.add("text-align:${style.align}")
                }

                sb.append("<td")
                if (!printMode) sb.append(" data-r=\"$r\" data-c=\"$c\"")
                if (colSpan > 1) sb.append(" colspan=\"$colSpan\"")
                if (rowSpan > 1) sb.append(" rowspan=\"$rowSpan\"")
                if (classes.isNotEmpty()) sb.append(" class=\"${classes.joinToString(" ")}\"")
                if (inline.isNotEmpty()) sb.append(" style=\"${inline.joinToString(";")}\"")
                if (!printMode) {
                    val ref = "${TextNormalizeUtils.columnIndexToName(c)}${r + 1}"
                    val formula = sheet.formulas[key]
                    val fxPayload = if (!formula.isNullOrBlank()) "$formula  →  $value" else value
                    val jsVal = escapeJsString(fxPayload)
                    val jsUrl = escapeJsString(explicitUrl.orEmpty())
                    sb.append(" onclick=\"pickCell(this,'$ref','$jsVal','$jsUrl')\"")
                }
                sb.append(">")
                sb.append(escapeHtml(value))
                sb.append("</td>")
            }
            sb.append("</tr>")
        }
        sb.append("</tbody></table>")
        return deferredRows
    }

    fun renderSlideHtml(
        slide: PresentationSlide,
        media: Map<String, ByteArray>,
        darkStage: Boolean
    ): String {
        val stageBg = if (darkStage) "#090D16" else "#DCE3EE"
        val baseW = 960
        val baseH = (baseW / slide.aspectRatio.coerceIn(1.2f, 2.2f)).roundToInt()

        val sb = StringBuilder(6144)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/assets/engines/fonts.css"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/user-fonts/custom.css"/>
            <style>
              * { box-sizing: border-box; margin: 0; padding: 0; }
              html, body {
                width: 100%; height: 100%;
                background: $stageBg;
                display: flex; align-items: center; justify-content: center;
                overflow: hidden;
                font-family: 'Calibri', 'Carlito', 'Arial', 'Arimo', sans-serif;
                text-rendering: geometricPrecision;
                -webkit-font-smoothing: antialiased;
              }
              #frame {
                width: ${baseW}px;
                height: ${baseH}px;
                border-radius: 10px;
                position: relative;
                overflow: hidden;
                transform-origin: center center;
                box-shadow: 0 16px 36px rgba(0,0,0,0.34), 0 0 0 1px rgba(148,163,184,0.28);
              }
              ${slideCanvasSharedCss()}
            </style>
            <script>
              function fitSlide() {
                const f = document.getElementById('frame');
                if (!f) return;
                const pad = 16;
                const scale = Math.min((window.innerWidth - pad) / $baseW, (window.innerHeight - pad) / $baseH);
                f.style.transform = 'scale(' + Math.max(0.2, scale) + ')';
              }
              window.addEventListener('resize', fitSlide);
              window.addEventListener('DOMContentLoaded', fitSlide);
            </script>
            </head><body>
            """.trimIndent()
        )
        appendSlideCanvas(sb, slide, media, baseW, baseH, idAttr = " id=\"frame\"", extraClass = "")
        sb.append("</body></html>")
        return sb.toString()
    }

    fun renderPresentationPrintHtml(
        doc: ParsedDocument.PresentationDocument
    ): String {
        val firstAspect = doc.slides.firstOrNull()?.aspectRatio?.coerceIn(1.2f, 2.2f) ?: (16f / 9f)
        val baseW = 960
        val baseH = (baseW / firstAspect).roundToInt()

        val sb = StringBuilder(16384)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/assets/engines/fonts.css"/>
            <link rel="stylesheet" href="$LOCAL_ORIGIN/user-fonts/custom.css"/>
            <style>
              * { box-sizing: border-box; margin: 0; padding: 0; }
              @page { size: A4 landscape; margin: 0; }
              html, body {
                margin: 0; padding: 0;
                background: #FFFFFF;
                font-family: 'Calibri', 'Carlito', 'Arial', 'Arimo', sans-serif;
                text-rendering: geometricPrecision;
                -webkit-font-smoothing: antialiased;
                -webkit-print-color-adjust: exact;
                print-color-adjust: exact;
              }
              .slide-page {
                width: ${baseW}px;
                height: ${baseH}px;
                position: relative;
                overflow: hidden;
                page-break-after: always;
                break-after: page;
              }
              .slide-page:last-child { page-break-after: auto; break-after: auto; }
              ${slideCanvasSharedCss()}
            </style>
            <script>
              window.getPrintPageMetrics = function() {
                const nodes = Array.prototype.slice.call(document.querySelectorAll('.slide-page'));
                const pages = nodes.map(el => {
                  const r = el.getBoundingClientRect();
                  return {
                    x: Math.round(r.left + window.scrollX),
                    y: Math.round(r.top + window.scrollY),
                    width: Math.max(1, Math.round(el.offsetWidth || $baseW)),
                    height: Math.max(1, Math.round(el.offsetHeight || $baseH))
                  };
                });
                const totalW = pages.reduce((m, p) => Math.max(m, p.x + p.width), $baseW);
                const totalH = pages.reduce((m, p) => Math.max(m, p.y + p.height), $baseH);
                return { totalWidth: totalW, totalHeight: totalH, pages: pages };
              };
              window.addEventListener('load', async function() {
                try { if (document.fonts && document.fonts.ready) await Promise.race([document.fonts.ready, new Promise(r => setTimeout(r, 1500))]); } catch (e) {}
                const imgs = Array.prototype.slice.call(document.querySelectorAll('img'));
                if (imgs.length) {
                  await Promise.race([
                    Promise.all(imgs.map(img => img.complete ? Promise.resolve() : new Promise(res => { img.onload = res; img.onerror = res; }))),
                    new Promise(r => setTimeout(r, 2500))
                  ]);
                }
                if (window.DocBridge && window.DocBridge.onPrintReady) {
                  requestAnimationFrame(function() {
                    window.DocBridge.onPrintReady(JSON.stringify(window.getPrintPageMetrics()));
                  });
                }
              });
            </script>
            </head><body>
            """.trimIndent()
        )
        for (slide in doc.slides) {
            val sH = (baseW / slide.aspectRatio.coerceIn(1.2f, 2.2f)).roundToInt()
            appendSlideCanvas(sb, slide, doc.media, baseW, sH, idAttr = "", extraClass = "slide-page")
        }
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun slideCanvasSharedCss(): String = """
        .el { position: absolute; overflow: hidden; word-wrap: break-word; overflow-wrap: break-word; }
        .el.text-box { display: flex; flex-direction: column; }
        .el img { width: 100%; height: 100%; object-fit: contain; display: block; }
        .el table { width: 100%; height: 100%; border-collapse: collapse; font-size: 13px; background: rgba(255,255,255,0.92); }
        .el td { border: 1px solid #CBD5E1; padding: 5px 8px; vertical-align: middle; color: #0F172A; }
        .fallback {
          width: 100%; height: 100%;
          padding: 54px 64px;
          display: flex; flex-direction: column; justify-content: center; gap: 14px;
          background: linear-gradient(135deg, #0F2354 0%, #004BE5 58%, #0284C7 100%);
          color: #FFFFFF;
        }
        .fb-kicker { font-size: 14px; font-weight: 800; color: #7DD3FC; letter-spacing: 1px; }
        .fb-title { font-size: 38px; font-weight: 800; line-height: 1.24; }
        .fb-body { font-size: 20px; line-height: 1.5; color: #E0F2FE; }
    """.trimIndent()

    private fun appendSlideCanvas(
        sb: StringBuilder,
        slide: PresentationSlide,
        media: Map<String, ByteArray>,
        baseW: Int,
        baseH: Int,
        idAttr: String,
        extraClass: String
    ) {
        val slideBgHex = slide.backgroundHex ?: "#FFFFFF"
        val darkSlideBg = slide.backgroundGradientCss == null && slide.backgroundImageKey == null && isDarkHex(slideBgHex)
        val defaultFg = if (darkSlideBg) "#F8FAFC" else "#0F172A"
        val slideBgCss = when {
            !slide.backgroundImageKey.isNullOrBlank() && media.containsKey(slide.backgroundImageKey) ->
                "background:$slideBgHex url('${mediaUrl(slide.backgroundImageKey)}') center/cover no-repeat"
            !slide.backgroundGradientCss.isNullOrBlank() ->
                "background:${slide.backgroundGradientCss}"
            else ->
                "background:$slideBgHex"
        }
        val clsAttr = if (extraClass.isNotBlank()) " class=\"$extraClass\"" else ""
        sb.append("<div$idAttr$clsAttr style=\"width:${baseW}px;height:${baseH}px;$slideBgCss;color:$defaultFg\">")

        if (slide.elements.isNotEmpty()) {
            for (el in slide.elements) {
                val leftPx = (el.leftFrac * baseW).roundToInt()
                val topPx = (el.topFrac * baseH).roundToInt()
                val wPx = (el.widthFrac * baseW).roundToInt().coerceAtLeast(4)
                val hPx = (el.heightFrac * baseH).roundToInt().coerceAtLeast(4)

                val styles = ArrayList<String>()
                styles.add("left:${leftPx}px")
                styles.add("top:${topPx}px")
                styles.add("width:${wPx}px")
                styles.add("height:${hPx}px")
                if (el.rotationDeg != 0f) {
                    styles.add("transform:rotate(${String.format(Locale.US, "%.1f", el.rotationDeg)}deg)")
                }

                val isArrowOrSvg = el.shapePreset in setOf("line", "straightConnector1", "rightArrow", "leftArrow", "upArrow", "downArrow", "triangle", "diamond")
                if (!isArrowOrSvg) {
                    if (!el.gradientCss.isNullOrBlank()) styles.add("background:${el.gradientCss}")
                    else if (!el.fillHex.isNullOrBlank()) styles.add("background:${el.fillHex}")
                    if (!el.borderHex.isNullOrBlank()) styles.add("border:${el.borderWidthPx}px solid ${el.borderHex}")
                    when (el.shapePreset) {
                        "roundRect" -> styles.add("border-radius:12px")
                        "ellipse", "oval" -> styles.add("border-radius:50%")
                        else -> if (!el.fillHex.isNullOrBlank() || !el.gradientCss.isNullOrBlank()) styles.add("border-radius:4px")
                    }
                }
                if (el.paragraphs.isNotEmpty()) {
                    styles.add("justify-content:${el.vAlign}")
                    styles.add("padding:${el.padTopPx}px ${el.padRightPx}px ${el.padBottomPx}px ${el.padLeftPx}px")
                }

                val cls = if (el.paragraphs.isNotEmpty()) "el text-box" else "el"
                sb.append("<div class=\"$cls\" style=\"${styles.joinToString(";")}\">")
                when {
                    el.imageKey != null && media.containsKey(el.imageKey) -> {
                        sb.append("<img src=\"${mediaUrl(el.imageKey)}\" alt=\"\"/>")
                    }
                    el.tableRows.isNotEmpty() -> {
                        sb.append("<table>")
                        for (row in el.tableRows) {
                            sb.append("<tr>")
                            for (cell in row) {
                                val cs = ArrayList<String>()
                                if (!cell.fillHex.isNullOrBlank()) cs.add("background:${cell.fillHex}")
                                if (!cell.textColorHex.isNullOrBlank()) cs.add("color:${cell.textColorHex}")
                                if (cell.bold) cs.add("font-weight:700")
                                cs.add("text-align:${cell.align}")
                                sb.append("<td")
                                if (cell.colSpan > 1) sb.append(" colspan=\"${cell.colSpan}\"")
                                if (cell.rowSpan > 1) sb.append(" rowspan=\"${cell.rowSpan}\"")
                                sb.append(" style=\"${cs.joinToString(";")}\">${escapeHtml(cell.text).replace("\n", "<br/>")}</td>")
                            }
                            sb.append("</tr>")
                        }
                        sb.append("</table>")
                    }
                    isArrowOrSvg && el.paragraphs.isEmpty() -> {
                        val fill = el.fillHex ?: "none"
                        val stroke = el.borderHex ?: el.fillHex ?: "#334155"
                        val sw = el.borderWidthPx.coerceIn(1f, 5f)
                        sb.append("<svg viewBox=\"0 0 100 100\" preserveAspectRatio=\"none\" style=\"width:100%;height:100%;display:block\">")
                        when (el.shapePreset) {
                            "line", "straightConnector1" -> sb.append("<line x1=\"0\" y1=\"50\" x2=\"100\" y2=\"50\" stroke=\"$stroke\" stroke-width=\"${sw * 3}\"/>")
                            "rightArrow" -> sb.append("<polygon points=\"0,30 68,30 68,10 100,50 68,90 68,70 0,70\" fill=\"$fill\" stroke=\"$stroke\" stroke-width=\"2\"/>")
                            "leftArrow" -> sb.append("<polygon points=\"100,30 32,30 32,10 0,50 32,90 32,70 100,70\" fill=\"$fill\" stroke=\"$stroke\" stroke-width=\"2\"/>")
                            "upArrow" -> sb.append("<polygon points=\"30,100 30,32 10,32 50,0 90,32 70,32 70,100\" fill=\"$fill\" stroke=\"$stroke\" stroke-width=\"2\"/>")
                            "downArrow" -> sb.append("<polygon points=\"30,0 30,68 10,68 50,100 90,68 70,68 70,0\" fill=\"$fill\" stroke=\"$stroke\" stroke-width=\"2\"/>")
                            "triangle" -> sb.append("<polygon points=\"50,4 96,96 4,96\" fill=\"$fill\" stroke=\"$stroke\" stroke-width=\"2\"/>")
                            "diamond" -> sb.append("<polygon points=\"50,4 96,50 50,96 4,50\" fill=\"$fill\" stroke=\"$stroke\" stroke-width=\"2\"/>")
                        }
                        sb.append("</svg>")
                    }
                    else -> {
                        val boxDark = el.fillHex?.let { isDarkHex(it) } == true
                        for (p in el.paragraphs) {
                            val pStyles = ArrayList<String>()
                            pStyles.add("text-align:${p.align}")
                            if (p.spaceBeforePt > 0.5f) pStyles.add("margin-top:${(p.spaceBeforePt * 1.2f).roundToInt()}px")
                            pStyles.add("margin-bottom:${(p.spaceAfterPt * 1.2f).roundToInt()}px")
                            val lh = p.lineSpacingMult ?: 1.22f
                            pStyles.add("line-height:${String.format(Locale.US, "%.2f", lh)}")
                            if (!p.fontFamily.isNullOrBlank()) pStyles.add("font-family:${buildFontStack(p.fontFamily)}")
                            if (p.level > 0) pStyles.add("padding-left:${p.level * 18}px")

                            if (p.runs.isNotEmpty()) {
                                sb.append("<div style=\"${pStyles.joinToString(";")}\">")
                                if (p.bulletChar.isNotEmpty()) {
                                    val bPx = ((p.fontSizePt ?: 16f) * 1.28f).coerceIn(11f, 64f).roundToInt()
                                    val bCol = p.colorHex ?: if (boxDark) "#FFFFFF" else null
                                    val bStyle = buildString {
                                        append("font-size:${bPx}px;")
                                        if (!bCol.isNullOrBlank()) append("color:$bCol;")
                                    }
                                    sb.append("<span style=\"$bStyle\">${escapeHtml(p.bulletChar)}</span>")
                                }
                                for (run in p.runs) {
                                    val rStyles = ArrayList<String>()
                                    if (run.bold) rStyles.add("font-weight:700")
                                    if (run.italic) rStyles.add("font-style:italic")
                                    if (run.underline) rStyles.add("text-decoration:underline")
                                    val txtColor = run.colorHex ?: if (boxDark) "#FFFFFF" else null
                                    if (!txtColor.isNullOrBlank()) rStyles.add("color:$txtColor")
                                    val pxSize = ((run.fontSizePt ?: p.fontSizePt ?: 16f) * 1.28f).coerceIn(10f, 72f).roundToInt()
                                    rStyles.add("font-size:${pxSize}px")
                                    if (!run.fontFamily.isNullOrBlank()) {
                                        rStyles.add("font-family:${buildFontStack(run.fontFamily)}")
                                    }
                                    sb.append("<span style=\"${rStyles.joinToString(";")}\">${escapeHtml(run.text).replace("\n", "<br/>")}</span>")
                                }
                                sb.append("</div>")
                            } else {
                                if (p.isBold) pStyles.add("font-weight:700")
                                if (p.isItalic) pStyles.add("font-style:italic")
                                val txtColor = p.colorHex ?: if (boxDark) "#FFFFFF" else null
                                if (!txtColor.isNullOrBlank()) pStyles.add("color:$txtColor")
                                val pxSize = ((p.fontSizePt ?: 16f) * 1.28f).coerceIn(10f, 72f).roundToInt()
                                pStyles.add("font-size:${pxSize}px")
                                sb.append("<div style=\"${pStyles.joinToString(";")}\">${escapeHtml(p.bulletChar + p.text).replace("\n", "<br/>")}</div>")
                            }
                        }
                    }
                }
                sb.append("</div>")
            }
        } else {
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

        sb.append("</div>")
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
        return regex.replace(escaped) { m -> "<mark class=\"dc-hit\">${m.value}</mark>" }
    }
}
