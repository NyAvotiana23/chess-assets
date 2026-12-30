package io.github.nyavotiana23.chessassets.feature.tournament

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import kotlin.math.max

private const val MARGIN = 24f
private const val ROW = 18f
private const val TEXT = 10f
private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val PNG_SCALE = 2f
private const val MAX_PNG_ROWS = 400

/** Column widths in dp are used as points on paper. */
private val Table.width: Float get() = widths.sum() + 2 * MARGIN

private fun Canvas.drawTable(title: String, table: Table, rows: List<List<String>>) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = TEXT
    }
    val bold = Paint(paint).apply { typeface = Typeface.DEFAULT_BOLD }
    drawText(title, MARGIN, MARGIN + TEXT, Paint(bold).apply { textSize = TEXT * 1.4f })
    var y = MARGIN + 3 * ROW
    (listOf(table.headers) + rows).forEachIndexed { index, cells ->
        var x = MARGIN
        val style = if (index == 0) bold else paint
        cells.forEachIndexed { column, cell ->
            val width = table.widths[column].toFloat()
            val count = style.breakText(cell, true, width - 4, null)
            drawText(cell, 0, count, x, y, style)
            x += width
        }
        drawLine(MARGIN, y + 5, x, y + 5, Paint().apply { color = Color.LTGRAY })
        y += ROW
    }
}

/** A white image of the whole table. */
fun writePng(title: String, table: Table, output: OutputStream) {
    // Very long lists would not fit in a bitmap; the PDF has them all.
    val rows = table.rows.take(MAX_PNG_ROWS)
    val height = 2 * MARGIN + (rows.size + 3) * ROW
    val width = max(table.width, PAGE_WIDTH.toFloat())
    val bitmap = Bitmap.createBitmap((width * PNG_SCALE).toInt(), (height * PNG_SCALE).toInt(), Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawColor(Color.WHITE)
        scale(PNG_SCALE, PNG_SCALE)
        drawTable(title, table, rows)
    }
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
    bitmap.recycle()
}

/** A4 portrait, shrunk to the page width when the table is wider, as many pages as needed. */
fun writePdf(title: String, table: Table, output: OutputStream) {
    val scale = (PAGE_WIDTH / table.width).coerceAtMost(1f)
    val perPage = ((PAGE_HEIGHT / scale - 2 * MARGIN) / ROW).toInt() - 3
    val document = PdfDocument()
    table.rows.chunked(perPage).ifEmpty { listOf(emptyList()) }.forEachIndexed { index, rows ->
        val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create())
        page.canvas.scale(scale, scale)
        page.canvas.drawTable(title, table, rows)
        document.finishPage(page)
    }
    document.writeTo(output)
    document.close()
}

/** A file name without characters a file system refuses. */
fun safeFileName(name: String): String = name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "tournament" }

/** Writes into the cache and returns a shareable content URI. */
fun exportFile(context: Context, fileName: String, write: (OutputStream) -> Unit): Uri {
    val file = File(File(context.cacheDir, "exports").apply { mkdirs() }, fileName)
    file.outputStream().use(write)
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

fun share(context: Context, uri: Uri, mimeType: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}
