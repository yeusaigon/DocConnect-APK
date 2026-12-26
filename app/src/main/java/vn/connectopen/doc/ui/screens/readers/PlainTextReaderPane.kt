package vn.connectopen.doc.ui.screens.readers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors

@Composable
fun PlainTextReaderPane(
    lines: List<String>,
    isMarkdown: Boolean,
    legacyExtension: String?,
    surface: ReaderSurfaceColors,
    fontSizeSp: Float,
    searchQuery: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current

    SelectionContainer(modifier = modifier.fillMaxSize().background(surface.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (legacyExtension != null) {
                item(key = "legacy_banner") {
                    Surface(
                        modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth().padding(bottom = 8.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.badgeSlidesBg,
                        border = BorderStroke(1.dp, palette.badgeSlides.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.legacy_notice_title),
                                color = palette.badgeSlides,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.legacy_notice_body, ".$legacyExtension"),
                                color = surface.textPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            if (lines.isEmpty() || lines.all { it.isBlank() }) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.empty_doc_content),
                            color = surface.textSecondary,
                            fontSize = 15.sp
                        )
                    }
                }
            } else {
                items(lines) { rawLine ->
                    val displayLine = remember(rawLine, isMarkdown) {
                        if (isMarkdown) formatMarkdownLine(rawLine) else rawLine
                    }
                    val headingBoost = when {
                        isMarkdown && rawLine.startsWith("# ") -> 6f
                        isMarkdown && rawLine.startsWith("## ") -> 4f
                        isMarkdown && rawLine.startsWith("### ") -> 2f
                        else -> 0f
                    }
                    val isCode = isMarkdown && (rawLine.startsWith("    ") || rawLine.startsWith("```"))
                    val annotated = remember(displayLine, searchQuery, headingBoost) {
                        highlightTextLine(displayLine, searchQuery, isBold = headingBoost > 0f)
                    }
                    Text(
                        text = annotated,
                        color = surface.textPrimary,
                        fontSize = (fontSizeSp + headingBoost).sp,
                        lineHeight = ((fontSizeSp + headingBoost) * 1.45f).sp,
                        fontFamily = if (isCode) FontFamily.Monospace else FontFamily.Default,
                        modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun formatMarkdownLine(line: String): String {
    val trimmed = line.trimStart()
    return when {
        trimmed.startsWith("### ") -> trimmed.removePrefix("### ")
        trimmed.startsWith("## ") -> trimmed.removePrefix("## ")
        trimmed.startsWith("# ") -> trimmed.removePrefix("# ")
        trimmed.startsWith("- ") -> "• ${trimmed.removePrefix("- ")}"
        trimmed.startsWith("* ") -> "• ${trimmed.removePrefix("* ")}"
        else -> line
    }
}

private fun highlightTextLine(text: String, query: String, isBold: Boolean): AnnotatedString =
    buildAnnotatedString {
        append(text)
        if (isBold) addStyle(SpanStyle(fontWeight = FontWeight.Bold), 0, text.length)
        val needle = query.trim()
        if (needle.isNotEmpty()) {
            var idx = text.indexOf(needle, ignoreCase = true)
            while (idx >= 0) {
                addStyle(
                    SpanStyle(
                        background = Color(0xFFFACC15),
                        color = Color(0xFF111827),
                        fontWeight = FontWeight.Bold
                    ),
                    idx,
                    idx + needle.length
                )
                idx = text.indexOf(needle, idx + needle.length, ignoreCase = true)
            }
        }
    }
