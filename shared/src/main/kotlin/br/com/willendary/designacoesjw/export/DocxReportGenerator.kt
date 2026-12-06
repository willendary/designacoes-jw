package br.com.willendary.designacoesjw.export

import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.Meeting
import br.com.willendary.designacoesjw.data.Privilege
import br.com.willendary.designacoesjw.data.SpecialDate
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import br.com.willendary.designacoesjw.util.Datas
import br.com.willendary.designacoesjw.util.TextOrder
import br.com.willendary.designacoesjw.util.TextoLimpo
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Gerador de documentos Word (.docx / OOXML) em Kotlin puro, sem dependências externas.
 *
 * Produz um pacote ZIP válido compatível com Microsoft Word, Google Docs e LibreOffice
 * Writer, tanto no Android quanto no Desktop.
 */
object DocxReportGenerator {

    private const val COLOR_NAVY = "1E3A8A"
    private const val COLOR_NAVY_SOFT = "EEF2FF"
    private const val COLOR_ROW_ALT = "F8FAFC"
    private const val COLOR_BORDER = "CBD5E1"
    private const val COLOR_TEXT = "1F2937"
    private const val COLOR_MUTED = "6B7280"
    private const val COLOR_ACCENT = "1565C0"
    private const val COLOR_DANGER = "B91C1C"
    private const val COLOR_WHITE = "FFFFFF"

    fun generateDocx(
        layout: ReportLayout,
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList(),
        hoje: LocalDate = LocalDate.now()
    ): ByteArray = when (layout) {
        ReportLayout.MONTHLY_GRID -> generateMonthlyGridDocx(month, meetings, brothers, privileges, specialDates, hoje)
        ReportLayout.MEETING_LIST -> generateMonthlyListDocx(month, meetings, brothers, privileges, specialDates, hoje)
        ReportLayout.BROTHERS_LIST -> generateBrothersListDocx(brothers, privileges, hoje)
    }

    fun generateMonthlyGridDocx(
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList(),
        hoje: LocalDate = LocalDate.now()
    ): ByteArray {
        val activePrivileges = privileges
            .filter { it.active }
            .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
        val sortedMeetings = meetings.sortedBy { AssignmentGenerator.parseDate(it.date) }
        val brothersById = brothers.associateBy { it.id }
        val monthLabel = Datas.mesEAnoEmCaixaAlta(month)

        val body = buildString {
            appendTitle("DESIGNAÇÕES — $monthLabel", "Quadro Mensal de Privilégios da Congregação")

            if (sortedMeetings.isEmpty()) {
                appendParagraph("Nenhuma reunião registrada para este mês.", color = COLOR_MUTED)
            } else if (activePrivileges.isEmpty()) {
                appendParagraph("Nenhum privilégio ativo cadastrado.", color = COLOR_MUTED)
            } else {
                // Paisagem A4: largura útil ~15398 twips
                val totalTwips = 15398
                val dateW = 1900
                val privW = ((totalTwips - dateW) / activePrivileges.size).coerceAtLeast(900)
                val fontHalfPt = if (activePrivileges.size >= 10) 16 else 18 // 8pt ou 9pt

                append("<w:tbl>")
                appendTableProps(totalTwips)
                append("<w:tblGrid>")
                append("<w:gridCol w:w=\"$dateW\"/>")
                repeat(activePrivileges.size) { append("<w:gridCol w:w=\"$privW\"/>") }
                append("</w:tblGrid>")

                // Cabeçalho repetido em quebra de página
                append("<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>")
                appendCell(listOf("Data"), dateW, fill = COLOR_NAVY, color = COLOR_WHITE, bold = true, halfPt = fontHalfPt, center = true)
                activePrivileges.forEach { p ->
                    appendCell(listOf(p.name), privW, fill = COLOR_NAVY, color = COLOR_WHITE, bold = true, halfPt = fontHalfPt, center = true)
                }
                append("</w:tr>")

                sortedMeetings.forEachIndexed { idx, meeting ->
                    val fill = if (idx % 2 == 1) COLOR_ROW_ALT else null
                    val date = AssignmentGenerator.parseDate(meeting.date)
                    val weekday = if (date != LocalDate.MIN) Datas.diaDaSemana(date) else ""
                    val dateLines = listOfNotNull(meeting.date, weekday.takeIf { it.isNotBlank() })

                    append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
                    appendCell(dateLines, dateW, fill = fill, color = COLOR_TEXT, bold = true, halfPt = fontHalfPt, center = false)

                    activePrivileges.forEach { priv ->
                        val applicable = date == LocalDate.MIN ||
                            AssignmentGenerator.isPrivilegeApplicableToMeeting(priv, date, specialDates)
                        val names = meeting.assignments
                            .filter { it.privilegeId == priv.id }
                            .mapNotNull { brothersById[it.brotherId]?.name }
                        when {
                            !applicable -> appendCell(listOf("—"), privW, fill = fill, color = COLOR_MUTED, bold = false, halfPt = fontHalfPt, center = true)
                            names.isEmpty() -> appendCell(listOf("sem designação"), privW, fill = fill, color = COLOR_DANGER, bold = false, halfPt = fontHalfPt, center = true)
                            else -> appendCell(names, privW, fill = fill, color = COLOR_TEXT, bold = false, halfPt = fontHalfPt, center = true)
                        }
                    }
                    append("</w:tr>")
                }
                append("</w:tbl>")
            }

            appendFooterParagraph(hoje)
        }

        return packageDocx(body, landscape = true)
    }

