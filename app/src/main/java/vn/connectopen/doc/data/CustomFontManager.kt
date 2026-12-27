package vn.connectopen.doc.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * 100% Offline, Play-compliant User Custom Font Manager (Tier 1 of the 3-tier font architecture).
 * - Imports user-owned .ttf / .otf / .woff2 font files into app-private filesDir/custom_fonts/
 * - Parses OpenType/TrueType binary 'name' table in pure Kotlin (zero native/external dependencies)
 *   to detect real Font Family (nameID=1) and Bold/Italic style (nameID=2)
 * - Generates dynamic @font-face CSS served over https://offline.docconnect.local/user-fonts/
 */
object CustomFontManager {

    private const val FONTS_DIR = "custom_fonts"
    private const val MAX_FONT_BYTES = 16L * 1024L * 1024L

    data class FontMetadata(
        val familyName: String,
        val weight: Int,
        val isItalic: Boolean
    )

    fun fontsDir(context: Context): File = File(context.filesDir, FONTS_DIR).apply { mkdirs() }

    fun listInstalledFonts(context: Context): List<CustomFontEntry> {
        val dir = fontsDir(context)
        val files = dir.listFiles()?.filter { it.isFile && isSupportedExtension(it.name) }.orEmpty()
        return files.sortedBy { it.name.lowercase(Locale.ROOT) }.mapNotNull { file ->
            runCatching {
                val bytes = file.readBytes()
                val meta = inspectFontMetadata(bytes, file.name)
                CustomFontEntry(
                    fileName = file.name,
                    familyName = meta.familyName,
                    weight = meta.weight,
                    isItalic = meta.isItalic,
                    sizeBytes = file.length()
                )
            }.getOrNull()
        }
    }

