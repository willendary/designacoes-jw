package br.com.willendary.designacoesjw.desktop.export

import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.Meeting
import br.com.willendary.designacoesjw.data.Privilege
import br.com.willendary.designacoesjw.data.SpecialDate
import br.com.willendary.designacoesjw.export.ReportLayout
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import br.com.willendary.designacoesjw.util.Datas
import br.com.willendary.designacoesjw.util.TextOrder
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.FontMetrics
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.print.PageFormat
import java.awt.print.Paper
import java.awt.print.Printable
import java.awt.print.PrinterJob
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Impressão nativa no Desktop (Windows/Linux/macOS) usando [PrinterJob].
 *
 * Abre o diálogo de impressão do sistema operacional com suporte a todos os
 * formatos de relatório (Quadro do mês em paisagem, Lista por reunião e
 * Lista de irmãos em retrato), incluindo quebra automática de páginas.
 */
object DesktopPrintHelper {

    private val NAVY = Color(0x1E, 0x3A, 0x8A)
    private val NAVY_SOFT = Color(0xEE, 0xF2, 0xFF)
    private val ROW_ALT = Color(0xF8, 0xFA, 0xFC)
    private val BORDER = Color(0xCB, 0xD5, 0xE1)
    private val TEXT_DARK = Color(0x1F, 0x29, 0x37)
    private val TEXT_MUTED = Color(0x6B, 0x72, 0x80)
    private val TEXT_ACCENT = Color(0x15, 0x65, 0xC0)
    private val TEXT_DANGER = Color(0xB9, 0x1C, 0x1C)

    /**
     * Abre o diálogo de impressão do sistema e imprime o relatório escolhido.
     * Retorna `true` se o usuário confirmou a impressão, ou `false` se cancelou.
     */
    fun printReport(
        layout: ReportLayout,
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList()
    ): Boolean {
        val job = PrinterJob.getPrinterJob()
        job.jobName = when (layout) {
            ReportLayout.BROTHERS_LIST -> "Designações JW — Lista de Irmãos"
            else -> "Designações JW — ${layout.label} (${Datas.mesEAno(month)})"
        }

        val pageFormat = job.defaultPage().apply {
            val paper = Paper()
            // A4: 595 x 842 pt
            paper.setSize(595.0, 842.0)
            paper.setImageableArea(28.0, 28.0, 595.0 - 56.0, 842.0 - 56.0)
            this.paper = paper
            orientation = if (layout.isLandscape) PageFormat.LANDSCAPE else PageFormat.PORTRAIT
        }

        val printable = when (layout) {
            ReportLayout.MONTHLY_GRID -> MonthlyGridPrintable(month, meetings, brothers, privileges, specialDates)
            ReportLayout.MEETING_LIST -> MeetingListPrintable(month, meetings, brothers, privileges, specialDates)
            ReportLayout.BROTHERS_LIST -> BrothersListPrintable(brothers, privileges)
        }

        job.setPrintable(printable, pageFormat)
        if (!job.printDialog()) return false
        job.print()
        return true
    }

