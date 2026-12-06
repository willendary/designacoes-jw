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

/**
 * Gerador vetorial de relatórios em PDF 1.4 puro Kotlin (sem dependências externas).
 *
 * Funciona de forma idêntica no Android e no Desktop, usando fontes Type 1 padrão
 * (Helvetica / Helvetica-Bold) com codificação WinAnsiEncoding para acentuação em
 * português, quebra automática de linha por largura de célula e paginação automática.
 */
object PdfReportGenerator {

    private const val A4_SHORT = 595f
    private const val A4_LONG = 842f

    private val NAVY = Rgb(0.118f, 0.227f, 0.541f)          // #1E3A8A
    private val NAVY_SOFT = Rgb(0.933f, 0.949f, 0.996f)     // #EEF2FF
    private val ROW_ALT = Rgb(0.973f, 0.980f, 0.988f)       // #F8FAFC
    private val BORDER = Rgb(0.796f, 0.835f, 0.882f)        // #CBD5E1
    private val TEXT_DARK = Rgb(0.122f, 0.161f, 0.216f)     // #1F2937
    private val TEXT_MUTED = Rgb(0.420f, 0.447f, 0.502f)    // #6B7280
    private val TEXT_ACCENT = Rgb(0.082f, 0.396f, 0.753f)   // #1565C0
    private val TEXT_DANGER = Rgb(0.725f, 0.110f, 0.110f)   // #B91C1C
    private val WHITE = Rgb(1f, 1f, 1f)

    fun generatePdf(
        layout: ReportLayout,
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList(),
        hoje: LocalDate = LocalDate.now()
    ): ByteArray = when (layout) {
        ReportLayout.MONTHLY_GRID -> generateMonthlyGridPdf(month, meetings, brothers, privileges, specialDates, hoje)
        ReportLayout.MEETING_LIST -> generateMonthlyListPdf(month, meetings, brothers, privileges, specialDates, hoje)
        ReportLayout.BROTHERS_LIST -> generateBrothersListPdf(brothers, privileges, hoje)
    }

