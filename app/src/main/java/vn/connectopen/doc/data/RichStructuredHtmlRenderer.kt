package vn.connectopen.doc.data

import java.util.Locale
import kotlin.math.roundToInt

object RichStructuredHtmlRenderer {

    fun renderStructuredHtml(
        doc: ParsedDocument.StructuredTextDocument,
        darkCanvas: Boolean,
        sepiaCanvas: Boolean,
        initialViewMode: String = if (doc.supportsDualView && doc.rows.isNotEmpty()) "table" else "code",
        fontSizeSp: Float = 14.5f,
        searchQuery: String = "",
        printMode: Boolean = false
    ): String {
        val effectiveDark = darkCanvas && !printMode
        val bg = when {
            effectiveDark -> "#0B111E"
            sepiaCanvas && !printMode -> "#FBF6EC"
            else -> "#F4F7FC"
        }
        val cardBg = when {
            effectiveDark -> "#111A2E"
            sepiaCanvas && !printMode -> "#FFFDF7"
            else -> "#FFFFFF"
        }
        val textCol = if (effectiveDark) "#E2E8F0" else "#0F172A"
        val mutedCol = if (effectiveDark) "#94A3B8" else "#475569"
        val borderCol = if (effectiveDark) "#22304C" else "#DCE6F5"
        val sectionBg = if (effectiveDark) "#162442" else "#EEF4FF"
        val accentCol = if (effectiveDark) "#38BDF8" else "#004BE5"
        val fontScale = (fontSizeSp / 14.5f).coerceIn(0.8f, 2.0f)

        val sb = StringBuilder(8192)
        sb.append(
            """
            <!DOCTYPE html><html><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
            <style>
              :root { --dc-scale: ${String.format(Locale.US, "%.2f", fontScale)}; }
              * { box-sizing: border-box; }
              html, body {
                margin: 0; padding: 0; background: $bg; color: $textCol;
                font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                font-size: calc(14px * var(--dc-scale)); line-height: 1.48;
                word-wrap: break-word; overflow-wrap: break-word;
              }
              body.theme-light { background: #F4F7FC; color: #0F172A; }
              body.theme-sepia { background: #FBF6EC; color: #2B2118; }
              body.theme-dark { background: #0B111E; color: #E2E8F0; }
              .wrap { max-width: 900px; margin: 0 auto; padding: ${if (printMode) "10px 0" else "112px 12px 44px 12px"}; }
              .summary-card {
                background: $cardBg; border: 1px solid $borderCol; border-radius: 14px;
                padding: 13px 15px; margin-bottom: 12px;
              }
              body.theme-dark .summary-card, body.theme-dark .table-card, body.theme-dark .code-card {
                background: #111A2E; border-color: #22304C;
              }
              body.theme-sepia .summary-card, body.theme-sepia .table-card, body.theme-sepia .code-card {
                background: #FFFDF7; border-color: #E5D9C3;
              }
              .summary-title { font-size: 1.05em; font-weight: 800; color: $accentCol; margin-bottom: 8px; }
              .badges { display: flex; flex-wrap: wrap; gap: 7px; }
              .badge {
                background: $sectionBg; border: 1px solid $borderCol; border-radius: 9px;
                padding: 5px 10px; font-size: 0.88em;
              }
              .badge b { color: $mutedCol; font-weight: 600; margin-right: 4px; }
              .table-card {
                background: $cardBg; border: 1px solid $borderCol; border-radius: 14px; overflow: hidden;
              }
              table.kv { width: 100%; border-collapse: collapse; table-layout: fixed; }
              table.kv tr { border-bottom: 1px solid $borderCol; }
              table.kv tr:last-child { border-bottom: none; }
              table.kv tr.sec { background: $sectionBg; }
              body.theme-dark table.kv tr.sec { background: #162442; }
              table.kv td { padding: 8px 11px; vertical-align: top; }
              table.kv td.k { width: 38%; font-weight: 700; color: $mutedCol; }
              table.kv td.v { width: 62%; font-weight: 500; }
              table.kv tr.sec td { font-weight: 800; color: $accentCol; }
              .code-card {
                background: $cardBg; border: 1px solid $borderCol; border-radius: 14px;
                padding: 12px; overflow-x: auto;
                font-family: 'Cousine', ui-monospace, SFMono-Regular, Menlo, monospace;
                font-size: calc(12.8px * var(--dc-scale)); line-height: 1.55;
              }
              .code-line { display: flex; gap: 10px; white-space: pre-wrap; word-break: break-word; }
              .ln { color: #94A3B8; user-select: none; min-width: 32px; text-align: right; flex-shrink: 0; }
              .tok-tag { color: #004BE5; font-weight: 700; }
              .tok-attr { color: #D97706; }
              .tok-str { color: #059669; }
              .tok-num { color: #7C3AED; }
              body.theme-dark .tok-tag { color: #60A5FA; }
              body.theme-dark .tok-attr { color: #FBBF24; }
              body.theme-dark .tok-str { color: #34D399; }
              body.theme-dark .tok-num { color: #C084FC; }
              mark.dc-hit { background: #FDE047; color: #111827; padding: 0 2px; border-radius: 2px; font-weight: 700; }
              mark.dc-hit.active { background: #FB923C; color: #FFFFFF; outline: 2px solid #EA580C; }
              ${WebEngineBridgeJs.TTS_AND_POINTER_CSS}
              .hidden { display: none; }
              @media print {
                @page { size: A4 portrait; margin: 14mm; }
                html, body { background: #FFFFFF !important; color: #0F172A !important; }
                .wrap { max-width: none; padding: 0 !important; }
              }
            </style>
            </head>
            <body class="${if (effectiveDark) "theme-dark" else if (sepiaCanvas) "theme-sepia" else "theme-light"}">
            <div class="wrap">
            """.trimIndent()
        )

        if (!doc.summaryTitle.isNullOrBlank() || doc.summaryBadges.isNotEmpty()) {
            sb.append("<div class=\"summary-card\">")
            if (!doc.summaryTitle.isNullOrBlank()) {
                sb.append("<div class=\"summary-title\">${escapeHtml(doc.summaryTitle)}</div>")
            }
            if (doc.summaryBadges.isNotEmpty()) {
                sb.append("<div class=\"badges\">")
                doc.summaryBadges.forEach { (k, v) ->
                    sb.append("<div class=\"badge\"><b>${escapeHtml(k)}:</b><span>${highlightSearch(escapeHtml(v), searchQuery)}</span></div>")
                }
                sb.append("</div>")
            }
            sb.append("</div>")
        }

        val showTableInitially = initialViewMode == "table" && doc.rows.isNotEmpty()
        sb.append("<div id=\"tableView\" class=\"table-card${if (showTableInitially) "" else " hidden"}\">")
        if (doc.rows.isNotEmpty()) {
            sb.append("<table class=\"kv\">")
            doc.rows.forEach { row ->
                val padPx = row.depth * 12 + 11
                if (row.isSection) {
                    sb.append("<tr class=\"sec\"><td colspan=\"2\" style=\"padding-left:${padPx}px\">${highlightSearch(escapeHtml(row.key), searchQuery)}</td></tr>")
                } else {
                    sb.append("<tr><td class=\"k\" style=\"padding-left:${padPx}px\">${highlightSearch(escapeHtml(row.key), searchQuery)}</td><td class=\"v\">${highlightSearch(escapeHtml(row.value), searchQuery)}</td></tr>")
                }
            }
            sb.append("</table>")
        }
        sb.append("</div>")

        sb.append("<div id=\"codeView\" class=\"code-card${if (showTableInitially) " hidden" else ""}\">")
        val srcLines = doc.prettySource.lines()
        srcLines.forEachIndexed { idx, line ->
            val highlightedLine = if (searchQuery.isNotBlank()) {
                highlightSearch(escapeHtml(line), searchQuery)
            } else {
                syntaxHighlightLine(line, doc.format)
            }
            sb.append("<div class=\"code-line\"><span class=\"ln\">${idx + 1}</span><span>$highlightedLine</span></div>")
        }
        sb.append("</div>")

        sb.append(commonDocBridgeScript(printMode))
        sb.append(
            """
            <script>
              window.setViewMode = function(mode) {
                var tv = document.getElementById('tableView');
                var cv = document.getElementById('codeView');
                if (tv && cv) {
                  if (mode === 'table' && tv.innerHTML.trim().length > 0) {
                    tv.classList.remove('hidden'); cv.classList.add('hidden');
                  } else {
                    tv.classList.add('hidden'); cv.classList.remove('hidden');
                  }
                }
              };
            </script>
            </div></body></html>
            """.trimIndent()
        )
        return sb.toString()
    }