    private fun wrapText(text: String, fm: FontMetrics, maxWidth: Int): List<String> {
        val safeW = maxWidth.coerceAtLeast(24)
        val result = mutableListOf<String>()
        text.split("\n").forEach { paragraph ->
            val trimmed = paragraph.trim()
            if (trimmed.isEmpty()) return@forEach
            var line = ""
            trimmed.split(Regex("\\s+")).forEach { word ->
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (fm.stringWidth(candidate) <= safeW) {
                    line = candidate
                } else {
                    if (line.isNotEmpty()) {
                        result += line
                        line = ""
                    }
                    if (fm.stringWidth(word) <= safeW) {
                        line = word
                    } else {
                        var chunk = ""
                        for (ch in word) {
                            if (fm.stringWidth(chunk + ch) > safeW && chunk.isNotEmpty()) {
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

    private class MonthlyGridPrintable(
        private val month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        private val specialDates: List<SpecialDate>
    ) : Printable {
        private val activePrivileges = privileges.filter { it.active }.sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
        private val sortedMeetings = meetings.sortedBy { AssignmentGenerator.parseDate(it.date) }
        private val brothersById = brothers.associateBy { it.id }
        private val monthLabel = Datas.mesEAnoEmCaixaAlta(month)

        override fun print(graphics: Graphics, pageFormat: PageFormat, pageIndex: Int): Int {
            val g = graphics as Graphics2D
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            val x0 = pageFormat.imageableX.toInt()
            val y0 = pageFormat.imageableY.toInt()
            val w = pageFormat.imageableWidth.toInt()
            val h = pageFormat.imageableHeight.toInt()
            val dateW = 78
            val privCount = activePrivileges.size.coerceAtLeast(1)
            val privW = (w - dateW) / privCount
            val fontSize = if (activePrivileges.size >= 11) 7 else 8
            val headerFont = Font("SansSerif", Font.BOLD, fontSize)
            val bodyFont = Font("SansSerif", Font.PLAIN, fontSize)
            val bodyBoldFont = Font("SansSerif", Font.BOLD, fontSize)
            val bodyFm = g.getFontMetrics(bodyFont)
            val headerFm = g.getFontMetrics(headerFont)
            val lineH = bodyFm.height
            val pad = 4

            val bannerH = 40
            val headerLines = activePrivileges.map { wrapText(it.name, headerFm, privW - pad * 2) }
            val headerH = ((headerLines.maxOfOrNull { it.size } ?: 1) * headerFm.height + pad * 2).coerceAtLeast(22)
            val footerH = 18
            val availBodyH = (h - bannerH - 8 - headerH - footerH).coerceAtLeast(60)

            // Calcula páginas antecipadamente
            data class RowLayout(val meeting: Meeting, val dateLines: List<String>, val cells: List<Pair<List<String>, Color>>, val height: Int)
            val rows = sortedMeetings.map { m ->
                val date = AssignmentGenerator.parseDate(m.date)
                val weekday = if (date != LocalDate.MIN) Datas.diaDaSemana(date) else ""
                val dLines = listOfNotNull(m.date, weekday.takeIf { it.isNotBlank() })
                val cells = activePrivileges.map { priv ->
                    val applicable = date == LocalDate.MIN || AssignmentGenerator.isPrivilegeApplicableToMeeting(priv, date, specialDates)
                    val names = m.assignments.filter { it.privilegeId == priv.id }.mapNotNull { brothersById[it.brotherId]?.name }
                    when {
                        !applicable -> listOf("—") to TEXT_MUTED
                        names.isEmpty() -> wrapText("sem designação", bodyFm, privW - pad * 2) to TEXT_DANGER
                        else -> names.flatMap { wrapText(it, bodyFm, privW - pad * 2) } to TEXT_DARK
                    }
                }
                val maxLines = maxOf(dLines.size, cells.maxOfOrNull { it.first.size } ?: 1).coerceAtLeast(1)
                RowLayout(m, dLines, cells, maxLines * lineH + pad * 2)
            }

            val pages = mutableListOf<List<RowLayout>>()
            var cur = mutableListOf<RowLayout>()
            var curH = 0
            rows.forEach { r ->
                if (cur.isNotEmpty() && curH + r.height > availBodyH) {
                    pages += cur
                    cur = mutableListOf()
                    curH = 0
                }
                cur += r
                curH += r.height
            }
            if (cur.isNotEmpty() || pages.isEmpty()) pages += cur

            if (pageIndex >= pages.size) return Printable.NO_SUCH_PAGE

            // Banner
            g.color = NAVY
            g.fillRect(x0, y0, w, bannerH)
            g.color = Color.WHITE
            g.font = Font("SansSerif", Font.BOLD, 13)
            val title = "DESIGNAÇÕES — $monthLabel"
            g.drawString(title, x0 + (w - g.fontMetrics.stringWidth(title)) / 2, y0 + 18)
            g.font = Font("SansSerif", Font.PLAIN, 8)
            val sub = "Quadro Mensal de Privilégios da Congregação"
            g.drawString(sub, x0 + (w - g.fontMetrics.stringWidth(sub)) / 2, y0 + 32)

            var y = y0 + bannerH + 8
            if (activePrivileges.isEmpty() || sortedMeetings.isEmpty()) {
                g.color = TEXT_MUTED
                g.font = Font("SansSerif", Font.PLAIN, 10)
                g.drawString("Nenhuma reunião registrada para este mês.", x0, y + 18)
            } else {
                // Header
                g.color = NAVY_SOFT
                g.fillRect(x0, y, w, headerH)
                g.color = BORDER
                g.stroke = BasicStroke(0.6f)
                var x = x0
                g.drawRect(x, y, dateW, headerH)
                g.color = NAVY
                g.font = headerFont
                g.drawString("Data", x + pad, y + pad + headerFm.ascent)
                x += dateW

                headerLines.forEach { lines ->
                    g.color = BORDER
                    g.drawRect(x, y, privW, headerH)
                    g.color = NAVY
                    var ly = y + pad + headerFm.ascent
                    lines.forEach { line ->
                        g.drawString(line, x + (privW - headerFm.stringWidth(line)) / 2, ly)
                        ly += headerFm.height
                    }
                    x += privW
                }
                y += headerH

                pages[pageIndex].forEachIndexed { idx, row ->
                    if (idx % 2 == 1) {
                        g.color = ROW_ALT
                        g.fillRect(x0, y, w, row.height)
                    }
                    var cx = x0
                    g.color = BORDER
                    g.drawRect(cx, y, dateW, row.height)
                    var dy = y + pad + bodyFm.ascent
                    row.dateLines.forEachIndexed { i, line ->
                        g.font = if (i == 0) bodyBoldFont else bodyFont
                        g.color = if (i == 0) TEXT_DARK else TEXT_MUTED
                        g.drawString(line, cx + pad, dy)
                        dy += lineH
                    }
                    cx += dateW

                    g.font = bodyFont
                    row.cells.forEach { (lines, color) ->
                        g.color = BORDER
                        g.drawRect(cx, y, privW, row.height)
                        g.color = color
                        var cy = y + pad + bodyFm.ascent
                        lines.forEach { line ->
                            g.drawString(line, cx + (privW - bodyFm.stringWidth(line)) / 2, cy)
                            cy += lineH
                        }
                        cx += privW
                    }
                    y += row.height
                }
            }

            // Rodapé
            g.color = BORDER
            g.drawLine(x0, y0 + h - 14, x0 + w, y0 + h - 14)
            g.color = TEXT_MUTED
            g.font = Font("SansSerif", Font.PLAIN, 7)
            g.drawString("Designações JW • ${LocalDate.now().format(AssignmentGenerator.DATE_FORMATTER)}", x0, y0 + h - 4)
            val pg = "Página ${pageIndex + 1} de ${pages.size}"
            g.drawString(pg, x0 + w - g.fontMetrics.stringWidth(pg), y0 + h - 4)

            return Printable.PAGE_EXISTS
        }
    }

    private class MeetingListPrintable(
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate>
    ) : Printable {
        private val monthLabel = Datas.mesEAnoEmCaixaAlta(month)
        private val lines: List<PrintLine> = buildList {
            val sortedMeetings = meetings.sortedBy { AssignmentGenerator.parseDate(it.date) }
            val activePrivileges = privileges.filter { it.active }.sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
            val brothersById = brothers.associateBy { it.id }
            val privilegesById = privileges.associateBy { it.id }

            if (sortedMeetings.isEmpty()) {
                add(PrintLine.Text("Nenhuma reunião registrada para este mês.", TEXT_MUTED))
            } else {
                sortedMeetings.forEach { m ->
                    val date = AssignmentGenerator.parseDate(m.date)
                    val weekday = if (date != LocalDate.MIN) Datas.diaDaSemanaCompleto(date) else ""
                    add(PrintLine.Header("${m.date}${if (weekday.isNotBlank()) " — $weekday" else ""} (${m.typeCanonical})", m.theme))

                    val appIds = activePrivileges.filter { p -> date == LocalDate.MIN || AssignmentGenerator.isPrivilegeApplicableToMeeting(p, date, specialDates) }.map { it.id }
                    val extraIds = m.assignments.map { it.privilegeId }.filter { it !in appIds }.distinct()
                    (appIds + extraIds).mapNotNull { privilegesById[it] }.forEach { priv ->
                        val names = m.assignments.filter { it.privilegeId == priv.id }.mapNotNull { brothersById[it.brotherId]?.name }
                        add(
                            PrintLine.Row(
                                left = priv.name,
                                right = if (names.isEmpty()) "Sem designação" else names.joinToString(", "),
                                rightColor = if (names.isEmpty()) TEXT_DANGER else TEXT_ACCENT
                            )
                        )
                    }
                    if (m.program.isNotEmpty()) {
                        add(PrintLine.Subheader("Programa da reunião"))
                        val byPos = m.programAssignments.associate { it.item to it.brotherIds }
                        m.program.forEachIndexed { idx, item ->
                            val title = buildString {
                                if (item.number > 0) append("${item.number}. ")
                                append(item.title)
                                if (item.minutes > 0) append(" (${item.minutes} min)")
                            }
                            val names = byPos[idx + 1].orEmpty().mapNotNull { brothersById[it]?.name }
                            add(
                                PrintLine.Row(
                                    left = title,
                                    right = if (names.isEmpty()) "—" else names.joinToString(" · "),
                                    rightColor = if (names.isEmpty()) TEXT_MUTED else TEXT_ACCENT
                                )
                            )
                        }
                    }
                    add(PrintLine.Spacer)
                }
            }
        }

        override fun print(graphics: Graphics, pageFormat: PageFormat, pageIndex: Int): Int =
            renderLines(graphics as Graphics2D, pageFormat, pageIndex, "LISTA DE DESIGNAÇÕES — $monthLabel", "Detalhamento por Reunião", lines)
    }

    private class BrothersListPrintable(
        brothers: List<Brother>,
        privileges: List<Privilege>
    ) : Printable {
        private val activeBrothers = brothers.filter { it.active }.sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
        private val lines: List<PrintLine> = buildList {
            val activePrivileges = privileges.filter { it.active }.sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
            if (activeBrothers.isEmpty()) {
                add(PrintLine.Text("Nenhum participante ativo cadastrado.", TEXT_MUTED))
            } else {
                activeBrothers.forEach { b ->
                    val tags = buildList {
                        add(b.role.label)
                        if (!b.baptized) add("Não batizado")
                        if (b.trainee) add("Aprendiz")
                        if (b.isSentinelReader) add("Leitor Sentinela") else if (b.isReader) add("Leitor")
                        if (b.phone.isNotBlank()) add(b.phone)
                    }.joinToString(" • ")
                    val auth = activePrivileges
                        .filter { p -> b.role.ordinal >= p.minRole.ordinal && AssignmentGenerator.isAuthorized(b, p) }
                        .map { it.name }
                    add(
                        PrintLine.Row(
                            left = "${b.name} ($tags)",
                            right = if (auth.isEmpty()) "Sem privilégios" else auth.joinToString(", "),
                            rightColor = if (auth.isEmpty()) TEXT_MUTED else TEXT_ACCENT
                        )
                    )
                }
            }
        }

        override fun print(graphics: Graphics, pageFormat: PageFormat, pageIndex: Int): Int =
            renderLines(
                graphics as Graphics2D,
                pageFormat,
                pageIndex,
                "LISTA DE IRMÃOS E PRIVILÉGIOS",
                "${activeBrothers.size} participantes ativos cadastrados",
                lines
            )
    }

    private sealed interface PrintLine {
        data class Header(val title: String, val subtitle: String) : PrintLine
        data class Subheader(val title: String) : PrintLine
        data class Row(val left: String, val right: String, val rightColor: Color) : PrintLine
        data class Text(val value: String, val color: Color) : PrintLine
        object Spacer : PrintLine
    }

    private fun renderLines(
        g: Graphics2D,
        pageFormat: PageFormat,
        pageIndex: Int,
        title: String,
        subtitle: String,
        lines: List<PrintLine>
    ): Int {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

        val x0 = pageFormat.imageableX.toInt()
        val y0 = pageFormat.imageableY.toInt()
        val w = pageFormat.imageableWidth.toInt()
        val h = pageFormat.imageableHeight.toInt()
        val bannerH = 42
        val footerH = 18
        val availH = (h - bannerH - 12 - footerH).coerceAtLeast(80)

        val leftW = (w * 0.48).toInt()
        val rightW = w - leftW
        val regularFont = Font("SansSerif", Font.PLAIN, 9)
        val boldFont = Font("SansSerif", Font.BOLD, 9)
        val fm = g.getFontMetrics(regularFont)
        val lineH = fm.height

        fun lineHeightOf(item: PrintLine): Int = when (item) {
            is PrintLine.Header -> if (item.subtitle.isNotBlank()) 36 else 24
            is PrintLine.Subheader -> 16
            is PrintLine.Text -> wrapText(item.value, fm, w - 8).size * lineH + 6
            is PrintLine.Row -> {
                val l = wrapText(item.left, fm, leftW - 10).size
                val r = wrapText(item.right, fm, rightW - 10).size
                maxOf(l, r) * lineH + 8
            }
            PrintLine.Spacer -> 10
        }

        val pages = mutableListOf<List<PrintLine>>()
        var cur = mutableListOf<PrintLine>()
        var curH = 0
        lines.forEach { item ->
            val ih = lineHeightOf(item)
            if (cur.isNotEmpty() && curH + ih > availH) {
                pages += cur
                cur = mutableListOf()
                curH = 0
            }
            cur += item
            curH += ih
        }
        if (cur.isNotEmpty() || pages.isEmpty()) pages += cur
        if (pageIndex >= pages.size) return Printable.NO_SUCH_PAGE

        g.color = NAVY
        g.fillRect(x0, y0, w, bannerH)
        g.color = Color.WHITE
        g.font = Font("SansSerif", Font.BOLD, 12)
        g.drawString(title, x0 + (w - g.fontMetrics.stringWidth(title)) / 2, y0 + 18)
        g.font = Font("SansSerif", Font.PLAIN, 8)
        g.drawString(subtitle, x0 + (w - g.fontMetrics.stringWidth(subtitle)) / 2, y0 + 32)

        var y = y0 + bannerH + 12
        pages[pageIndex].forEach { item ->
            when (item) {
                is PrintLine.Header -> {
                    val bh = if (item.subtitle.isNotBlank()) 34 else 22
                    g.color = NAVY_SOFT
                    g.fillRect(x0, y, w, bh)
                    g.color = NAVY
                    g.drawRect(x0, y, w, bh)
                    g.font = Font("SansSerif", Font.BOLD, 10)
                    g.drawString(item.title, x0 + 6, y + 14)
                    if (item.subtitle.isNotBlank()) {
                        g.color = TEXT_ACCENT
                        g.font = Font("SansSerif", Font.PLAIN, 8)
                        g.drawString(item.subtitle, x0 + 6, y + 27)
                    }
                    y += bh + 2
                }
                is PrintLine.Subheader -> {
                    g.color = TEXT_MUTED
                    g.font = Font("SansSerif", Font.BOLD, 8)
                    g.drawString(item.title.uppercase(Locale("pt", "BR")), x0 + 4, y + 11)
                    y += 16
                }
                is PrintLine.Text -> {
                    g.color = item.color
                    g.font = regularFont
                    wrapText(item.value, fm, w - 8).forEach { l ->
                        g.drawString(l, x0 + 4, y + fm.ascent)
                        y += lineH
                    }
                    y += 6
                }
                is PrintLine.Row -> {
                    val lLines = wrapText(item.left, fm, leftW - 10)
                    val rLines = wrapText(item.right, fm, rightW - 10)
                    val rh = maxOf(lLines.size, rLines.size) * lineH + 8
                    g.color = BORDER
                    g.drawLine(x0, y + rh, x0 + w, y + rh)
                    g.font = boldFont
                    g.color = TEXT_DARK
                    var ly = y + 4 + fm.ascent
                    lLines.forEach { l -> g.drawString(l, x0 + 4, ly); ly += lineH }
                    g.font = regularFont
                    g.color = item.rightColor
                    var ry = y + 4 + fm.ascent
                    rLines.forEach { r -> g.drawString(r, x0 + leftW + 4, ry); ry += lineH }
                    y += rh
                }
                PrintLine.Spacer -> y += 10
            }
        }

        g.color = BORDER
        g.drawLine(x0, y0 + h - 14, x0 + w, y0 + h - 14)
        g.color = TEXT_MUTED
        g.font = Font("SansSerif", Font.PLAIN, 7)
        g.drawString("Designações JW • ${LocalDate.now().format(AssignmentGenerator.DATE_FORMATTER)}", x0, y0 + h - 4)
        val pg = "Página ${pageIndex + 1} de ${pages.size}"
        g.drawString(pg, x0 + w - g.fontMetrics.stringWidth(pg), y0 + h - 4)

        return Printable.PAGE_EXISTS
    }
}