    /**
     * Quadro mensal em paisagem A4 (842 × 595 pt): uma linha por reunião,
     * uma coluna por privilégio ativo.
     */
    fun generateMonthlyGridPdf(
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList(),
        hoje: LocalDate = LocalDate.now()
    ): ByteArray {
        val pageW = A4_LONG
        val pageH = A4_SHORT
        val margin = 28f
        val contentW = pageW - margin * 2
        val footerLimit = margin + 20f

        val activePrivileges = privileges
            .filter { it.active }
            .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
        val sortedMeetings = meetings.sortedBy { AssignmentGenerator.parseDate(it.date) }
        val brothersById = brothers.associateBy { it.id }
        val monthLabel = Datas.mesEAnoEmCaixaAlta(month)

        val dateColW = 78f
        val privCount = activePrivileges.size
        val privColW = if (privCount > 0) (contentW - dateColW) / privCount else contentW - dateColW
        val headerFontSize = when {
            privCount >= 12 -> 7f
            privCount >= 9 -> 7.8f
            else -> 8.8f
        }
        val bodyFontSize = when {
            privCount >= 12 -> 7f
            privCount >= 9 -> 7.8f
            else -> 8.5f
        }
        val lineHeight = bodyFontSize * 1.32f
        val cellPadX = 4f
        val cellPadY = 5f

        val doc = PdfBuilder(pageW, pageH)

        fun drawBanner(page: PageCanvas): Float {
            val bannerH = 44f
            val topY = pageH - margin
            page.fillRect(margin, topY - bannerH, contentW, bannerH, NAVY)
            page.drawTextCentered(
                "DESIGNAÇÕES — $monthLabel",
                margin + contentW / 2f,
                topY - 19f,
                14f,
                bold = true,
                color = WHITE
            )
            page.drawTextCentered(
                "Quadro Mensal de Privilégios da Congregação",
                margin + contentW / 2f,
                topY - 34f,
                8.5f,
                bold = false,
                color = NAVY_SOFT
            )
            return topY - bannerH - 10f
        }

        fun drawTableHeader(page: PageCanvas, startY: Float): Float {
            val headerLines = activePrivileges.map { p ->
                wrapText(p.name, privColW - cellPadX * 2, headerFontSize, bold = true)
            }
            val maxLines = (headerLines.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
            val rowH = maxLines * (headerFontSize * 1.28f) + cellPadY * 2

            var x = margin
            page.fillRect(x, startY - rowH, contentW, rowH, NAVY_SOFT)
            page.strokeRect(x, startY - rowH, dateColW, rowH, BORDER, 0.6f)
            page.drawText("Data", x + cellPadX, startY - cellPadY - headerFontSize, headerFontSize, bold = true, color = NAVY)
            x += dateColW

            activePrivileges.forEachIndexed { idx, _ ->
                page.strokeRect(x, startY - rowH, privColW, rowH, BORDER, 0.6f)
                val lines = headerLines[idx]
                var ty = startY - cellPadY - headerFontSize
                lines.forEach { line ->
                    page.drawTextCentered(line, x + privColW / 2f, ty, headerFontSize, bold = true, color = NAVY)
                    ty -= headerFontSize * 1.28f
                }
                x += privColW
            }
            return startY - rowH
        }

        var page = doc.newPage()
        var y = drawBanner(page)

        if (sortedMeetings.isEmpty()) {
            page.drawText("Nenhuma reunião registrada para este mês.", margin, y - 16f, 10.5f, bold = false, color = TEXT_MUTED)
        } else if (activePrivileges.isEmpty()) {
            page.drawText("Nenhum privilégio ativo cadastrado.", margin, y - 16f, 10.5f, bold = false, color = TEXT_MUTED)
        } else {
            y = drawTableHeader(page, y)

            sortedMeetings.forEachIndexed { rowIndex, meeting ->
                val date = AssignmentGenerator.parseDate(meeting.date)
                val weekday = if (date != LocalDate.MIN) Datas.diaDaSemana(date) else ""
                val dateLines = buildList {
                    add(meeting.date)
                    if (weekday.isNotBlank()) add(weekday)
                }

                data class CellData(val lines: List<String>, val color: Rgb, val bold: Boolean)
                val cells = activePrivileges.map { privilege ->
                    val applicable = date == LocalDate.MIN ||
                        AssignmentGenerator.isPrivilegeApplicableToMeeting(privilege, date, specialDates)
                    val names = meeting.assignments
                        .filter { it.privilegeId == privilege.id }
                        .mapNotNull { brothersById[it.brotherId]?.name }
                    when {
                        !applicable -> CellData(listOf("—"), TEXT_MUTED, false)
                        names.isEmpty() -> CellData(
                            wrapText("sem designação", privColW - cellPadX * 2, bodyFontSize, bold = false),
                            TEXT_DANGER,
                            false
                        )
                        else -> {
                            val wrapped = names.flatMap { name ->
                                wrapText(name, privColW - cellPadX * 2, bodyFontSize, bold = false)
                            }
                            CellData(wrapped, TEXT_DARK, false)
                        }
                    }
                }

                val maxLines = maxOf(dateLines.size, cells.maxOfOrNull { it.lines.size } ?: 1).coerceAtLeast(1)
                val rowH = maxLines * lineHeight + cellPadY * 2

                if (y - rowH < footerLimit) {
                    page = doc.newPage()
                    y = drawBanner(page)
                    y = drawTableHeader(page, y)
                }

                if (rowIndex % 2 == 1) {
                    page.fillRect(margin, y - rowH, contentW, rowH, ROW_ALT)
                }

                var x = margin
                page.strokeRect(x, y - rowH, dateColW, rowH, BORDER, 0.5f)
                var dy = y - cellPadY - bodyFontSize
                dateLines.forEachIndexed { i, line ->
                    page.drawText(
                        line,
                        x + cellPadX,
                        dy,
                        bodyFontSize,
                        bold = i == 0,
                        color = if (i == 0) TEXT_DARK else TEXT_MUTED
                    )
                    dy -= lineHeight
                }
                x += dateColW

                cells.forEach { cell ->
                    page.strokeRect(x, y - rowH, privColW, rowH, BORDER, 0.5f)
                    var cy = y - cellPadY - bodyFontSize
                    cell.lines.forEach { line ->
                        page.drawTextCentered(line, x + privColW / 2f, cy, bodyFontSize, bold = cell.bold, color = cell.color)
                        cy -= lineHeight
                    }
                    x += privColW
                }

                y -= rowH
            }
        }

        doc.applyFooters("Gerado pelo Designações JW em ${hoje.format(AssignmentGenerator.DATE_FORMATTER)}", margin)
        return doc.build()
    }

    /**
     * Lista detalhada por reunião em retrato A4 (595 × 842 pt): mostra privilégios
     * de apoio e partes do programa (quando importadas) para cada reunião do mês.
     */
    fun generateMonthlyListPdf(
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList(),
        hoje: LocalDate = LocalDate.now()
    ): ByteArray {
        val pageW = A4_SHORT
        val pageH = A4_LONG
        val margin = 34f
        val contentW = pageW - margin * 2
        val footerLimit = margin + 22f

        val sortedMeetings = meetings.sortedBy { AssignmentGenerator.parseDate(it.date) }
        val activePrivileges = privileges
            .filter { it.active }
            .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
        val brothersById = brothers.associateBy { it.id }
        val privilegesById = privileges.associateBy { it.id }
        val monthLabel = Datas.mesEAnoEmCaixaAlta(month)

        val doc = PdfBuilder(pageW, pageH)

        fun drawBanner(page: PageCanvas): Float {
            val bannerH = 46f
            val topY = pageH - margin
            page.fillRect(margin, topY - bannerH, contentW, bannerH, NAVY)
            page.drawTextCentered(
                "LISTA DE DESIGNAÇÕES — $monthLabel",
                margin + contentW / 2f,
                topY - 20f,
                13.5f,
                bold = true,
                color = WHITE
            )
            page.drawTextCentered(
                "Detalhamento por Reunião",
                margin + contentW / 2f,
                topY - 35f,
                8.5f,
                bold = false,
                color = NAVY_SOFT
            )
            return topY - bannerH - 14f
        }

        var page = doc.newPage()
        var y = drawBanner(page)

        fun ensureSpace(needed: Float) {
            if (y - needed < footerLimit) {
                page = doc.newPage()
                y = drawBanner(page)
            }
        }

        if (sortedMeetings.isEmpty()) {
            page.drawText("Nenhuma reunião registrada para este mês.", margin, y - 14f, 10.5f, bold = false, color = TEXT_MUTED)
        } else {
            val leftColW = contentW * 0.44f
            val rightColW = contentW - leftColW
            val bodyFont = 9.2f
            val lineH = 12.5f

            sortedMeetings.forEach { meeting ->
                val date = AssignmentGenerator.parseDate(meeting.date)
                val weekday = if (date != LocalDate.MIN) Datas.diaDaSemanaCompleto(date) else ""
                val headerTitle = if (weekday.isNotBlank()) "${meeting.date} — $weekday" else meeting.date
                val headerH = if (meeting.theme.isNotBlank()) 44f else 32f

                // Garante espaço para o cabeçalho + pelo menos duas linhas
                ensureSpace(headerH + 40f)

                page.fillRect(margin, y - headerH, contentW, headerH, NAVY_SOFT)
                page.strokeRect(margin, y - headerH, contentW, headerH, NAVY, 0.8f)
                page.drawText(headerTitle, margin + 8f, y - 14f, 10.5f, bold = true, color = NAVY)
                page.drawText(meeting.typeCanonical, margin + 8f, y - 26f, 8.5f, bold = false, color = TEXT_MUTED)
                if (meeting.theme.isNotBlank()) {
                    val themeLine = wrapText(meeting.theme, contentW - 16f, 8.5f, bold = true).firstOrNull().orEmpty()
                    page.drawText(themeLine, margin + 8f, y - 38f, 8.5f, bold = true, color = TEXT_ACCENT)
                }
                y -= headerH + 4f

                // Privilégios mecânicos aplicáveis (ou designados)
                val applicableIds = activePrivileges
                    .filter { p -> date == LocalDate.MIN || AssignmentGenerator.isPrivilegeApplicableToMeeting(p, date, specialDates) }
                    .map { it.id }
                val assignedExtraIds = meeting.assignments.map { it.privilegeId }.filter { it !in applicableIds }.distinct()
                val displayPrivs = (applicableIds + assignedExtraIds).mapNotNull { privilegesById[it] }

                if (displayPrivs.isNotEmpty()) {
                    ensureSpace(18f)
                    page.drawText("PRIVILÉGIOS DE APOIO", margin + 2f, y - 11f, 8f, bold = true, color = NAVY)
                    y -= 15f

                    displayPrivs.forEachIndexed { idx, privilege ->
                        val names = meeting.assignments
                            .filter { it.privilegeId == privilege.id }
                            .mapNotNull { brothersById[it.brotherId]?.name }
                        val labelLines = wrapText(privilege.name, leftColW - 10f, bodyFont, bold = true)
                        val valueText = if (names.isEmpty()) "Sem designação" else names.joinToString(", ")
                        val valueLines = wrapText(valueText, rightColW - 10f, bodyFont, bold = false)
                        val rows = maxOf(labelLines.size, valueLines.size).coerceAtLeast(1)
                        val rowH = rows * lineH + 7f

                        ensureSpace(rowH)
                        if (idx % 2 == 1) {
                            page.fillRect(margin, y - rowH, contentW, rowH, ROW_ALT)
                        }
                        page.drawLine(margin, y - rowH, margin + contentW, y - rowH, BORDER, 0.4f)

                        var ly = y - 12f
                        labelLines.forEach { line ->
                            page.drawText(line, margin + 6f, ly, bodyFont, bold = true, color = TEXT_DARK)
                            ly -= lineH
                        }
                        var ry = y - 12f
                        val valueColor = if (names.isEmpty()) TEXT_DANGER else TEXT_ACCENT
                        valueLines.forEach { line ->
                            page.drawText(line, margin + leftColW + 6f, ry, bodyFont, bold = false, color = valueColor)
                            ry -= lineH
                        }
                        y -= rowH
                    }
                    y -= 6f
                }

                // Partes do programa, se importadas
                if (meeting.program.isNotEmpty()) {
                    ensureSpace(20f)
                    page.drawText("PROGRAMA DA REUNIÃO", margin + 2f, y - 11f, 8f, bold = true, color = NAVY)
                    y -= 15f

                    val byPos = meeting.programAssignments.associate { it.item to it.brotherIds }
                    var lastSection = ""
                    meeting.program.forEachIndexed { index, item ->
                        if (item.section.isNotBlank() && item.section != lastSection) {
                            lastSection = item.section
                            ensureSpace(16f)
                            page.drawText(item.section.uppercase(Locale("pt", "BR")), margin + 4f, y - 10f, 7.8f, bold = true, color = TEXT_MUTED)
                            y -= 14f
                        }
                        val partTitle = buildString {
                            if (item.number > 0) append("${item.number}. ")
                            append(item.title)
                            if (item.minutes > 0) append(" (${item.minutes} min)")
                        }
                        val names = byPos[index + 1].orEmpty().mapNotNull { brothersById[it]?.name }
                        val leftLines = wrapText(partTitle, contentW * 0.60f - 10f, 8.8f, bold = false)
                        val rightText = if (names.isEmpty()) "—" else names.joinToString(" · ")
                        val rightLines = wrapText(rightText, contentW * 0.40f - 10f, 8.8f, bold = names.isNotEmpty())
                        val rows = maxOf(leftLines.size, rightLines.size).coerceAtLeast(1)
                        val rowH = rows * 11.8f + 6f

                        ensureSpace(rowH)
                        page.drawLine(margin, y - rowH, margin + contentW, y - rowH, BORDER, 0.35f)
                        var ly = y - 11f
                        leftLines.forEach { line ->
                            page.drawText(line, margin + 6f, ly, 8.8f, bold = false, color = TEXT_DARK)
                            ly -= 11.8f
                        }
                        var ry = y - 11f
                        rightLines.forEach { line ->
                            page.drawText(
                                line,
                                margin + contentW * 0.60f + 6f,
                                ry,
                                8.8f,
                                bold = names.isNotEmpty(),
                                color = if (names.isEmpty()) TEXT_MUTED else TEXT_ACCENT
                            )
                            ry -= 11.8f
                        }
                        y -= rowH
                    }
                    y -= 6f
                }

                y -= 10f
            }
        }

        doc.applyFooters("Gerado pelo Designações JW em ${hoje.format(AssignmentGenerator.DATE_FORMATTER)}", margin)
        return doc.build()
    }

    /**
     * Lista de irmãos ativos com cargo, situação (batizado/aprendiz/leitor),
     * telefone e privilégios habilitados em retrato A4.
     */
    fun generateBrothersListPdf(
        brothers: List<Brother>,
        privileges: List<Privilege>,
        hoje: LocalDate = LocalDate.now()
    ): ByteArray {
        val pageW = A4_SHORT
        val pageH = A4_LONG
        val margin = 32f
        val contentW = pageW - margin * 2
        val footerLimit = margin + 22f

        val activeBrothers = brothers
            .filter { it.active }
            .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
        val activePrivileges = privileges
            .filter { it.active }
            .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }

        val colNameW = contentW * 0.28f
        val colRoleW = contentW * 0.22f
        val colPhoneW = contentW * 0.16f
        val colPrivW = contentW - colNameW - colRoleW - colPhoneW
        val fontSize = 8.6f
        val lineH = 11.5f
        val padX = 5f
        val padY = 5f

        val doc = PdfBuilder(pageW, pageH)

        fun drawBanner(page: PageCanvas): Float {
            val bannerH = 44f
            val topY = pageH - margin
            page.fillRect(margin, topY - bannerH, contentW, bannerH, NAVY)
            page.drawTextCentered("LISTA DE IRMÃOS E PRIVILÉGIOS", margin + contentW / 2f, topY - 19f, 13.5f, bold = true, color = WHITE)
            page.drawTextCentered(
                "${activeBrothers.size} participantes ativos cadastrados",
                margin + contentW / 2f,
                topY - 34f,
                8.5f,
                bold = false,
                color = NAVY_SOFT
            )
            return topY - bannerH - 12f
        }

        fun drawHeader(page: PageCanvas, startY: Float): Float {
            val h = 22f
            page.fillRect(margin, startY - h, contentW, h, NAVY_SOFT)
            val cols = listOf(colNameW to "Nome", colRoleW to "Cargo / Situação", colPhoneW to "Telefone", colPrivW to "Privilégios")
            var x = margin
            cols.forEach { (w, title) ->
                page.strokeRect(x, startY - h, w, h, BORDER, 0.6f)
                page.drawText(title, x + padX, startY - 14f, 8.8f, bold = true, color = NAVY)
                x += w
            }
            return startY - h
        }

        var page = doc.newPage()
        var y = drawBanner(page)

        if (activeBrothers.isEmpty()) {
            page.drawText("Nenhum participante ativo cadastrado.", margin, y - 14f, 10f, bold = false, color = TEXT_MUTED)
        } else {
            y = drawHeader(page, y)

            activeBrothers.forEachIndexed { idx, brother ->
                val statusTags = buildList {
                    add(brother.role.label)
                    if (!brother.baptized) add("Não batizado")
                    if (brother.trainee) add("Aprendiz")
                    if (brother.isSentinelReader) add("Leitor Sentinela")
                    else if (brother.isReader) add("Leitor")
                }
                val authorizedNames = activePrivileges
                    .filter { p -> brother.role.ordinal >= p.minRole.ordinal && AssignmentGenerator.isAuthorized(brother, p) }
                    .map { it.name }

                val nameLines = wrapText(brother.name, colNameW - padX * 2, fontSize, bold = true)
                val roleLines = wrapText(statusTags.joinToString(" • "), colRoleW - padX * 2, fontSize, bold = false)
                val phoneLines = wrapText(brother.phone.ifBlank { "—" }, colPhoneW - padX * 2, fontSize, bold = false)
                val privLines = wrapText(
                    if (authorizedNames.isEmpty()) "Sem privilégios" else authorizedNames.joinToString(", "),
                    colPrivW - padX * 2,
                    fontSize,
                    bold = false
                )

                val maxLines = maxOf(nameLines.size, roleLines.size, phoneLines.size, privLines.size).coerceAtLeast(1)
                val rowH = maxLines * lineH + padY * 2

                if (y - rowH < footerLimit) {
                    page = doc.newPage()
                    y = drawBanner(page)
                    y = drawHeader(page, y)
                }

                if (idx % 2 == 1) {
                    page.fillRect(margin, y - rowH, contentW, rowH, ROW_ALT)
                }

                val cols = listOf(
                    Triple(colNameW, nameLines, Pair(true, TEXT_DARK)),
                    Triple(colRoleW, roleLines, Pair(false, TEXT_MUTED)),
                    Triple(colPhoneW, phoneLines, Pair(false, TEXT_DARK)),
                    Triple(colPrivW, privLines, Pair(false, if (authorizedNames.isEmpty()) TEXT_MUTED else TEXT_ACCENT))
                )
                var x = margin
                cols.forEach { (w, lines, style) ->
                    page.strokeRect(x, y - rowH, w, rowH, BORDER, 0.5f)
                    var ty = y - padY - fontSize
                    lines.forEach { line ->
                        page.drawText(line, x + padX, ty, fontSize, bold = style.first, color = style.second)
                        ty -= lineH
                    }
                    x += w
                }

                y -= rowH
            }
        }

        doc.applyFooters("Gerado pelo Designações JW em ${hoje.format(AssignmentGenerator.DATE_FORMATTER)}", margin)
        return doc.build()
    }