    fun generateMonthlyListDocx(
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList(),
        hoje: LocalDate = LocalDate.now()
    ): ByteArray {
        val sortedMeetings = meetings.sortedBy { AssignmentGenerator.parseDate(it.date) }
        val activePrivileges = privileges
            .filter { it.active }
            .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
        val brothersById = brothers.associateBy { it.id }
        val privilegesById = privileges.associateBy { it.id }
        val monthLabel = Datas.mesEAnoEmCaixaAlta(month)

        val totalTwips = 10206 // Retrato A4 útil (11906 - 2*850)
        val col1W = 4500
        val col2W = totalTwips - col1W

        val body = buildString {
            appendTitle("LISTA DE DESIGNAÇÕES — $monthLabel", "Detalhamento por Reunião")

            if (sortedMeetings.isEmpty()) {
                appendParagraph("Nenhuma reunião registrada para este mês.", color = COLOR_MUTED)
            } else {
                sortedMeetings.forEach { meeting ->
                    val date = AssignmentGenerator.parseDate(meeting.date)
                    val weekday = if (date != LocalDate.MIN) Datas.diaDaSemanaCompleto(date) else ""
                    val heading = if (weekday.isNotBlank()) "${meeting.date} — $weekday (${meeting.typeCanonical})" else "${meeting.date} — ${meeting.typeCanonical}"

                    appendMeetingHeading(heading, meeting.theme)

                    val applicableIds = activePrivileges
                        .filter { p -> date == LocalDate.MIN || AssignmentGenerator.isPrivilegeApplicableToMeeting(p, date, specialDates) }
                        .map { it.id }
                    val extraIds = meeting.assignments.map { it.privilegeId }.filter { it !in applicableIds }.distinct()
                    val displayPrivs = (applicableIds + extraIds).mapNotNull { privilegesById[it] }

                    if (displayPrivs.isNotEmpty()) {
                        appendSectionSubheading("Privilégios de apoio")
                        append("<w:tbl>")
                        appendTableProps(totalTwips)
                        append("<w:tblGrid><w:gridCol w:w=\"$col1W\"/><w:gridCol w:w=\"$col2W\"/></w:tblGrid>")
                        append("<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>")
                        appendCell(listOf("Privilégio"), col1W, fill = COLOR_NAVY_SOFT, color = COLOR_NAVY, bold = true, halfPt = 19, center = false)
                        appendCell(listOf("Designado(s)"), col2W, fill = COLOR_NAVY_SOFT, color = COLOR_NAVY, bold = true, halfPt = 19, center = false)
                        append("</w:tr>")

                        displayPrivs.forEachIndexed { idx, priv ->
                            val fill = if (idx % 2 == 1) COLOR_ROW_ALT else null
                            val names = meeting.assignments
                                .filter { it.privilegeId == priv.id }
                                .mapNotNull { brothersById[it.brotherId]?.name }
                            append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
                            appendCell(listOf(priv.name), col1W, fill = fill, color = COLOR_TEXT, bold = true, halfPt = 19, center = false)
                            if (names.isEmpty()) {
                                appendCell(listOf("Sem designação"), col2W, fill = fill, color = COLOR_DANGER, bold = false, halfPt = 19, center = false)
                            } else {
                                appendCell(listOf(names.joinToString(", ")), col2W, fill = fill, color = COLOR_ACCENT, bold = false, halfPt = 19, center = false)
                            }
                            append("</w:tr>")
                        }
                        append("</w:tbl>")
                    }

                    if (meeting.program.isNotEmpty()) {
                        appendSectionSubheading("Programa da reunião")
                        val pCol1 = 6200
                        val pCol2 = totalTwips - pCol1
                        val byPos = meeting.programAssignments.associate { it.item to it.brotherIds }

                        append("<w:tbl>")
                        appendTableProps(totalTwips)
                        append("<w:tblGrid><w:gridCol w:w=\"$pCol1\"/><w:gridCol w:w=\"$pCol2\"/></w:tblGrid>")
                        append("<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>")
                        appendCell(listOf("Parte"), pCol1, fill = COLOR_NAVY_SOFT, color = COLOR_NAVY, bold = true, halfPt = 18, center = false)
                        appendCell(listOf("Participante(s)"), pCol2, fill = COLOR_NAVY_SOFT, color = COLOR_NAVY, bold = true, halfPt = 18, center = false)
                        append("</w:tr>")

                        var lastSection = ""
                        meeting.program.forEachIndexed { index, item ->
                            if (item.section.isNotBlank() && item.section != lastSection) {
                                lastSection = item.section
                                append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
                                append("<w:tc><w:tcPr><w:tcW w:w=\"$totalTwips\" w:type=\"dxa\"/><w:gridSpan w:val=\"2\"/><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$COLOR_ROW_ALT\"/></w:tcPr>")
                                appendParagraphXml(item.section.uppercase(Locale("pt", "BR")), color = COLOR_NAVY, bold = true, halfPt = 16, center = false, spaceAfter = 20)
                                append("</w:tc></w:tr>")
                            }
                            val title = buildString {
                                if (item.number > 0) append("${item.number}. ")
                                append(item.title)
                                if (item.minutes > 0) append(" (${item.minutes} min)")
                            }
                            val names = byPos[index + 1].orEmpty().mapNotNull { brothersById[it]?.name }
                            append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
                            appendCell(listOf(title), pCol1, fill = null, color = COLOR_TEXT, bold = false, halfPt = 18, center = false)
                            appendCell(
                                listOf(if (names.isEmpty()) "—" else names.joinToString(" · ")),
                                pCol2,
                                fill = null,
                                color = if (names.isEmpty()) COLOR_MUTED else COLOR_ACCENT,
                                bold = names.isNotEmpty(),
                                halfPt = 18,
                                center = false
                            )
                            append("</w:tr>")
                        }
                        append("</w:tbl>")
                    }

                    appendParagraph("", spaceAfter = 140)
                }
            }

            appendFooterParagraph(hoje)
        }

        return packageDocx(body, landscape = false)
    }

