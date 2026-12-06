package br.com.willendary.designacoesjw.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.willendary.designacoesjw.AppViewModel
import br.com.willendary.designacoesjw.ReportGenerator
import br.com.willendary.designacoesjw.export.ReportLayout
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import br.com.willendary.designacoesjw.ui.JwCard
import br.com.willendary.designacoesjw.ui.JwTheme
import br.com.willendary.designacoesjw.ui.corDeContorno
import br.com.willendary.designacoesjw.util.Datas
import br.com.willendary.designacoesjw.util.TextOrder
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintReportScreen(
    vm: AppViewModel,
    // Mês controlado de fora: o quadro do mês e a exportação de imagens abrem
    // a partir desta tela e precisam mostrar o mesmo mês. Com o estado aqui
    // dentro, trocar de mês num diálogo deixava o relatório mostrando outro.
    month: YearMonth = YearMonth.now(),
    onMonthChange: (YearMonth) -> Unit = {}
) {
    val context = LocalContext.current
    val selectedMonth = month
    var selectedLayout by remember { mutableStateOf(ReportLayout.MONTHLY_GRID) }

    val monthPrefix = remember(selectedMonth) {
        selectedMonth.format(java.time.format.DateTimeFormatter.ofPattern("MM/yyyy"))
    }
    val rotuloMes = remember(selectedMonth) {
        Datas.mesEAno(selectedMonth)
    }
    val monthMeetings = vm.meetings.value.filter { it.date.endsWith("/$monthPrefix") }
        .sortedBy { AssignmentGenerator.parseDate(it.date) }

    val brothersMap = vm.brothers.value.associateBy { it.id }
    val privilegesMap = vm.privileges.value.associateBy { it.id }
    val activePrivileges = vm.privileges.value
        .filter { it.active }
        .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }
    val activeBrothers = vm.brothers.value
        .filter { it.active }
        .sortedWith { a, b -> TextOrder.ptBr.compare(a.name, b.name) }

    val hasContent = when (selectedLayout) {
        ReportLayout.BROTHERS_LIST -> activeBrothers.isNotEmpty()
        else -> monthMeetings.isNotEmpty()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Seletor de Mês
        if (selectedLayout != ReportLayout.BROTHERS_LIST) {
            item {
                JwCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onMonthChange(selectedMonth.minusMonths(1)) }) {
                            Icon(Icons.Default.ChevronLeft, "Mês anterior")
                        }
                        Text(
                            rotuloMes,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { onMonthChange(selectedMonth.plusMonths(1)) }) {
                            Icon(Icons.Default.ChevronRight, "Próximo mês")
                        }
                    }
                }
            }
        }

        // Tipo de lista a exportar/imprimir
        item {
            JwCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Formato da lista",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportLayout.entries.forEach { layout ->
                            FilterChip(
                                selected = selectedLayout == layout,
                                onClick = { selectedLayout = layout },
                                label = { Text(layout.label) }
                            )
                        }
                    }
                    Text(
                        selectedLayout.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Ações principais: PDF, Word (.docx) e Imprimir
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = hasContent,
                        onClick = {
                            ReportGenerator.sharePdf(
                                context = context,
                                month = selectedMonth,
                                meetings = monthMeetings,
                                brothers = vm.brothers.value,
                                privileges = vm.privileges.value,
                                layout = selectedLayout,
                                specialDates = vm.specialDates.value
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exportar PDF")
                    }
                    Button(
                        enabled = hasContent,
                        onClick = {
                            ReportGenerator.shareDocx(
                                context = context,
                                month = selectedMonth,
                                meetings = monthMeetings,
                                brothers = vm.brothers.value,
                                privileges = vm.privileges.value,
                                layout = selectedLayout,
                                specialDates = vm.specialDates.value
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Description, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Word (.docx)")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        enabled = hasContent,
                        onClick = {
                            ReportGenerator.printPdf(
                                context = context,
                                month = selectedMonth,
                                meetings = monthMeetings,
                                brothers = vm.brothers.value,
                                privileges = vm.privileges.value,
                                layout = selectedLayout,
                                specialDates = vm.specialDates.value
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Print, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Imprimir")
                    }
                    OutlinedButton(
                        enabled = hasContent,
                        onClick = {
                            val textReport = buildTextReport(
                                selectedLayout = selectedLayout,
                                selectedMonth = selectedMonth,
                                monthMeetings = monthMeetings,
                                activeBrothers = activeBrothers,
                                activePrivileges = activePrivileges,
                                brothersMap = brothersMap,
                                privilegesMap = privilegesMap
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Designações JW — ${selectedLayout.label}")
                                putExtra(Intent.EXTRA_TEXT, textReport)
                            }
                            context.startActivity(Intent.createChooser(intent, "Compartilhar Texto"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Texto")
                    }
                }

                if (selectedLayout != ReportLayout.BROTHERS_LIST) {
                    OutlinedButton(
                        enabled = monthMeetings.isNotEmpty(),
                        onClick = {
                            ReportGenerator.shareIcs(
                                context = context,
                                month = selectedMonth,
                                meetings = monthMeetings,
                                brothers = vm.brothers.value,
                                privileges = vm.privileges.value
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exportar Calendário (.ics)")
                    }
                }
            }
        }

        // Pré-visualização da folha A4
        item {
            JwCard(destaque = true) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        when (selectedLayout) {
                            ReportLayout.BROTHERS_LIST -> "LISTA DE IRMÃOS E PRIVILÉGIOS"
                            ReportLayout.MEETING_LIST -> "LISTA DE DESIGNAÇÕES POR REUNIÃO"
                            ReportLayout.MONTHLY_GRID -> "PROGRAMA DE DESIGNAÇÕES DA CONGREGAÇÃO"
                        },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        if (selectedLayout == ReportLayout.BROTHERS_LIST) {
                            "${activeBrothers.size} participantes ativos"
                        } else {
                            rotuloMes
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                when (selectedLayout) {
                    ReportLayout.BROTHERS_LIST -> {
                        if (activeBrothers.isEmpty()) {
                            Text(
                                "Nenhum irmão ativo cadastrado.",
                                modifier = Modifier.fillMaxWidth().padding(vertical = JwTheme.spacing.xl),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.outline
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                activeBrothers.forEach { brother ->
                                    val auth = activePrivileges
                                        .filter { p -> brother.role.ordinal >= p.minRole.ordinal && AssignmentGenerator.isAuthorized(brother, p) }
                                        .map { it.name }
                                    val tags = buildList {
                                        add(brother.role.label)
                                        if (!brother.baptized) add("Não batizado")
                                        if (brother.trainee) add("Aprendiz")
                                    }.joinToString(" • ")
                                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Text(brother.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        Text(tags, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            if (auth.isEmpty()) "Sem privilégios" else auth.joinToString(", "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (auth.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    HorizontalDivider(color = corDeContorno())
                                }
                            }
                        }
                    }

                    ReportLayout.MEETING_LIST -> {
                        if (monthMeetings.isEmpty()) {
                            EmptyMonthHint()
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                monthMeetings.forEach { meeting ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "${meeting.date} — ${meeting.typeCanonical}",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (meeting.assignments.isEmpty()) {
                                            Text("Sem designações preenchidas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                        } else {
                                            meeting.assignments.forEach { a ->
                                                val priv = privilegesMap[a.privilegeId]?.name ?: "Privilégio"
                                                val name = brothersMap[a.brotherId]?.name ?: "—"
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text(priv, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                                    Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = corDeContorno())
                                }
                            }
                        }
                    }

                    ReportLayout.MONTHLY_GRID -> {
                        if (monthMeetings.isEmpty()) {
                            EmptyMonthHint()
                        } else {
                            val scrollState = rememberScrollState()
                            Column(Modifier.horizontalScroll(scrollState)) {
                                Row(
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                                        .padding(vertical = JwTheme.spacing.sm, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Data", fontWeight = FontWeight.Bold, modifier = Modifier.width(90.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                                    Text("Reunião", fontWeight = FontWeight.Bold, modifier = Modifier.width(130.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                                    activePrivileges.forEach { priv ->
                                        Text(priv.name, fontWeight = FontWeight.Bold, modifier = Modifier.width(120.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                HorizontalDivider(color = corDeContorno())

                                monthMeetings.forEachIndexed { idx, meeting ->
                                    val rowBg = if (idx % 2 == 0) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    Row(
                                        modifier = Modifier
                                            .background(rowBg)
                                            .padding(vertical = JwTheme.spacing.sm, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(meeting.date, modifier = Modifier.width(90.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                        Text(meeting.typeCanonical, modifier = Modifier.width(130.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                                        activePrivileges.forEach { priv ->
                                            val assigned = meeting.assignments
                                                .filter { it.privilegeId == priv.id }
                                                .mapNotNull { brothersMap[it.brotherId]?.name }
                                            Text(
                                                assigned.joinToString("\n").ifBlank { "—" },
                                                modifier = Modifier.width(120.dp),
                                                textAlign = TextAlign.Center,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (assigned.isNotEmpty()) FontWeight.Medium else FontWeight.Normal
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

@Composable
private fun EmptyMonthHint() {
    Text(
        "Nenhuma reunião gerada para este mês.",
        modifier = Modifier.fillMaxWidth().padding(vertical = JwTheme.spacing.xl),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.outline
    )
    Text(
        "Gere a escala do mês em 'Escala' e volte aqui para imprimir ou exportar em PDF ou Word.",
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
}

private fun buildTextReport(
    selectedLayout: ReportLayout,
    selectedMonth: YearMonth,
    monthMeetings: List<br.com.willendary.designacoesjw.data.Meeting>,
    activeBrothers: List<br.com.willendary.designacoesjw.data.Brother>,
    activePrivileges: List<br.com.willendary.designacoesjw.data.Privilege>,
    brothersMap: Map<Long, br.com.willendary.designacoesjw.data.Brother>,
    privilegesMap: Map<Long, br.com.willendary.designacoesjw.data.Privilege>
): String = buildString {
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
        appendLine("PROGRAMA DE DESIGNAÇÕES — ${Datas.mesEAnoEmCaixaAlta(selectedMonth)}")
        appendLine("==========================================")
        monthMeetings.forEach { m ->
            appendLine("\n${m.date} (${m.typeCanonical})")
            m.assignments.forEach { a ->
                val priv = privilegesMap[a.privilegeId]?.name ?: "Parte"
                val name = brothersMap[a.brotherId]?.name ?: "?"
                appendLine("• $priv: $name")
            }
        }
    }
}