    // ─── Motor PDF 1.4 interno ─────────────────────────────────────────────────

    private data class Rgb(val r: Float, val g: Float, val b: Float)

    private class PdfBuilder(private val pageWidth: Float, private val pageHeight: Float) {
        private val pages = mutableListOf<PageCanvas>()

        fun newPage(): PageCanvas = PageCanvas(pageWidth, pageHeight).also { pages += it }

        fun applyFooters(leftText: String, margin: Float) {
            val total = pages.size
            pages.forEachIndexed { index, page ->
                val y = margin + 4f
                page.drawLine(margin, y + 10f, pageWidth - margin, y + 10f, BORDER, 0.4f)
                page.drawText(leftText, margin, y, 7.5f, bold = false, color = TEXT_MUTED)
                val pageText = "Página ${index + 1} de $total"
                val w = measureText(pageText, 7.5f, bold = false)
                page.drawText(pageText, pageWidth - margin - w, y, 7.5f, bold = false, color = TEXT_MUTED)
            }
        }

        fun build(): ByteArray {
            if (pages.isEmpty()) newPage()
            val out = ByteArrayOutputStream()
            val offsets = mutableListOf<Int>()

            fun writeAscii(s: String) {
                out.write(s.toByteArray(StandardCharsets.ISO_8859_1))
            }

            fun startObject(id: Int) {
                while (offsets.size < id) offsets += 0
                offsets[id - 1] = out.size()
                writeAscii("$id 0 obj\n")
            }

            fun endObject() {
                writeAscii("endobj\n")
            }

            // Header PDF 1.4 com marcador binário recomendado pela especificação
            writeAscii("%PDF-1.4\n")
            out.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

            val pageObjIds = pages.indices.map { 6 + it * 2 }

            // 1: Catalog
            startObject(1)
            writeAscii("<< /Type /Catalog /Pages 2 0 R >>\n")
            endObject()

            // 2: Pages
            startObject(2)
            val kids = pageObjIds.joinToString(" ") { "$it 0 R" }
            writeAscii("<< /Type /Pages /Kids [ $kids ] /Count ${pages.size} >>\n")
            endObject()

            // 3: Helvetica
            startObject(3)
            writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\n")
            endObject()

            // 4: Helvetica-Bold
            startObject(4)
            writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\n")
            endObject()

            // Conteúdo e páginas
            pages.forEachIndexed { idx, page ->
                val contentObjId = 5 + idx * 2
                val pageObjId = 6 + idx * 2
                val streamBytes = page.content().toByteArray(StandardCharsets.ISO_8859_1)

                startObject(contentObjId)
                writeAscii("<< /Length ${streamBytes.size} >>\nstream\n")
                out.write(streamBytes)
                writeAscii("\nendstream\n")
                endObject()

                startObject(pageObjId)
                writeAscii(
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${fmt(pageWidth)} ${fmt(pageHeight)}] " +
                        "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $contentObjId 0 R >>\n"
                )
                endObject()
            }