    fun renderWebHtml(
        doc: ParsedDocument.WebHtmlDocument,
        darkCanvas: Boolean,
        sepiaCanvas: Boolean,
        fontSizeSp: Float = 15f,
        searchQuery: String = "",
        printMode: Boolean = false
    ): String {
        val effectiveDark = darkCanvas && !printMode
        val bg = when {
            effectiveDark -> "#0B111E"
            sepiaCanvas && !printMode -> "#FBF6EC"
            else -> "#FFFFFF"
        }
        val textCol = if (effectiveDark) "#E2E8F0" else "#0F172A"
        val cardBg = if (effectiveDark) "#111A2E" else "#F4F7FC"
        val borderCol = if (effectiveDark) "#22304C" else "#DCE6F5"
        val scale = (fontSizeSp / 15f).coerceIn(0.8f, 2.0f)

        val headerHtml = if (doc.headers.isNotEmpty()) {
            buildString {
                append("<div style=\"background:$cardBg;border:1px solid $borderCol;border-radius:12px;padding:12px 14px;margin-bottom:14px;\">")
                doc.headers.forEach { (k, v) ->
                    append("<div style=\"margin:3px 0;\"><b style=\"opacity:0.75\">${escapeHtml(k)}:</b> ${escapeHtml(v)}</div>")
                }
                append("</div>")
            }
        } else ""

        return """
            <!DOCTYPE html><html><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
            <style>
              :root { --dc-scale: ${String.format(Locale.US, "%.2f", scale)}; }
              * { box-sizing: border-box; max-width: 100%; }
              html, body {
                margin: 0; padding: 0; background: $bg; color: $textCol;
                font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                font-size: calc(15px * var(--dc-scale)); line-height: 1.55;
                word-wrap: break-word; overflow-wrap: break-word;
              }
              body.theme-light { background: #FFFFFF; color: #0F172A; }
              body.theme-sepia { background: #FBF6EC; color: #2B2118; }
              body.theme-dark { background: #0B111E; color: #E2E8F0; }
              .wrap { max-width: 860px; margin: 0 auto; padding: ${if (printMode) "10px 0" else "78px 16px 40px 16px"}; }
              img { max-width: 100% !important; height: auto !important; border-radius: 6px; }
              svg { max-width: 100% !important; height: auto !important; }
              table { border-collapse: collapse; width: 100%; overflow-x: auto; display: block; }
              td, th { border: 1px solid $borderCol; padding: 6px 8px; }
              pre, code { white-space: pre-wrap; word-break: break-word; }
              mark.dc-hit { background: #FDE047; color: #111827; padding: 0 2px; border-radius: 2px; font-weight: 700; }
              mark.dc-hit.active { background: #FB923C; color: #FFFFFF; }
              ${WebEngineBridgeJs.TTS_AND_POINTER_CSS}
              @media print { @page { size: A4 portrait; margin: 14mm; } html, body { background: #FFFFFF !important; color: #0F172A !important; } .wrap { padding: 0 !important; } }
            </style>
            ${commonDocBridgeScript(printMode)}
            </head>
            <body class="${if (effectiveDark) "theme-dark" else if (sepiaCanvas) "theme-sepia" else "theme-light"}">
            <div class="wrap">
            $headerHtml
            <div id="htmlRoot">${highlightSearchInBody(doc.htmlBody, searchQuery)}</div>
            </div></body></html>
        """.trimIndent()
    }

