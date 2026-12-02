package br.com.willendary.designacoesjw.screens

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
import br.com.willendary.designacoesjw.AppViewModel
import br.com.willendary.designacoesjw.data.UnavailableKind
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import br.com.willendary.designacoesjw.ui.*
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnavailabilityScreen(vm: AppViewModel) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showSpecialDatesDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf<UnavailableKind?>(null) }
    var importFeedback by remember { mutableStateOf<String?>(null) }
    val today = remember { LocalDate.now() }

    val brothers = vm.brothers.value
    val allUnavailabilities = remember(brothers) {
        brothers.flatMap { b ->
            b.unavailabilities.map { period -> Pair(b, period) }
        }.sortedByDescending { AssignmentGenerator.parseDate(it.second.startDate) }
    }

    val filteredList = remember(allUnavailabilities, searchQuery, kindFilter) {
        val q = AssignmentGenerator.normalizeName(searchQuery)
        allUnavailabilities.filter { (brother, period) ->
            val matchesName = q.isBlank() ||
                AssignmentGenerator.normalizeName(brother.name).contains(q) ||
                AssignmentGenerator.normalizeName(period.reason).contains(q)
            val matchesKind = kindFilter == null || period.kind == kindFilter
            matchesName && matchesKind
        }
    }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Registrar") },
                shape = RoundedCornerShape(16.dp)
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            item {
                JwPageHeader(
                    title = "Ausências e Bloqueios",
                    subtitle = "Férias, viagens, apoio em outra língua e datas especiais da congregação."
                )
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = { showImportDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Language, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importar outra língua", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showSpecialDatesDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Event, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Datas (${vm.specialDates.value.size})", maxLines = 1)
                    }
                }
            }

            importFeedback?.let { msg ->
                item {
                    JwCard(destaque = true) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = { importFeedback = null }) {
                                Icon(Icons.Default.Close, "Fechar", Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            item {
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
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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
            }

            if (filteredList.isEmpty()) {
                item {
                    JwCard {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(38.dp), tint = JwTheme.colors.sucesso)
                            Text("Nenhum bloqueio encontrado", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Use \"Registrar\" ou \"Importar outra língua\" para informar datas em que um irmão não pode ser escalado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(filteredList, key = { "${it.first.id}_${it.second.id}" }) { (brother, period) ->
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.DateRange, null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    if (period.startDate == period.endDate) "Dia ${period.startDate}" else "De ${period.startDate} até ${period.endDate}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            if (period.reason.isNotBlank()) {
                                Text(period.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        IconButton(onClick = { vm.removeUnavailability(brother.id, period.id) }) {
                            Icon(Icons.Default.Delete, "Remover", modifier = Modifier.size(20.dp), tint = JwTheme.colors.perigo)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        JwAddUnavailabilityDialog(
            brothers = brothers,
            onDismiss = { showAddDialog = false },
            onAdd = { brotherId, start, end, reason, kind ->
                vm.addUnavailability(brotherId, start, end, reason, kind)
                showAddDialog = false
            }
        )
    }

    if (showImportDialog) {
        JwImportOtherCongregationDialog(
            brothers = brothers,
            onDismiss = { showImportDialog = false },
            onConfirm = { matches ->
                val count = vm.importOtherCongregationMatches(matches)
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
            specialDates = vm.specialDates.value,
            canEdit = vm.can(br.com.willendary.designacoesjw.data.AppPermissions.MANAGE_SETTINGS),
            onAdd = { s, e, k, n -> vm.addSpecialDate(s, e, k, n) },
            onRemove = { vm.removeSpecialDate(it) },
            onDismiss = { showSpecialDatesDialog = false }
        )
    }
}