    suspend fun importFontUris(context: Context, uris: List<Uri>): List<CustomFontEntry> =
        withContext(Dispatchers.IO) {
            val dir = fontsDir(context)
            val imported = ArrayList<CustomFontEntry>()
            for (uri in uris) {
                runCatching {
                    val origName = queryDisplayName(context, uri)
                    val ext = origName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (ext !in setOf("ttf", "otf", "woff2")) return@runCatching

                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            total += r
                            if (total > MAX_FONT_BYTES) throw IllegalArgumentException("Font too large")
                            out.write(buf, 0, r)
                        }
                        out.toByteArray()
                    } ?: return@runCatching

                    if (!hasValidFontMagic(bytes)) return@runCatching

                    val safeBase = origName.substringBeforeLast('.')
                        .replace(Regex("[^A-Za-z0-9._\\-\\p{L} ]"), "_")
                        .trim()
                        .take(56)
                        .ifBlank { "font_${System.currentTimeMillis()}" }
                    val targetName = "$safeBase.$ext"
                    val target = File(dir, targetName)
                    FileOutputStream(target).use { it.write(bytes) }

                    val meta = inspectFontMetadata(bytes, targetName)
                    imported.add(
                        CustomFontEntry(
                            fileName = targetName,
                            familyName = meta.familyName,
                            weight = meta.weight,
                            isItalic = meta.isItalic,
                            sizeBytes = target.length()
                        )
                    )
                }
            }
            imported
        }

    fun deleteFont(context: Context, fileName: String): Boolean {
        if (fileName.contains("..") || fileName.contains('/') || fileName.contains('\\')) return false
        val target = File(fontsDir(context), fileName)
        return target.exists() && target.delete()
    }

    fun resolveFontFile(context: Context, fileName: String): File? {
        if (fileName.contains("..") || fileName.contains('/') || fileName.contains('\\')) return null
        val target = File(fontsDir(context), fileName)
        return target.takeIf { it.exists() && it.isFile && it.canRead() }
    }

    fun buildCustomFontsCss(entries: List<CustomFontEntry>): String {
        if (entries.isEmpty()) return "/* No user custom fonts installed */\n"
        val sb = StringBuilder()
        sb.append("/* User-installed local custom fonts (Tier 1 priority) */\n")
        for (entry in entries) {
            val encoded = URLEncoder.encode(entry.fileName, "UTF-8").replace("+", "%20")
            val formatStr = when (entry.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
                "otf" -> "opentype"
                "woff2" -> "woff2"
                else -> "truetype"
            }
            val safeFamily = entry.familyName.replace("'", "\\'")
            val style = if (entry.isItalic) "italic" else "normal"
            sb.append(
                "@font-face {\n" +
                    "  font-family: '$safeFamily';\n" +
                    "  font-weight: ${entry.weight};\n" +
                    "  font-style: $style;\n" +
                    "  font-display: swap;\n" +
                    "  src: url('https://offline.docconnect.local/user-fonts/$encoded') format('$formatStr');\n" +
                    "}\n"
            )
        }
        return sb.toString()
    }

    internal fun hasValidFontMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // TrueType (00 01 00 00), OpenType CFF (OTTO), Apple TrueType (true), WOFF2 (wOF2)
        val isTtf = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
        val isOtf = b0 == 'O'.code && b1 == 'T'.code && b2 == 'T'.code && b3 == 'O'.code
        val isMacTrue = b0 == 't'.code && b1 == 'r'.code && b2 == 'u'.code && b3 == 'e'.code
        val isWoff2 = b0 == 'w'.code && b1 == 'O'.code && b2 == 'F'.code && b3 == '2'.code
        return isTtf || isOtf || isMacTrue || isWoff2
    }

    internal fun inspectFontMetadata(bytes: ByteArray, fileName: String): FontMetadata {
        val parsed = parseSfntNameTable(bytes)
        val fallback = inferFromFileName(fileName)
        return if (parsed != null && parsed.familyName.isNotBlank()) {
            parsed
        } else {
            fallback
        }
    }

    /**
     * Pure-Kotlin binary parser for TrueType/OpenType 'name' table (nameID 1 = Family, nameID 2 = Subfamily).
     */
    internal fun parseSfntNameTable(bytes: ByteArray): FontMetadata? {
        if (bytes.size < 16) return null
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        val isSfnt = (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
            (b0 == 'O'.code && b1 == 'T'.code && b2 == 'T'.code && b3 == 'O'.code) ||
            (b0 == 't'.code && b1 == 'r'.code && b2 == 'u'.code && b3 == 'e'.code)
        if (!isSfnt) return null

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val numTables = buf.getShort(4).toInt() and 0xFFFF
        var nameTableOffset = -1
        var nameTableLength = 0
        for (i in 0 until numTables) {
            val recOff = 12 + i * 16
            if (recOff + 16 > bytes.size) break
            val tag = String(bytes, recOff, 4, Charsets.US_ASCII)
            if (tag == "name") {
                nameTableOffset = buf.getInt(recOff + 8)
                nameTableLength = buf.getInt(recOff + 12)
                break
            }
        }
        if (nameTableOffset < 0 || nameTableOffset + 6 > bytes.size) return null

        val count = buf.getShort(nameTableOffset + 2).toInt() and 0xFFFF
        val stringOffset = buf.getShort(nameTableOffset + 4).toInt() and 0xFFFF
        val storageBase = nameTableOffset + stringOffset

        var familyWin: String? = null
        var familyMac: String? = null
        var subWin: String? = null
        var subMac: String? = null

        for (i in 0 until count) {
            val r = nameTableOffset + 6 + i * 12
            if (r + 12 > bytes.size || r + 12 > nameTableOffset + nameTableLength) break
            val platformId = buf.getShort(r).toInt() and 0xFFFF
            val nameId = buf.getShort(r + 6).toInt() and 0xFFFF
            if (nameId != 1 && nameId != 2) continue
            val len = buf.getShort(r + 8).toInt() and 0xFFFF
            val off = buf.getShort(r + 10).toInt() and 0xFFFF
            val start = storageBase + off
            if (start < 0 || start + len > bytes.size || len <= 0) continue

            if (platformId == 3) {
                val decoded = String(bytes, start, len, Charsets.UTF_16BE).trim()
                if (decoded.isNotEmpty()) {
                    if (nameId == 1 && familyWin == null) familyWin = decoded
                    if (nameId == 2 && subWin == null) subWin = decoded
                }
            } else if (platformId == 1) {
                val decoded = String(bytes, start, len, Charsets.ISO_8859_1).trim()
                if (decoded.isNotEmpty()) {
                    if (nameId == 1 && familyMac == null) familyMac = decoded
                    if (nameId == 2 && subMac == null) subMac = decoded
                }
            }
        }

        val family = (familyWin ?: familyMac)?.trim().orEmpty()
        if (family.isBlank()) return null
        val sub = (subWin ?: subMac).orEmpty().lowercase(Locale.ROOT)
        val weight = when {
            sub.contains("bold") || sub.contains("heavy") || sub.contains("black") -> 700
            sub.contains("semibold") || sub.contains("demibold") || sub.contains("medium") -> 600
            else -> 400
        }
        val italic = sub.contains("italic") || sub.contains("oblique")
        return FontMetadata(familyName = family, weight = weight, isItalic = italic)
    }

    internal fun inferFromFileName(fileName: String): FontMetadata {
        val stem = fileName.substringBeforeLast('.').trim()
        val lower = stem.lowercase(Locale.ROOT)
        val isBold = lower.contains("bold") || lower.endsWith("bd") || lower.endsWith("b") && lower.length <= 8
        val isItalic = lower.contains("italic") || lower.contains("oblique") || lower.endsWith("bi") ||
            (lower.endsWith("i") && lower.length <= 8)

        val family = when {
            lower.startsWith("times") -> "Times New Roman"
            lower.startsWith("calibri") -> "Calibri"
            lower.startsWith("arial") -> "Arial"
            lower.startsWith("tahoma") -> "Tahoma"
            lower.startsWith("cambria") -> "Cambria"
            else -> stem
                .replace(Regex("[-_](BoldItalic|Bold|Italic|Regular|Medium|SemiBold)$", RegexOption.IGNORE_CASE), "")
                .replace('_', ' ')
                .trim()
                .ifBlank { stem }
        }
        return FontMetadata(familyName = family, weight = if (isBold) 700 else 400, isItalic = isItalic)
    }

    private fun isSupportedExtension(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("ttf", "otf", "woff2")
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx)
                }
            }
        }
        return name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "custom_font.ttf" }
            ?: "custom_font.ttf"
    }
}