            val xrefOffset = out.size()
            val totalObjects = offsets.size + 1
            writeAscii("xref\n0 $totalObjects\n")
            writeAscii("0000000000 65535 f \n")
            offsets.forEach { offset ->
                writeAscii(String.format(Locale.US, "%010d 00000 n \n", offset))
            }
            writeAscii("trailer\n<< /Size $totalObjects /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
            return out.toByteArray()
        }
    }

    private class PageCanvas(val width: Float, val height: Float) {
        private val sb = StringBuilder()

        fun fillRect(x: Float, y: Float, w: Float, h: Float, color: Rgb) {
            sb.append("${fmt(color.r)} ${fmt(color.g)} ${fmt(color.b)} rg ")
                .append("${fmt(x)} ${fmt(y)} ${fmt(w)} ${fmt(h)} re f\n")
        }

        fun strokeRect(x: Float, y: Float, w: Float, h: Float, color: Rgb, lineWidth: Float = 0.5f) {
            sb.append("${fmt(lineWidth)} w ")
                .append("${fmt(color.r)} ${fmt(color.g)} ${fmt(color.b)} RG ")
                .append("${fmt(x)} ${fmt(y)} ${fmt(w)} ${fmt(h)} re S\n")
        }

        fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, color: Rgb, lineWidth: Float = 0.5f) {
            sb.append("${fmt(lineWidth)} w ")
                .append("${fmt(color.r)} ${fmt(color.g)} ${fmt(color.b)} RG ")
                .append("${fmt(x1)} ${fmt(y1)} m ${fmt(x2)} ${fmt(y2)} l S\n")
        }