    fun generateBrothersListDocx(
        brothers: List<Brother>,
        privileges: List<Privilege>,
        hoje: LocalDate = LocalDate.now()
    ): ByteArray {
        val activeBrothers = brothers
            .filter { it.active }
            .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
        val activePrivileges = privileges
            .filter { it.active }
            .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }

        val totalTwips = 10206
        val colName = 2700
        val colRole = 2200
        val colPhone = 1700
        val colPriv = totalTwips - colName - colRole - colPhone

        val body = buildString {
            appendTitle("LISTA DE IRMÃOS E PRIVILÉGIOS", "${activeBrothers.size} participantes ativos cadastrados")

            if (activeBrothers.isEmpty()) {
                appendParagraph("Nenhum participante ativo cadastrado.", color = COLOR_MUTED)
            } else {
                append("<w:tbl>")
                appendTableProps(totalTwips)
                append("<w:tblGrid><w:gridCol w:w=\"$colName\"/><w:gridCol w:w=\"$colRole\"/><w:gridCol w:w=\"$colPhone\"/><w:gridCol w:w=\"$colPriv\"/></w:tblGrid>")
                append("<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>")
                appendCell(listOf("Nome"), colName, fill = COLOR_NAVY, color = COLOR_WHITE, bold = true, halfPt = 18, center = false)
                appendCell(listOf("Cargo / Situação"), colRole, fill = COLOR_NAVY, color = COLOR_WHITE, bold = true, halfPt = 18, center = false)
                appendCell(listOf("Telefone"), colPhone, fill = COLOR_NAVY, color = COLOR_WHITE, bold = true, halfPt = 18, center = false)
                appendCell(listOf("Privilégios"), colPriv, fill = COLOR_NAVY, color = COLOR_WHITE, bold = true, halfPt = 18, center = false)
                append("</w:tr>")

                activeBrothers.forEachIndexed { idx, brother ->
                    val fill = if (idx % 2 == 1) COLOR_ROW_ALT else null
                    val tags = buildList {
                        add(brother.role.label)
                        if (!brother.baptized) add("Não batizado")
                        if (brother.trainee) add("Aprendiz")
                        if (brother.isSentinelReader) add("Leitor Sentinela")
                        else if (brother.isReader) add("Leitor")
                    }
                    val authNames = activePrivileges
                        .filter { p -> brother.role.ordinal >= p.minRole.ordinal && AssignmentGenerator.isAuthorized(brother, p) }
                        .map { it.name }

                    append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
                    appendCell(listOf(brother.name), colName, fill = fill, color = COLOR_TEXT, bold = true, halfPt = 18, center = false)
                    appendCell(listOf(tags.joinToString(" • ")), colRole, fill = fill, color = COLOR_MUTED, bold = false, halfPt = 17, center = false)
                    appendCell(listOf(brother.phone.ifBlank { "—" }), colPhone, fill = fill, color = COLOR_TEXT, bold = false, halfPt = 17, center = false)
                    appendCell(
                        listOf(if (authNames.isEmpty()) "Sem privilégios" else authNames.joinToString(", ")),
                        colPriv,
                        fill = fill,
                        color = if (authNames.isEmpty()) COLOR_MUTED else COLOR_ACCENT,
                        bold = false,
                        halfPt = 17,
                        center = false
                    )
                    append("</w:tr>")
                }
                append("</w:tbl>")
            }

            appendFooterParagraph(hoje)
        }

