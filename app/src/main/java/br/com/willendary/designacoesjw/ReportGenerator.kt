package br.com.willendary.designacoesjw

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.Meeting
import br.com.willendary.designacoesjw.data.Privilege
import br.com.willendary.designacoesjw.data.SpecialDate
import br.com.willendary.designacoesjw.export.DocxReportGenerator
import br.com.willendary.designacoesjw.export.IcsExportHelper
import br.com.willendary.designacoesjw.export.PdfReportGenerator
import br.com.willendary.designacoesjw.export.ReportLayout
import br.com.willendary.designacoesjw.util.Datas
import java.io.File
import java.io.FileOutputStream
import java.time.YearMonth

object ReportGenerator {
    private const val TAG = "ReportGenerator"
    private const val MIME_PDF = "application/pdf"
    private const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private const val MIME_ICS = "text/calendar"
    private const val DOWNLOADS_SUBDIR = "Designações JW"

    fun sharePdf(
        context: Context,
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        layout: ReportLayout = ReportLayout.MONTHLY_GRID,
        specialDates: List<SpecialDate> = emptyList()
    ): Boolean = runCatching {
        val bytes = PdfReportGenerator.generatePdf(layout, month, meetings, brothers, privileges, specialDates)
        val fileName = layout.fileName(month, "pdf")
        val savedInDownloads = saveToDownloads(context, fileName, MIME_PDF, bytes)
        val cacheFile = writeCacheFile(context, fileName, bytes)
        if (savedInDownloads) {
            Toast.makeText(context, "PDF salvo em Downloads/$DOWNLOADS_SUBDIR/$fileName", Toast.LENGTH_SHORT).show()
        }
        shareFile(context, cacheFile, MIME_PDF, "Exportar PDF")
        true
    }.onFailure { e ->
        Log.e(TAG, "Falha ao exportar PDF", e)
        Toast.makeText(context, "Não foi possível gerar o PDF: ${e.message ?: "erro inesperado"}", Toast.LENGTH_LONG).show()
    }.getOrDefault(false)

    fun shareDocx(
        context: Context,
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        layout: ReportLayout = ReportLayout.MONTHLY_GRID,
        specialDates: List<SpecialDate> = emptyList()
    ): Boolean = runCatching {
        val bytes = DocxReportGenerator.generateDocx(layout, month, meetings, brothers, privileges, specialDates)
        val fileName = layout.fileName(month, "docx")
        val savedInDownloads = saveToDownloads(context, fileName, MIME_DOCX, bytes)
        val cacheFile = writeCacheFile(context, fileName, bytes)
        if (savedInDownloads) {
            Toast.makeText(context, "Documento salvo em Downloads/$DOWNLOADS_SUBDIR/$fileName", Toast.LENGTH_SHORT).show()
        }
        shareFile(context, cacheFile, MIME_DOCX, "Exportar Documento Word (.docx)")
        true
    }.onFailure { e ->
        Log.e(TAG, "Falha ao exportar DOCX", e)
        Toast.makeText(context, "Não foi possível gerar o documento: ${e.message ?: "erro inesperado"}", Toast.LENGTH_LONG).show()
    }.getOrDefault(false)

    fun shareIcs(
        context: Context,
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>
    ): Boolean = runCatching {
        val ics = IcsExportHelper.generateIcs(meetings, brothers, privileges)
        val fileName = "designacoes-${month.year}-${month.monthValue.toString().padStart(2, '0')}.ics"
        val cacheFile = writeCacheFile(context, fileName, ics.toByteArray(Charsets.UTF_8))
        shareFile(context, cacheFile, MIME_ICS, "Exportar Calendário (.ics)")
        true
    }.onFailure { e ->
        Log.e(TAG, "Falha ao exportar ICS", e)
        Toast.makeText(context, "Não foi possível exportar o calendário: ${e.message ?: "erro inesperado"}", Toast.LENGTH_LONG).show()
    }.getOrDefault(false)

    /**
     * Imprime diretamente usando o serviço nativo de impressão do Android (PrintManager)
     * com o PDF vetorial gerado por [PdfReportGenerator]. Também permite "Salvar como PDF"
     * nativamente no diálogo do sistema.
     */
    fun printPdf(
        context: Context,
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        layout: ReportLayout = ReportLayout.MONTHLY_GRID,
        specialDates: List<SpecialDate> = emptyList()
    ): Boolean = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Serviço de impressão indisponível neste aparelho.")
        val bytes = PdfReportGenerator.generatePdf(layout, month, meetings, brothers, privileges, specialDates)
        val jobName = when (layout) {
            ReportLayout.BROTHERS_LIST -> "Designações JW — Lista de Irmãos"
            else -> "Designações JW — ${layout.label} (${Datas.mesEAno(month)})"
        }
        val mediaSize = if (layout.isLandscape) {
            PrintAttributes.MediaSize.ISO_A4.asLandscape()
        } else {
            PrintAttributes.MediaSize.ISO_A4
        }
        printManager.print(
            jobName,
            PdfBytesPrintAdapter(bytes, layout.fileName(month, "pdf")),
            PrintAttributes.Builder()
                .setMediaSize(mediaSize)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .build()
        )
        true
    }.onFailure { e ->
        Log.e(TAG, "Falha ao imprimir", e)
        Toast.makeText(context, "Não foi possível abrir a impressão: ${e.message ?: "erro inesperado"}", Toast.LENGTH_LONG).show()
    }.getOrDefault(false)

    private fun writeCacheFile(context: Context, fileName: String, bytes: ByteArray): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        return File(dir, fileName).apply { writeBytes(bytes) }
    }

    /**
     * Salva cópia em Downloads/Designações JW no Android 10+ via MediaStore (sem exigir
     * permissão de armazenamento). Em falhas, retorna false sem interromper o compartilhamento.
     */
    private fun saveToDownloads(context: Context, fileName: String, mime: String, bytes: ByteArray): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_SUBDIR")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            try {
                resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Fluxo de saída nulo")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }.onFailure { Log.w(TAG, "Não foi possível salvar cópia em Downloads", it) }.getOrDefault(false)
    }

    private fun shareFile(context: Context, file: File, mime: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
    }

    private class PdfBytesPrintAdapter(
        private val pdfBytes: ByteArray,
        private val documentName: String
    ) : PrintDocumentAdapter() {

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(documentName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return
            }
            try {
                FileOutputStream(destination.fileDescriptor).use { out ->
                    out.write(pdfBytes)
                    out.flush()
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                Log.e(TAG, "Falha ao gravar PDF para impressão", e)
                callback.onWriteFailed(e.message)
            }
        }
    }
}