    fun renderEpubChapterHtml(
        chapter: EpubChapter,
        bookTitle: String,
        author: String,
        darkCanvas: Boolean,
        sepiaCanvas: Boolean,
        fontSizeSp: Float = 16f,
        searchQuery: String = "",
        printMode: Boolean = false
    ): String {
        val effectiveDark = darkCanvas && !printMode
        val bg = when {
            effectiveDark -> "#0B111E"
            sepiaCanvas && !printMode -> "#FBF6EC"
            else -> "#FFFFFF"
        }
        val textCol = if (effectiveDark) "#E2E8F0" else "#1E293B"
        val mutedCol = if (effectiveDark) "#94A3B8" else "#64748B"
        val scale = (fontSizeSp / 16f).coerceIn(0.8f, 2.0f)

        return """
            <!DOCTYPE html><html><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
            <style>
              :root { --dc-scale: ${String.format(Locale.US, "%.2f", scale)}; }
              * { box-sizing: border-box; max-width: 100%; }
              html, body {
                margin: 0; padding: 0; background: $bg; color: $textCol;
                font-family: 'Tinos', Georgia, 'Times New Roman', serif;
                font-size: calc(17px * var(--dc-scale)); line-height: 1.72;
              }
              body.theme-light { background: #FFFFFF; color: #1E293B; }
              body.theme-sepia { background: #FBF6EC; color: #2B2118; }
              body.theme-dark { background: #0B111E; color: #E2E8F0; }
              .reader { max-width: 720px; margin: 0 auto; padding: ${if (printMode) "10px 0" else "78px 20px 84px 20px"}; }
              .ch-meta { font-family: -apple-system, sans-serif; font-size: 0.72em; color: $mutedCol; text-transform: uppercase; letter-spacing: 0.6px; margin-bottom: 6px; }
              .ch-title { font-family: -apple-system, sans-serif; font-size: 1.35em; font-weight: 800; margin: 0 0 18px 0; line-height: 1.3; }
              p { margin: 0 0 12px 0; text-align: justify; }
              img { max-width: 100% !important; height: auto !important; display: block; margin: 14px auto; border-radius: 6px; }
              svg { max-width: 100% !important; height: auto !important; }
              mark.dc-hit { background: #FDE047; color: #111827; padding: 0 2px; border-radius: 2px; font-weight: 700; }
              mark.dc-hit.active { background: #FB923C; color: #FFFFFF; }
              ${WebEngineBridgeJs.TTS_AND_POINTER_CSS}
              @media print { @page { size: A4 portrait; margin: 16mm 18mm; } html, body { background: #FFFFFF !important; color: #0F172A !important; } .reader { padding: 0 !important; } }
            </style>
            ${commonDocBridgeScript(printMode)}
            </head>
            <body class="${if (effectiveDark) "theme-dark" else if (sepiaCanvas) "theme-sepia" else "theme-light"}">
            <div class="reader">
              <div class="ch-meta">${escapeHtml(bookTitle)}${if (author.isNotBlank()) " · ${escapeHtml(author)}" else ""}</div>
              <h1 class="ch-title">${escapeHtml(chapter.title)}</h1>
              ${highlightSearchInBody(chapter.htmlBody, searchQuery)}
            </div></body></html>
        """.trimIndent()
    }

