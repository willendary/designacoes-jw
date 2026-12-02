package br.com.willendary.designacoesjw.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.UnavailableKind
import br.com.willendary.designacoesjw.export.ImportedUnavailabilityMatch
import br.com.willendary.designacoesjw.export.OtherCongregationImporter
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import java.time.LocalDate

/**
 * Diálogo unificado (Android + Desktop) para registrar ausência ou bloqueio por
 * apoio em outra congregação/idioma, com busca instantânea por nome do irmão.
 */
@Composable
fun JwAddUnavailabilityDialog(
    brothers: List<Brother>,
    initialKind: UnavailableKind = UnavailableKind.ABSENCE,
    onDismiss: () -> Unit,
    onAdd: (brotherId: Long, startDate: String, endDate: String, reason: String, kind: UnavailableKind) -> Unit
) {
    val sortedBrothers = remember(brothers) {
        brothers.filter { it.active }.sortedBy { AssignmentGenerator.normalizeName(it.name) }
    }
    var brotherQuery by remember { mutableStateOf("") }
    var selectedBrotherId by remember { mutableStateOf<Long?>(null) }
    var kind by remember { mutableStateOf(initialKind) }
    var startDate by remember { mutableStateOf(LocalDate.now().format(AssignmentGenerator.DATE_FORMATTER)) }
    var endDate by remember {
        mutableStateOf(
            if (initialKind == UnavailableKind.OTHER_CONGREGATION) {
                LocalDate.now().format(AssignmentGenerator.DATE_FORMATTER)
            } else {
                LocalDate.now().plusWeeks(1).format(AssignmentGenerator.DATE_FORMATTER)
            }
        )
    }
    var reason by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val filteredBrothers = remember(sortedBrothers, brotherQuery) {
        val q = AssignmentGenerator.normalizeName(brotherQuery)
        if (q.isBlank()) sortedBrothers
        else sortedBrothers.filter { AssignmentGenerator.normalizeName(it.name).contains(q) }
    }
    val selectedBrother = remember(sortedBrothers, selectedBrotherId) {
        sortedBrothers.firstOrNull { it.id == selectedBrotherId }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (kind == UnavailableKind.OTHER_CONGREGATION) "Bloqueio: Outra Congregação" else "Registrar Ausência",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "O irmão não será escalado automaticamente nas datas informadas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().widthIn(min = 300.dp, max = 480.dp)
            ) {
                // Tipo: Ausência vs Outra congregação/idioma
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = kind == UnavailableKind.ABSENCE,
                        onClick = { kind = UnavailableKind.ABSENCE },
                        label = { Text("Ausência / Férias") },
                        leadingIcon = { Icon(Icons.Default.DateRange, null, Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = kind == UnavailableKind.OTHER_CONGREGATION,
                        onClick = {
                            kind = UnavailableKind.OTHER_CONGREGATION
                            endDate = startDate
                        },
                        label = { Text("Outra língua") },
                        leadingIcon = { Icon(Icons.Default.Place, null, Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Busca por nome do irmão
                OutlinedTextField(
                    value = brotherQuery,
                    onValueChange = { brotherQuery = it },
                    label = { Text("Buscar irmão pelo nome") },
                    placeholder = { Text("Digite o nome para filtrar...") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = if (brotherQuery.isNotBlank()) {
                        { IconButton(onClick = { brotherQuery = "" }) { Icon(Icons.Default.Clear, null) } }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Lista pesquisável compacta
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, corDeContorno()),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 168.dp)
                ) {
                    if (filteredBrothers.isEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "Nenhum irmão encontrado com \"$brotherQuery\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(4.dp)) {
                            items(filteredBrothers, key = { it.id }) { brother ->
                                val isSelected = brother.id == selectedBrotherId
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedBrotherId = brother.id }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            if (isSelected) Icons.Default.CheckCircle else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            brother.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (selectedBrother != null) {
                    Text(
                        "Selecionado: ${selectedBrother.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = {
                            startDate = it
                            if (kind == UnavailableKind.OTHER_CONGREGATION) endDate = it
                        },
                        label = { Text("Início (dd/MM/yyyy)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("Fim (dd/MM/yyyy)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = {
                        Text(
                            if (kind == UnavailableKind.OTHER_CONGREGATION) {
                                "Observação (ex: Reunião Espanhol, Grupo Libras)"
                            } else {
                                "Motivo (ex: Viagem, Férias, Saúde)"
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bId = selectedBrotherId
                    if (bId == null) {
                        errorMsg = "Selecione um irmão na lista acima."
                        return@Button
                    }
                    val sDate = AssignmentGenerator.parseDate(startDate.trim())
                    val eDate = AssignmentGenerator.parseDate(endDate.trim())
                    if (sDate == LocalDate.MIN || eDate == LocalDate.MIN) {
                        errorMsg = "Data inválida. Use o formato dd/MM/yyyy."
                        return@Button
                    }
                    if (eDate.isBefore(sDate)) {
                        errorMsg = "A data final não pode ser anterior à data inicial."
                        return@Button
                    }
                    val finalReason = reason.trim().ifBlank {
                        if (kind == UnavailableKind.OTHER_CONGREGATION) "Outra congregação / idioma" else ""
                    }
                    onAdd(bId, startDate.trim(), endDate.trim(), finalReason, kind)
                },
                enabled = selectedBrotherId != null
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

/**
 * Importador local (100% offline, sem API key) de listas de designações de outra
 * congregação/idioma (ex.: texto colado do WhatsApp).
 */
@Composable
fun JwImportOtherCongregationDialog(
    brothers: List<Brother>,
    onDismiss: () -> Unit,
    onConfirm: (List<ImportedUnavailabilityMatch>) -> Unit
) {
    var rawText by remember { mutableStateOf("") }
    var defaultReason by remember { mutableStateOf("Outra congregação / idioma") }
    var parsedMatches by remember { mutableStateOf<List<ImportedUnavailabilityMatch>>(emptyList()) }
    var unmatchedLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var analyzed by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Importar Lista de Outra Língua", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Cole o texto das designações (ex.: WhatsApp). O reconhecimento de datas e irmãos roda 100% local, sem chave de IA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().widthIn(min = 300.dp, max = 560.dp)
            ) {
                OutlinedTextField(
                    value = defaultReason,
                    onValueChange = { defaultReason = it },
                    label = { Text("Etiqueta / Reunião de origem") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = rawText,
                    onValueChange = {
                        rawText = it
                        analyzed = false
                    },
                    label = { Text("Cole aqui a lista de designações") },
                    placeholder = { Text("Ex:\n05/12/2026 - Quinta\nSom: João Silva\nIndicador: Marcos Oliveira") },
                    minLines = 4,
                    maxLines = 7,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            val res = OtherCongregationImporter.parse(
                                rawText = rawText,
                                brothers = brothers,
                                defaultYear = LocalDate.now().year,
                                defaultReason = defaultReason
                            )
                            parsedMatches = res.matches
                            unmatchedLines = res.unmatchedLines
                            analyzed = true
                        },
                        enabled = rawText.isNotBlank()
                    ) {
                        Icon(Icons.Default.Search, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Analisar lista")
                    }

                    if (analyzed) {
                        val selectedCount = parsedMatches.count { it.selected }
                        Text(
                            "$selectedCount de ${parsedMatches.size} selecionados",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (analyzed) {
                    if (parsedMatches.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Nenhum irmão cadastrado foi reconhecido com data válida. Verifique se as datas (ex.: 05/12 ou 05/12/2026) e os nomes estão no texto.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, corDeContorno()),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                        ) {
                            LazyColumn(contentPadding = PaddingValues(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(parsedMatches.indices.toList()) { idx ->
                                    val match = parsedMatches[idx]
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                parsedMatches = parsedMatches.toMutableList().also {
                                                    it[idx] = match.copy(selected = !match.selected)
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Checkbox(
                                            checked = match.selected,
                                            onCheckedChange = { checked ->
                                                parsedMatches = parsedMatches.toMutableList().also {
                                                    it[idx] = match.copy(selected = checked)
                                                }
                                            }
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(match.brother.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${if (match.startDate == match.endDate) match.startDate else "${match.startDate} até ${match.endDate}"} • ${match.confidence.label}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (unmatchedLines.isNotEmpty()) {
                        Text(
                            "Linhas não reconhecidas (${unmatchedLines.size}): ${unmatchedLines.take(2).joinToString(" | ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = JwTheme.colors.alerta,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(parsedMatches.filter { it.selected }) },
                enabled = analyzed && parsedMatches.any { it.selected }
            ) {
                Text("Confirmar bloqueios")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
