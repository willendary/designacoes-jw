package br.com.willendary.designacoesjw.export

import br.com.willendary.designacoesjw.data.Assignment
import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.BrotherRole
import br.com.willendary.designacoesjw.data.Meeting
import br.com.willendary.designacoesjw.data.MeetingType
import br.com.willendary.designacoesjw.data.Privilege
import br.com.willendary.designacoesjw.data.ProgramAssignment
import br.com.willendary.designacoesjw.data.ProgramItem
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.YearMonth
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PdfAndDocxReportGeneratorTest {

    private val privileges = listOf(
        Privilege(1, "Som", quantity = 1),
        Privilege(2, "Indicador", quantity = 2),
        Privilege(3, "Microfone", quantity = 2)
    )

    private val brothers = listOf(
        Brother(1, "João Conceição", "11999990001", privileges = setOf(1, 2), role = BrotherRole.MINISTERIAL_SERVANT),
        Brother(2, "Pedro Aprendiz", "11999990002", privileges = setOf(2, 3), baptized = false, trainee = true),
        Brother(3, "André & Companhia <Teste>", privileges = setOf(1, 2, 3), role = BrotherRole.ELDER)
    )

    private val meetings = listOf(
        Meeting(
            id = 1,
            date = "02/12/2026",
            type = MeetingType.MIDWEEK.label,
            assignments = listOf(Assignment(1, 1), Assignment(2, 2), Assignment(2, 3)),
            theme = "ISAÍAS 1–3",
            program = listOf(
                ProgramItem("Tesouros da Palavra de Deus", 1, "Joias espirituais", 10),
                ProgramItem("Faça seu melhor no ministério", 2, "Iniciando conversas", 4)
            ),
            programAssignments = listOf(ProgramAssignment(1, listOf(1)), ProgramAssignment(2, listOf(2, 3)))
        ),
        Meeting(
            id = 2,
            date = "05/12/2026",
            type = MeetingType.WEEKEND.label,
            assignments = listOf(Assignment(1, 3))
        )
    )

    @Test
    fun geraPdfValidoParaTodosOsFormatosEPaginacao() {
        val month = YearMonth.of(2026, 12)
        val hoje = LocalDate.of(2026, 12, 6)

        ReportLayout.entries.forEach { layout ->
            val bytes = PdfReportGenerator.generatePdf(
                layout = layout,
                month = month,
                meetings = meetings,
                brothers = brothers,
                privileges = privileges,
                hoje = hoje
            )
            val text = String(bytes, StandardCharsets.ISO_8859_1)
            assertTrue(text.startsWith("%PDF-1.4\n"), "Cabeçalho PDF inválido para $layout")
            assertTrue(text.contains("xref\n"), "Tabela xref ausente para $layout")
            assertTrue(text.contains("startxref\n"), "startxref ausente para $layout")
            assertTrue(text.trimEnd().endsWith("%%EOF"), "Rodapé %%EOF ausente para $layout")
            assertTrue(text.contains("/WinAnsiEncoding"), "WinAnsiEncoding ausente para $layout")
            assertTrue(text.contains("06/12/2026"), "Data de geração ausente para $layout")
        }
    }

    @Test
    fun geraPdfComMultiplasPaginasQuandoHaMuitosRegistros() {
        val manyBrothers = (1L..60L).map { id ->
            Brother(id, "Irmão Número $id Sobrenome Extenso", "119888800$id", privileges = setOf(1, 2, 3))
        }
        val bytes = PdfReportGenerator.generateBrothersListPdf(manyBrothers, privileges, LocalDate.of(2026, 12, 6))
        val text = String(bytes, StandardCharsets.ISO_8859_1)
        assertTrue(text.contains("P\\341gina 2 de"), "Esperava paginação com pelo menos 2 páginas")
    }

    @Test
    fun geraDocxValidoComXmlBemFormadoParaTodosOsFormatos() {
        val month = YearMonth.of(2026, 12)
        val hoje = LocalDate.of(2026, 12, 6)
        val requiredEntries = setOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "word/_rels/document.xml.rels",
            "word/styles.xml",
            "word/document.xml"
        )

        val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }

        ReportLayout.entries.forEach { layout ->
            val bytes = DocxReportGenerator.generateDocx(
                layout = layout,
                month = month,
                meetings = meetings,
                brothers = brothers,
                privileges = privileges,
                hoje = hoje
            )

            val entries = mutableMapOf<String, String>()
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entries[entry.name] = zis.readBytes().toString(StandardCharsets.UTF_8)
                    zis.closeEntry()
                }
            }

            assertEquals(requiredEntries, entries.keys, "Entradas ZIP inválidas para $layout")

            // Valida que todos os XMLs são bem formados
            entries.forEach { (name, xml) ->
                val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
                assertNotNull(doc.documentElement, "XML inválido em $name ($layout)")
            }

            val documentXml = entries.getValue("word/document.xml")
            assertTrue(documentXml.contains("João Conceição"), "Nome com acentos ausente em $layout")
            assertTrue(documentXml.contains("André &amp; Companhia &lt;Teste&gt;"), "Escape XML falhou em $layout")
            if (layout.isLandscape) {
                assertTrue(documentXml.contains("w:orient=\"landscape\""), "Quadro do mês deveria ser paisagem")
            } else {
                assertTrue(!documentXml.contains("w:orient=\"landscape\""), "$layout deveria ser retrato")
            }
        }
    }

    @Test
    fun nomesDeArquivosSeguemFormatoEsperado() {
        val month = YearMonth.of(2026, 12)
        assertEquals("quadro-designacoes-2026-12.pdf", ReportLayout.MONTHLY_GRID.fileName(month, "pdf"))
        assertEquals("lista-designacoes-2026-12.docx", ReportLayout.MEETING_LIST.fileName(month, ".docx"))
        assertEquals("lista-irmaos.pdf", ReportLayout.BROTHERS_LIST.fileName(month, "pdf"))
    }
}