        fun drawText(text: String, x: Float, y: Float, fontSize: Float, bold: Boolean, color: Rgb) {
            val cleaned = sanitizeForWinAnsi(text)
            if (cleaned.isEmpty()) return
            val fontRef = if (bold) "/F2" else "/F1"
            sb.append("BT $fontRef ${fmt(fontSize)} Tf ")
                .append("${fmt(color.r)} ${fmt(color.g)} ${fmt(color.b)} rg ")
                .append("${fmt(x)} ${fmt(y)} Td ")
                .append("(").append(encodePdfWinAnsi(cleaned)).append(") Tj ET\n")
        }

        fun drawTextCentered(text: String, centerX: Float, y: Float, fontSize: Float, bold: Boolean, color: Rgb) {
            val cleaned = sanitizeForWinAnsi(text)
            if (cleaned.isEmpty()) return
            val w = measureText(cleaned, fontSize, bold)
            drawText(cleaned, centerX - w / 2f, y, fontSize, bold, color)
        }

        fun content(): String = sb.toString()
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)

    private fun sanitizeForWinAnsi(text: String): String {
        val cleaned = TextoLimpo.limpar(text)
        val out = StringBuilder(cleaned.length)
        for (ch in cleaned) {
            if (ch == '\n' || ch == '\r' || ch == '\t') {
                out.append(' ')
            } else if (toWinAnsiByte(ch) != null) {
                out.append(ch)
            }
        }
        return out.toString().trim()
    }

    private fun encodePdfWinAnsi(text: String): String {
        val out = StringBuilder(text.length * 2)
        for (ch in text) {
            val code = toWinAnsiByte(ch) ?: continue
            when {
                code == '\\'.code -> out.append("\\\\")
                code == '('.code -> out.append("\\(")
                code == ')'.code -> out.append("\\)")
                code in 0x20..0x7E -> out.append(code.toChar())
                else -> out.append(String.format(Locale.US, "\\%03o", code))
            }
        }
        return out.toString()
    }

    private fun toWinAnsiByte(ch: Char): Int? {
        val code = ch.code
        return when {
            code in 0x20..0x7E -> code
            code in 0xA0..0xFF -> code
            ch == '€' -> 0x80
            ch == '‚' -> 0x82
            ch == '„' -> 0x84
            ch == '…' -> 0x85
            ch == '‘' -> 0x91
            ch == '’' -> 0x92
            ch == '“' -> 0x93
            ch == '”' -> 0x94
            ch == '•' -> 0x95
            ch == '–' -> 0x96
            ch == '—' -> 0x97
            ch == '™' -> 0x99
            else -> null
        }
    }

    private fun charWidthFactor(ch: Char): Float = when (ch) {
        ' ', '.', ',', ':', ';', '!', '|', '\'', '`', 'i', 'l', 'I', 'j', 'í', 'ì', 'î', 'ï' -> 0.28f
        'f', 't', 'r', '(', ')', '[', ']', '-', '·', '•' -> 0.34f
        'm', 'w', 'M', 'W', '—', '@', '%' -> 0.84f
        in 'A'..'Z', 'Á', 'À', 'Â', 'Ã', 'É', 'Ê', 'Ó', 'Ô', 'Õ', 'Ú', 'Ç' -> 0.68f
        in '0'..'9' -> 0.56f
        else -> 0.54f
    }

    private fun measureText(text: String, fontSize: Float, bold: Boolean): Float {
        var total = 0f
        for (ch in text) {
            total += charWidthFactor(ch)
        }
        return total * fontSize * (if (bold) 1.07f else 1.0f)
    }

    private fun wrapText(text: String, maxWidth: Float, fontSize: Float, bold: Boolean): List<String> {
        val safeMax = maxWidth.coerceAtLeast(18f)
        val result = mutableListOf<String>()
        text.split("\n").forEach { rawParagraph ->
            val paragraph = sanitizeForWinAnsi(rawParagraph)
            if (paragraph.isEmpty()) return@forEach
            var line = ""
            paragraph.split(Regex("\\s+")).forEach { word ->
                if (word.isEmpty()) return@forEach
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (measureText(candidate, fontSize, bold) <= safeMax) {
                    line = candidate
                } else {
                    if (line.isNotEmpty()) {
                        result += line
                        line = ""
                    }
                    if (measureText(word, fontSize, bold) <= safeMax) {
                        line = word
                    } else {
                        // Palavra mais longa que a coluna: quebra de forma limpa
                        var chunk = ""
                        for (ch in word) {
                            if (measureText(chunk + ch, fontSize, bold) > safeMax && chunk.isNotEmpty()) {
                                result += chunk
                                chunk = ch.toString()
                            } else {
                                chunk += ch
                            }
                        }
                        line = chunk
                    }
                }
            }
            if (line.isNotEmpty()) result += line
        }
        return if (result.isEmpty()) listOf("") else result
    }
}
