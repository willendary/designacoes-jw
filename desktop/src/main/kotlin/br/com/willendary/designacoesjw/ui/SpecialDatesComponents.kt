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
import br.com.willendary.designacoesjw.data.SpecialDate
import br.com.willendary.designacoesjw.data.SpecialDateKind
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import java.time.LocalDate

/**
 * Seção/Diálogo unificado (Android + Desktop) para gerenciar datas importantes:
 * - Assembleia: sem reunião de meio de semana nem fim de semana na semana do evento.
 * - Congresso: sem reunião de meio de semana nem fim de semana na semana do evento.
 * - Visita do Viajante: reuniões normais, porém sem Leitor de A Sentinela.
 */
@Composable
fun JwSpecialDatesDialog(
    specialDates: List<SpecialDate>,
    canEdit: Boolean = true,
    onAdd: (startDate: String, endDate: String, kind: SpecialDateKind, notes: String) -> String?,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var kind by remember { mutableStateOf(SpecialDateKind.ASSEMBLY) }
    var startDate by remember { mutableStateOf(LocalDate.now().format(AssignmentGenerator.DATE_FORMATTER)) }
    var endDate by remember { mutableStateOf(LocalDate.now().format(AssignmentGenerator.DATE_FORMATTER)) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Datas Importantes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Assembleia e Congresso cancelam as reuniões da semana. Visita do Viajante omite a leitura de A Sentinela.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().widthIn(min = 300.dp, max = 520.dp)
            ) {
                if (canEdit) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        SpecialDateKind.entries.forEach { entry ->
                            FilterChip(
                                selected = kind == entry,
                                onClick = { kind = entry },
                                label = {
                                    Text(
                                        when (entry) {
                                            SpecialDateKind.ASSEMBLY -> "Assembleia"
                                            SpecialDateKind.CONVENTION -> "Congresso"
                                            SpecialDateKind.CO_VISIT -> "Visita"
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = {
                                startDate = it
                                if (kind == SpecialDateKind.ASSEMBLY) endDate = it
                            },
                            label = { Text("Data inicial") },
                            placeholder = { Text("dd/MM/yyyy") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("Data final") },
                            placeholder = { Text("dd/MM/yyyy") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Observação (opcional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val err = onAdd(startDate.trim(), endDate.trim().ifBlank { startDate.trim() }, kind, notes.trim())
                                errorMsg = err
                                if (err == null) {
                                    notes = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Adicionar")
                        }
                    }

                    errorMsg?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    HorizontalDivider(color = corDeContorno())
                }

                if (specialDates.isEmpty()) {
                    Text(
                        "Nenhuma data especial cadastrada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                    ) {
                        items(specialDates, key = { it.id }) { item ->
                            val badgeColor = when (item.kind) {
                                SpecialDateKind.ASSEMBLY -> JwTheme.colors.alerta
                                SpecialDateKind.CONVENTION -> JwTheme.colors.perigo
                                SpecialDateKind.CO_VISIT -> MaterialTheme.colorScheme.primary
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, corDeContorno()),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            JwPillBadge(
                                                text = item.kind.label,
                                                containerColor = badgeColor.copy(alpha = 0.14f),
                                                contentColor = badgeColor
                                            )
                                            Text(
                                                if (item.startDate == item.endDate) item.startDate else "${item.startDate} até ${item.endDate}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        val ruleHint = when (item.kind) {
                                            SpecialDateKind.ASSEMBLY, SpecialDateKind.CONVENTION ->
                                                "Semana sem reunião de meio nem fim de semana"
                                            SpecialDateKind.CO_VISIT ->
                                                "Sem leitura de A Sentinela nesta semana"
                                        }
                                        Text(
                                            if (item.notes.isNotBlank()) "${item.notes} • $ruleHint" else ruleHint,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (canEdit) {
                                        IconButton(onClick = { onRemove(item.id) }) {
                                            Icon(Icons.Default.Delete, "Remover data", tint = JwTheme.colors.perigo, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}
