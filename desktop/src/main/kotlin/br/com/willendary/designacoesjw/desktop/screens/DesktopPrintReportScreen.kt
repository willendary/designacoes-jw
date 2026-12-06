package br.com.willendary.designacoesjw.desktop.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.willendary.designacoesjw.desktop.StoreController
import br.com.willendary.designacoesjw.export.ReportLayout
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import br.com.willendary.designacoesjw.ui.JwCard
import br.com.willendary.designacoesjw.ui.JwTheme
import br.com.willendary.designacoesjw.ui.corDeContorno
import br.com.willendary.designacoesjw.ui.superficieDeCartao
import br.com.willendary.designacoesjw.util.Datas
import br.com.willendary.designacoesjw.util.TextOrder
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun DesktopPrintReportScreen(
    c: StoreController,
    month: YearMonth? = null,
    onMonthChange: ((YearMonth) -> Unit)? = null
) {
    var internalMonth by remember { mutableStateOf(YearMonth.now()) }
    val selectedMonth = month ?: internalMonth
    val setMonth: (YearMonth) -> Unit = { next ->
        internalMonth = next
        onMonthChange?.invoke(next)
    }

    var selectedLayout by remember { mutableStateOf(ReportLayout.MONTHLY_GRID) }
    var actionMessage by remember { mutableStateOf<String?>(null) }
    var lastExportedFile by remember { mutableStateOf<File?>(null) }

    val monthPrefix = remember(selectedMonth) {
        selectedMonth.format(DateTimeFormatter.ofPattern("MM/yyyy"))
    }
    val monthMeetings = c.data.meetings.filter { it.date.endsWith("/$monthPrefix") }
        .sortedBy { AssignmentGenerator.parseDate(it.date) }

    val brothersMap = c.data.brothers.associateBy { it.id }
    val privilegesMap = c.data.privileges.associateBy { it.id }
    val activePrivileges = c.data.privileges
        .filter { it.active }
        .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
    val activeBrothers = c.data.brothers
        .filter { it.active }
        .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }

    val monthFormatted = Datas.mesEAno(selectedMonth)
    val hasContent = when (selectedLayout) {
        ReportLayout.BROTHERS_LIST -> activeBrothers.isNotEmpty()
        else -> monthMeetings.isNotEmpty()
    }

    Column(verticalArrangement = Arrangement.spacedBy(JwTheme.spacing.md), modifier = Modifier.fillMaxSize()) {
        // Cabeçalho da Tela
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Imprimir e Exportar Listas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Exporte em PDF, documento Word (.docx), HTML ou imprima diretamente",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                // Seletor de formato da lista
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ReportLayout.entries.forEach { layout ->
                        FilterChip(
                            selected = selectedLayout == layout,
                            onClick = { selectedLayout = layout },
                            label = { Text(layout.label) }
                        )
                    }
                }
            }

            // Barra de Ações: PDF, Word (.docx), Imprimir, HTML, Texto, iCal
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    enabled = hasContent,
                    onClick = {
                        try {
                            val file = c.exportPdfReport(selectedMonth, selectedLayout)
                            lastExportedFile = file
                            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                                runCatching { Desktop.getDesktop().open(file) }
                            }
                            actionMessage = "PDF salvo em: ${file.absolutePath}"
                        } catch (e: Exception) {
                            actionMessage = "Erro ao gerar PDF: ${e.message}"
                        }
                    }
                ) {
                    Icon(Icons.Default.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar PDF")
                }

                Button(
                    enabled = hasContent,
                    onClick = {
                        try {
                            val file = c.exportDocxReport(selectedMonth, selectedLayout)
                            lastExportedFile = file
                            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                                runCatching { Desktop.getDesktop().open(file) }
                            }
                            actionMessage = "Documento Word (.docx) salvo em: ${file.absolutePath}"
                        } catch (e: Exception) {
                            actionMessage = "Erro ao gerar documento Word: ${e.message}"
                        }
                    }
                ) {
                    Icon(Icons.Default.Description, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar Word (.docx)")
                }

                FilledTonalButton(
                    enabled = hasContent,
                    onClick = {
                        try {
                            val printed = c.printReport(selectedMonth, selectedLayout)
                            actionMessage = if (printed) {
                                "Documento enviado para impressão."
                            } else {
                                "Impressão cancelada."
                            }
                        } catch (e: Exception) {
                            actionMessage = "Erro ao imprimir: ${e.message}"
                        }
                    }
                ) {
                    Icon(Icons.Default.Print, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Imprimir")
                }

                if (selectedLayout != ReportLayout.BROTHERS_LIST) {
                    OutlinedButton(
                        enabled = monthMeetings.isNotEmpty(),
                        onClick = {
                            try {
                                val file = c.exportHtmlReport(selectedMonth)
                                lastExportedFile = file
                                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                                    runCatching { Desktop.getDesktop().open(file) }
                                }
                                actionMessage = "Relatório HTML gerado em: ${file.name}"
                            } catch (e: Exception) {
                                actionMessage = "Erro ao gerar HTML: ${e.message}"
                            }
                        }
                    ) {
                        Icon(Icons.Default.Language, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("HTML")
                    }

                    OutlinedButton(
                        enabled = monthMeetings.isNotEmpty(),
                        onClick = {
                            try {
                                val file = c.exportIcsReport(selectedMonth)
                                lastExportedFile = file
                                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                                    runCatching { Desktop.getDesktop().open(file.parentFile) }
                                }
                                actionMessage = "Calendário iCal salvo: ${file.name}"
                            } catch (e: Exception) {
                                actionMessage = "Erro ao exportar iCal: ${e.message}"
                            }
                        }
                    ) {
                        Icon(Icons.Default.CalendarToday, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("iCal (.ics)")
                    }
                }

                OutlinedButton(
                    enabled = hasContent,
                    onClick = {
                        try {
                            val textReport = buildString {
                                if (selectedLayout == ReportLayout.BROTHERS_LIST) {
                                    appendLine("LISTA DE IRMÃOS E PRIVILÉGIOS")
                                    appendLine("==========================================")
                                    activeBrothers.forEach { b ->
                                        val auth = activePrivileges
                                            .filter { p -> b.role.ordinal >= p.minRole.ordinal && AssignmentGenerator.isAuthorized(b, p) }
                                            .map { it.name }
                                        val extra = buildList {
                                            add(b.role.label)
                                            if (b.trainee) add("Aprendiz")
                                            if (!b.baptized) add("Não batizado")
                                        }.joinToString(", ")
                                        appendLine("• ${b.name} ($extra): ${auth.joinToString(", ").ifBlank { "Sem privilégios" }}")
                                    }
                                } else {
                                    appendLine("PROGRAMA DE DESIGNAÇÕES — $monthFormatted")
                                    appendLine("==========================================")
                                    monthMeetings.forEach { m ->
                                        appendLine("\n${m.date} (${m.typeCanonical})")
                                        m.assignments.forEach { a ->
                                            val priv = privilegesMap[a.privilegeId]?.name ?: "Parte"
                                            val name = brothersMap[a.brotherId]?.name ?: "?"
                                            appendLine("  • $priv: $name")
                                        }
                                    }
                                }
                            }
                            val sel = StringSelection(textReport)
                            Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, null)
                            actionMessage = "Lista copiada para a área de transferência!"
                        } catch (e: Exception) {
                            actionMessage = "Erro ao copiar: ${e.message}"
                        }
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copiar Texto")
                }
            }
        }

        // Seletor de Mês e Mensagem de Status
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectedLayout != ReportLayout.BROTHERS_LIST) {
                JwCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { setMonth(selectedMonth.minusMonths(1)) }) {
                            Icon(Icons.Default.ChevronLeft, "Mês anterior", modifier = Modifier.size(22.dp))
                        }
                        Text(
                            monthFormatted,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(onClick = { setMonth(selectedMonth.plusMonths(1)) }) {
                            Icon(Icons.Default.ChevronRight, "Próximo mês", modifier = Modifier.size(22.dp))
                        }
                    }
                }
            } else {
                Text(
                    selectedLayout.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            actionMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        lastExportedFile?.parentFile?.let { folder ->
                            TextButton(onClick = {
                                if (Desktop.isDesktopSupported()) runCatching { Desktop.getDesktop().open(folder) }
                            }) {
                                Text("Abrir pasta")
                            }
                        }
                        IconButton(onClick = { actionMessage = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Visualização da Folha Diagramada (Folha A4)
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            color = superficieDeCartao(isSystemInDarkTheme()),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, corDeContorno())
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            when (selectedLayout) {
                                ReportLayout.BROTHERS_LIST -> "LISTA DE IRMÃOS E PRIVILÉGIOS"
                                ReportLayout.MEETING_LIST -> "LISTA DE DESIGNAÇÕES POR REUNIÃO"
                                ReportLayout.MONTHLY_GRID -> "PROGRAMA DE DESIGNAÇÕES DA CONGREGAÇÃO"
                            },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (selectedLayout == ReportLayout.BROTHERS_LIST) {
                                "${activeBrothers.size} participantes ativos cadastrados"
                            } else {
                                monthFormatted.uppercase()
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            thickness = 2.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        )
                    }
                }

                when (selectedLayout) {
                    ReportLayout.BROTHERS_LIST -> {
                        if (activeBrothers.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                                    Text("Nenhum irmão ativo cadastrado.", color = MaterialTheme.colorScheme.outline)
                                }
                            }
                        } else {
                            item {
                                Column(Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(6.dp))
                                            .padding(vertical = 10.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("NOME", fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.28f), style = MaterialTheme.typography.labelLarge)
                                        Text("CARGO / SITUAÇÃO", fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.24f), style = MaterialTheme.typography.labelLarge)
                                        Text("TELEFONE", fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.16f), style = MaterialTheme.typography.labelLarge)
                                        Text("PRIVILÉGIOS", fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.32f), style = MaterialTheme.typography.labelLarge)
                                    }
                                    HorizontalDivider(thickness = 2.dp, color = corDeContorno())
                                    activeBrothers.forEach { brother ->
                                        val tags = buildList {
                                            add(brother.role.label)
                                            if (!brother.baptized) add("Não batizado")
                                            if (brother.trainee) add("Aprendiz")
                                            if (brother.isSentinelReader) add("Leitor Sentinela") else if (brother.isReader) add("Leitor")
                                        }.joinToString(" • ")
                                        val auth = activePrivileges
                                            .filter { p -> brother.role.ordinal >= p.minRole.ordinal && AssignmentGenerator.isAuthorized(brother, p) }
                                            .map { it.name }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(brother.name, modifier = Modifier.weight(0.28f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            Text(tags, modifier = Modifier.weight(0.24f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(brother.phone.ifBlank { "—" }, modifier = Modifier.weight(0.16f), style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                if (auth.isEmpty()) "Sem privilégios" else auth.joinToString(", "),
                                                modifier = Modifier.weight(0.32f),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (auth.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        HorizontalDivider(color = corDeContorno())
                                    }
                                }
                            }
                        }
                    }

                    ReportLayout.MEETING_LIST -> {
                        if (monthMeetings.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        "Nenhuma reunião programada para este mês.\nGere as reuniões na aba 'Escala de Privilégios'.",
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.outline,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }
                        } else {
                            monthMeetings.forEach { meeting ->
                                item(key = meeting.id) {
                                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "${meeting.date} — ${meeting.typeCanonical}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (meeting.assignments.isEmpty()) {
                                            Text("Sem designações preenchidas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                        } else {
                                            meeting.assignments.forEach { a ->
                                                val priv = privilegesMap[a.privilegeId]?.name ?: "Privilégio"
                                                val name = brothersMap[a.brotherId]?.name ?: "—"
                                                Row(
                                                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(priv, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                    Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                        HorizontalDivider(color = corDeContorno())
                                    }
                                }
                            }
                        }
                    }

                    ReportLayout.MONTHLY_GRID -> {
                        if (monthMeetings.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "Nenhuma reunião programada para este mês.\nGere as reuniões na aba 'Escala de Privilégios'.",
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.outline,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }
                        } else {
                            item {
                                val scrollState = rememberScrollState()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(scrollState)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(6.dp))
                                            .padding(vertical = 10.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("DATA", fontWeight = FontWeight.Bold, modifier = Modifier.width(110.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                                        Text("REUNIÃO", fontWeight = FontWeight.Bold, modifier = Modifier.width(160.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                                        activePrivileges.forEach { priv ->
                                            Text(priv.name.uppercase(), fontWeight = FontWeight.Bold, modifier = Modifier.width(150.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }

                                    HorizontalDivider(thickness = 2.dp, color = corDeContorno())

                                    monthMeetings.forEach { meeting ->
                                        Row(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                meeting.date,
                                                modifier = Modifier.width(110.dp),
                                                textAlign = TextAlign.Center,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                meeting.typeCanonical,
                                                modifier = Modifier.width(160.dp),
                                                textAlign = TextAlign.Center,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            activePrivileges.forEach { priv ->
                                                val assigned = meeting.assignments
                                                    .filter { it.privilegeId == priv.id }
                                                    .mapNotNull { brothersMap[it.brotherId]?.name }

                                                Text(
                                                    assigned.joinToString("\n").ifBlank { "—" },
                                                    modifier = Modifier.width(150.dp),
                                                    textAlign = TextAlign.Center,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (assigned.isNotEmpty()) FontWeight.Medium else FontWeight.Normal,
                                                    color = if (assigned.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = corDeContorno())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