        return packageDocx(body, landscape = false)
    }

    // ─── Construtores XML OOXML ────────────────────────────────────────────────

    private fun StringBuilder.appendTitle(title: String, subtitle: String) {
        appendParagraphXml(title, color = COLOR_NAVY, bold = true, halfPt = 30, center = true, spaceAfter = 40)
        appendParagraphXml(subtitle, color = COLOR_MUTED, bold = false, halfPt = 19, center = true, spaceAfter = 200)
    }

    private fun StringBuilder.appendMeetingHeading(heading: String, theme: String) {
        append("<w:p><w:pPr><w:pBdr><w:bottom w:val=\"single\" w:sz=\"12\" w:space=\"4\" w:color=\"$COLOR_NAVY\"/></w:pBdr>")
        append("<w:spacing w:before=\"160\" w:after=\"60\"/><w:keepNext/></w:pPr>")
        append("<w:r><w:rPr><w:b/><w:color w:val=\"$COLOR_NAVY\"/><w:sz w:val=\"23\"/></w:rPr>")
        append("<w:t xml:space=\"preserve\">${xmlEscape(heading)}</w:t></w:r></w:p>")
        if (theme.isNotBlank()) {
            appendParagraphXml(theme, color = COLOR_ACCENT, bold = true, halfPt = 19, center = false, spaceAfter = 80)
        }
    }

    private fun StringBuilder.appendSectionSubheading(text: String) {
        append("<w:p><w:pPr><w:spacing w:before=\"100\" w:after=\"40\"/><w:keepNext/></w:pPr>")
        append("<w:r><w:rPr><w:b/><w:color w:val=\"$COLOR_MUTED\"/><w:sz w:val=\"17\"/></w:rPr>")
        append("<w:t xml:space=\"preserve\">${xmlEscape(text.uppercase(Locale("pt", "BR")))}</w:t></w:r></w:p>")
    }

    private fun StringBuilder.appendParagraph(text: String, color: String = COLOR_TEXT, spaceAfter: Int = 100) {
        appendParagraphXml(text, color = color, bold = false, halfPt = 20, center = false, spaceAfter = spaceAfter)
    }

    private fun StringBuilder.appendFooterParagraph(hoje: LocalDate) {
        append("<w:p><w:pPr><w:spacing w:before=\"220\" w:after=\"0\"/></w:pPr>")
        append("<w:r><w:rPr><w:color w:val=\"$COLOR_MUTED\"/><w:sz w:val=\"16\"/></w:rPr>")
        append("<w:t xml:space=\"preserve\">Gerado pelo Designações JW em ${hoje.format(AssignmentGenerator.DATE_FORMATTER)}</w:t></w:r></w:p>")
    }

    private fun StringBuilder.appendParagraphXml(
        text: String,
        color: String,
        bold: Boolean,
        halfPt: Int,
        center: Boolean,
        spaceAfter: Int
    ) {
        append("<w:p><w:pPr>")
        if (center) append("<w:jc w:val=\"center\"/>")
        append("<w:spacing w:before=\"0\" w:after=\"$spaceAfter\"/></w:pPr>")
        if (text.isNotEmpty()) {
            append("<w:r><w:rPr>")
            if (bold) append("<w:b/>")
            append("<w:color w:val=\"$color\"/><w:sz w:val=\"$halfPt\"/><w:szCs w:val=\"$halfPt\"/></w:rPr>")
            append("<w:t xml:space=\"preserve\">${xmlEscape(text)}</w:t></w:r>")
        }
        append("</w:p>")
    }

    private fun StringBuilder.appendTableProps(totalTwips: Int) {
        append(
            "<w:tblPr>" +
                "<w:tblW w:w=\"$totalTwips\" w:type=\"dxa\"/>" +
                "<w:tblLayout w:type=\"fixed\"/>" +
                "<w:tblBorders>" +
                "<w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"$COLOR_BORDER\"/>" +
                "<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"$COLOR_BORDER\"/>" +
                "<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"$COLOR_BORDER\"/>" +
                "<w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"$COLOR_BORDER\"/>" +
                "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"$COLOR_BORDER\"/>" +
                "<w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"$COLOR_BORDER\"/>" +
                "</w:tblBorders>" +
                "<w:tblCellMar>" +
                "<w:top w:w=\"80\" w:type=\"dxa\"/><w:bottom w:w=\"80\" w:type=\"dxa\"/>" +
                "<w:left w:w=\"100\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/>" +
                "</w:tblCellMar>" +
                "</w:tblPr>"
        )
    }

    private fun StringBuilder.appendCell(
        lines: List<String>,
        widthTwips: Int,
        fill: String?,
        color: String,
        bold: Boolean,
        halfPt: Int,
        center: Boolean
    ) {
        append("<w:tc><w:tcPr><w:tcW w:w=\"$widthTwips\" w:type=\"dxa\"/><w:vAlign w:val=\"center\"/>")
        if (fill != null) append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$fill\"/>")
        append("</w:tcPr>")
        val safeLines = if (lines.isEmpty()) listOf("") else lines
        safeLines.forEachIndexed { idx, line ->
            val after = if (idx < safeLines.lastIndex) 20 else 0
            appendParagraphXml(line, color = color, bold = bold, halfPt = halfPt, center = center, spaceAfter = after)
        }
        append("</w:tc>")
    }

    private fun packageDocx(bodyXml: String, landscape: Boolean): ByteArray {
        val sectPr = if (landscape) {
            "<w:sectPr><w:pgSz w:w=\"16838\" w:h=\"11906\" w:orient=\"landscape\"/>" +
                "<w:pgMar w:top=\"720\" w:right=\"720\" w:bottom=\"720\" w:left=\"720\"/></w:sectPr>"
        } else {
            "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>" +
                "<w:pgMar w:top=\"850\" w:right=\"850\" w:bottom=\"850\" w:left=\"850\"/></w:sectPr>"
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>$bodyXml$sectPr</w:body>
</w:document>"""

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

        val relsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val documentRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/>
        <w:color w:val="$COLOR_TEXT"/>
        <w:sz w:val="20"/>
        <w:szCs w:val="20"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
  </w:style>
</w:styles>"""

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypesXml)
            addEntry("_rels/.rels", relsXml)
            addEntry("word/_rels/document.xml.rels", documentRelsXml)
            addEntry("word/styles.xml", stylesXml)
            addEntry("word/document.xml", documentXml)
        }
        return baos.toByteArray()
    }

    private fun xmlEscape(value: String): String =
        TextoLimpo.limpar(value)
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
