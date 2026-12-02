package br.com.willendary.designacoesjw.desktop.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.willendary.designacoesjw.data.UnavailableKind
import br.com.willendary.designacoesjw.desktop.StoreController
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import br.com.willendary.designacoesjw.ui.*
import java.time.LocalDate

@Composable
fun DesktopUnavailabilityScreen(c: StoreController) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showSpecialDatesDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf<UnavailableKind?>(null) }
    var importFeedback by remember { mutableStateOf<String?>(null) }
    val today = remember { LocalDate.now() }

    val allUnavailabilities = remember(c.data.brothers) {
        c.data.brothers.flatMap { b ->
            b.unavailabilities.map { period -> Pair(b, period) }
        }.sortedByDescending { AssignmentGenerator.parseDate(it.second.startDate) }
    }

    val filtered = remember(allUnavailabilities, searchQuery, kindFilter) {
        val q = AssignmentGenerator.normalizeName(searchQuery)
        allUnavailabilities.filter { (b, period) ->
            val matchesName = q.isBlank() ||
                AssignmentGenerator.normalizeName(b.name).contains(q) ||
                AssignmentGenerator.normalizeName(period.reason).contains(q)
            val matchesKind = kindFilter == null || period.kind == kindFilter
            matchesName && matchesKind
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(JwTheme.spacing.md)) {
        JwPageHeader(
            title = "Ausências e Bloqueios",
            subtitle = "Férias, viagens, apoio em outra língua e datas especiais (Assembleia, Congresso e Visita)."
        ) {
            OutlinedButton(
                onClick = { showSpecialDatesDialog = true },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Event, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Datas importantes (${c.data.specialDates.size})")
            }
            FilledTonalButton(
                onClick = { showImportDialog = true },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Language, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Importar outra língua")
            }
            Button(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Registrar")
            }
        }

        importFeedback?.let { msg ->
            JwCard(destaque = true) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(msg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { importFeedback = null }) {
                        Icon(Icons.Default.Close, "Fechar", Modifier.size(18.dp))
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(JwTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Buscar irmão ou motivo") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (searchQuery.isNotBlank()) {
                    { IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, null) } }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = kindFilter == null,
                onClick = { kindFilter = null },
                label = { Text("Todos (${allUnavailabilities.size})") }
            )
            FilterChip(
                selected = kindFilter == UnavailableKind.ABSENCE,
                onClick = { kindFilter = if (kindFilter == UnavailableKind.ABSENCE) null else UnavailableKind.ABSENCE },
                label = { Text("Ausências") }
            )
            FilterChip(
                selected = kindFilter == UnavailableKind.OTHER_CONGREGATION,
                onClick = {
                    kindFilter = if (kindFilter == UnavailableKind.OTHER_CONGREGATION) null else UnavailableKind.OTHER_CONGREGATION
                },
                label = { Text("Outra língua") }
            )
        }

        if (filtered.isEmpty()) {
            JwCard {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(JwTheme.spacing.sm)
                ) {
                    Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(40.dp), tint = JwTheme.colors.sucesso)
                    JwCardTitle("Nenhum bloqueio registrado")
                    Text(
                        "Todos os irmãos ativos estão disponíveis para receber designações nas reuniões.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(JwTheme.spacing.sm), modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { "${it.first.id}_${it.second.id}" }) { (brother, period) ->
                    val startDate = AssignmentGenerator.parseDate(period.startDate)
                    val endDate = AssignmentGenerator.parseDate(period.endDate)
                    val isCurrentlyAbsent = !today.isBefore(startDate) && !today.isAfter(endDate)
                    val isPast = today.isAfter(endDate)
                    val isOtherLang = period.kind == UnavailableKind.OTHER_CONGREGATION

                    JwCard {
                        JwCardRail(
                            when {
                                isCurrentlyAbsent -> JwTheme.colors.perigo
                                isPast -> JwTheme.colors.grade
                                isOtherLang -> MaterialTheme.colorScheme.primary
                                else -> JwTheme.colors.sucesso
                            }
                        )

                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(JwTheme.spacing.xs)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JwTheme.spacing.sm)) {
                                    Text(brother.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    JwPillBadge(
                                        text = when {
                                            isCurrentlyAbsent -> "Hoje"
                                            isPast -> "Passada"
                                            isOtherLang -> "Outra língua"
                                            else -> "Programada"
                                        },
                                        containerColor = when {
                                            isCurrentlyAbsent -> JwTheme.colors.perigo.copy(alpha = 0.14f)
                                            isPast -> MaterialTheme.colorScheme.surfaceVariant
                                            isOtherLang -> MaterialTheme.colorScheme.primaryContainer
                                            else -> JwTheme.colors.sucessoContainer
                                        },
                                        contentColor = when {
                                            isCurrentlyAbsent -> JwTheme.colors.perigo
                                            isPast -> MaterialTheme.colorScheme.onSurfaceVariant
                                            isOtherLang -> MaterialTheme.colorScheme.primary
                                            else -> JwTheme.colors.sucesso
                                        }
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JwTheme.spacing.sm)) {
                                    Icon(Icons.Default.DateRange, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        if (period.startDate == period.endDate) "Dia ${period.startDate}" else "De ${period.startDate} até ${period.endDate}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (period.reason.isNotBlank()) {
                                        Text("•", color = MaterialTheme.colorScheme.outline)
                                        Text(period.reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            IconButton(onClick = { c.removeUnavailability(brother.id, period.id) }) {
                                Icon(Icons.Default.Delete, "Remover bloqueio", modifier = Modifier.size(20.dp), tint = JwTheme.colors.perigo)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        JwAddUnavailabilityDialog(
            brothers = c.data.brothers,
            onDismiss = { showAddDialog = false },
            onAdd = { bId, start, end, reason, kind ->
                c.addUnavailability(bId, start, end, reason, kind)
                showAddDialog = false
            }
        )
    }

    if (showImportDialog) {
        JwImportOtherCongregationDialog(
            brothers = c.data.brothers,
            onDismiss = { showImportDialog = false },
            onConfirm = { matches ->
                val count = c.importOtherCongregationMatches(matches)
                importFeedback = if (count > 0) {
                    "$count bloqueio(s) de outra congregação importados com sucesso."
                } else {
                    "Todos os bloqueios selecionados já estavam cadastrados."
                }
                showImportDialog = false
            }
        )
    }

    if (showSpecialDatesDialog) {
        JwSpecialDatesDialog(
            specialDates = c.data.specialDates,
            canEdit = true,
            onAdd = { s, e, k, n -> c.addSpecialDate(s, e, k, n) },
            onRemove = { c.removeSpecialDate(it) },
            onDismiss = { showSpecialDatesDialog = false }
        )
    }
}