    fun renderEpubPrintHtml(doc: ParsedDocument.EpubDocument): String {
        val sb = StringBuilder(16_384)
        sb.append(
            """
            <!DOCTYPE html><html><head><meta charset="utf-8"/>
            <style>
              @page { size: A4 portrait; margin: 16mm 18mm; }
              body { font-family: 'Tinos', Georgia, serif; font-size: 11.5pt; line-height: 1.6; color: #0F172A; }
              .ch-break { page-break-before: always; break-before: page; }
              h2.ch-h { font-family: -apple-system, sans-serif; font-size: 15pt; margin-bottom: 10pt; }
              img { max-width: 100%; height: auto; display: block; margin: 10pt auto; }
            </style>
            ${commonDocBridgeScript(printMode = true)}
            </head><body>
            """.trimIndent()
        )
        doc.chapters.forEachIndexed { idx, ch ->
            sb.append("<section class=\"${if (idx > 0) "ch-break" else ""}\">")
            sb.append("<h2 class=\"ch-h\">${escapeHtml(ch.title)}</h2>")
            sb.append(ch.htmlBody)
            sb.append("</section>")
        }
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun commonDocBridgeScript(printMode: Boolean): String =
        """
        <script>
          let hits = [], activeHit = -1;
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
          window.setDocTheme = function(t) {
            document.body.classList.remove('theme-light','theme-sepia','theme-dark');
            document.body.classList.add('theme-' + (t || 'light'));
          };
          window.setFontScale = function(s) {
            document.documentElement.style.setProperty('--dc-scale', String(s || 1));
          };
          window.addEventListener('load', function() {
            hits = Array.prototype.slice.call(document.querySelectorAll('mark.dc-hit'));
            if (hits.length) focusHit(0); else reportHits();
            ${
                if (printMode) {
                    """
                    if (window.DocBridge && window.DocBridge.onPrintReady) {
                      requestAnimationFrame(function() {
                        window.DocBridge.onPrintReady(JSON.stringify({ totalWidth: 794, totalHeight: document.body.scrollHeight || 1123, pages: [] }));
                      });
                    }
                    """.trimIndent()
                } else ""
            }
          });
        </script>
        ${if (!printMode) "<script>${WebEngineBridgeJs.buildScript("document.getElementById('htmlRoot') || document.querySelector('.reader') || document.querySelector('.wrap')")}</script>" else ""}
        """.trimIndent()

    private fun syntaxHighlightLine(line: String, format: DocFormat): String {
        val esc = escapeHtml(line)
        return when (format) {
            DocFormat.XML -> esc
                .replace(Regex("(&lt;/?[A-Za-z0-9_.:-]+)"), "<span class=\"tok-tag\">$1</span>")
                .replace(Regex("([A-Za-z0-9_:-]+)=&quot;([^&]*)&quot;"), "<span class=\"tok-attr\">$1</span>=<span class=\"tok-str\">&quot;$2&quot;</span>")
            DocFormat.JSON -> esc
                .replace(Regex("&quot;([^&]+)&quot;\\s*:"), "<span class=\"tok-tag\">&quot;$1&quot;</span>:")
                .replace(Regex(":\\s*&quot;([^&]*)&quot;"), ": <span class=\"tok-str\">&quot;$1&quot;</span>")
                .replace(Regex(":\\s*(-?\\d+(?:\\.\\d+)?)"), ": <span class=\"tok-num\">$1</span>")
            else -> esc
        }
    }

    private fun highlightSearch(escaped: String, query: String): String {
        val q = query.trim()
        if (q.isEmpty()) return escaped
        val regex = Regex(Regex.escape(escapeHtml(q)), RegexOption.IGNORE_CASE)
        return regex.replace(escaped) { "<mark class=\"dc-hit\">${it.value}</mark>" }
    }

    private fun highlightSearchInBody(html: String, query: String): String {
        val q = query.trim()
        if (q.isEmpty()) return html
        val needle = Regex.escape(q)
        val regex = Regex("(?![^<]*>)$needle", RegexOption.IGNORE_CASE)
        return regex.replace(html) { "<mark class=\"dc-hit\">${it.value}</mark>" }
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
