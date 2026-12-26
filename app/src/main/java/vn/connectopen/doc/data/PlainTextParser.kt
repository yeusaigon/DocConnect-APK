package vn.connectopen.doc.data

import java.io.InputStream
import java.nio.charset.Charset

object PlainTextParser {

    fun parse(
        inputStream: InputStream,
        title: String,
        format: DocFormat,
        sizeBytes: Long
    ): ParsedDocument.PlainTextDocument {
        val bytes = inputStream.readBytes()
        val text = decodeText(bytes)
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        return ParsedDocument.PlainTextDocument(
            title = title,
            format = format,
            sizeBytes = sizeBytes,
            lines = lines,
            isMarkdown = format == DocFormat.MARKDOWN
        )
    }

    private fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE"))
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
            }
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        return String(bytes, Charsets.UTF_8)
    }
}
