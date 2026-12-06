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
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import br.com.willendary.designacoesjw.generator.ReplacementSuggestion

/**
 * Diálogo inteligente de troca/preenchimento de privilégio (Android + Desktop):
 * - Mostra sugestões recomendadas no topo com contagem mensal e histórico;
 * - Permite buscar pelo nome;
 * - Permite remover o irmão atual (deixar a vaga em branco) para preencher depois.
 */
@Composable
fun JwSmartReplaceDialog(
    title: String = "Trocar designação",
    currentBrotherName: String? = null,
    suggestions: List<ReplacementSuggestion>,
    onSelect: (Long) -> Unit,
    onRemove: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(suggestions, search) {
        val q = AssignmentGenerator.normalizeName(search)
        if (q.isBlank()) suggestions
        else suggestions.filter { AssignmentGenerator.normalizeName(it.brother.name).contains(q) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (!currentBrotherName.isNullOrBlank()) {
                    Text(
                        "Atual: $currentBrotherName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().widthIn(min = 290.dp, max = 460.dp)
            ) {
                if (onRemove != null) {
                    OutlinedButton(
                        onClick = onRemove,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, JwTheme.colors.perigo.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = JwTheme.colors.perigo),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Remover irmão (deixar em branco)")
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Buscar irmão") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = if (search.isNotBlank()) {
                        { IconButton(onClick = { search = "" }) { Icon(Icons.Default.Clear, null) } }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (filtered.isEmpty()) {
                    Text(
                        "Nenhum outro irmão autorizado e disponível para esta data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
                    ) {
                        items(filtered, key = { it.brother.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (item.recommended) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (item.recommended) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else corDeContorno()
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(item.brother.id) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                item.brother.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (item.brother.trainee) {
                                                JwPillBadge(
                                                    text = "Aprendiz",
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                            if (item.recommended) {
                                                JwPillBadge(
                                                    text = "Sugerido",
                                                    containerColor = JwTheme.colors.sucessoContainer,
                                                    contentColor = JwTheme.colors.sucesso
                                                )
                                            }
                                        }
                                        Text(
                                            item.summary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.Default.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
