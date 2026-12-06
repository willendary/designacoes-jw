package br.com.willendary.designacoesjw.stats

import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.Meeting
import br.com.willendary.designacoesjw.data.Privilege
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import br.com.willendary.designacoesjw.util.TextOrder
import java.time.YearMonth

data class BrotherAssignmentCount(
    val brother: Brother,
    val count: Int,
    val privilegesCount: Map<String, Int>
)

data class MonthEquityReport(
    val month: YearMonth,
    val totalMeetings: Int,
    val totalAssignments: Int,
    val ranking: List<BrotherAssignmentCount>,
    val unassignedActiveBrothers: List<Brother>,
    val privilegeTotals: Map<String, Int>,
    /**
     * Média de designações por irmão, calculada **apenas** sobre os irmãos que
     * efetivamente receberam designação no mês (`count > 0`). Irmãos ativos que
     * nunca entraram na escala não diluem a média.
     *
     * `null` quando nenhum irmão foi designado — o chamador deve exibir um
     * estado vazio explícito em vez de dividir por `ranking.size` (que produz
     * `0 / 0 = NaN` quando não há irmãos ativos).
     */
    val averageAssignmentsPerAssignedBrother: Double?
)

object EquityStatisticsHelper {

    fun calculateMonthStats(
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>
    ): MonthEquityReport {
        val monthPrefix = month.format(java.time.format.DateTimeFormatter.ofPattern("MM/yyyy"))
        val monthMeetings = meetings.filter { it.date.endsWith("/$monthPrefix") }

        val assignments = monthMeetings.flatMap { it.assignments }

        val brotherCounts = mutableMapOf<Long, Int>()
        val brotherPrivilegeCounts = mutableMapOf<Long, MutableMap<String, Int>>()
        val privilegeCounts = mutableMapOf<String, Int>()

        assignments.forEach { a ->
            brotherCounts[a.brotherId] = (brotherCounts[a.brotherId] ?: 0) + 1
            val privName = privileges.find { it.id == a.privilegeId }?.name ?: "Privilégio"
            privilegeCounts[privName] = (privilegeCounts[privName] ?: 0) + 1

            val map = brotherPrivilegeCounts.getOrPut(a.brotherId) { mutableMapOf() }
            map[privName] = (map[privName] ?: 0) + 1
        }

        // Apenas irmãos ativos com pelo menos um privilégio habilitado (ou já designados no mês)
        // entram na paridade — irmãos/irmãs sem privilégios não poluem a distribuição.
        val activePrivileges = privileges.filter { it.active }
        val activeBrothers = brothers.filter { b ->
            b.active && (
                (brotherCounts[b.id] ?: 0) > 0 ||
                    activePrivileges.any { p ->
                        b.role.ordinal >= p.minRole.ordinal && AssignmentGenerator.isAuthorized(b, p)
                    }
                )
        }

        val ranking = activeBrothers.map { b ->
            BrotherAssignmentCount(
                brother = b,
                count = brotherCounts[b.id] ?: 0,
                privilegesCount = brotherPrivilegeCounts[b.id] ?: emptyMap()
            )
        }.sortedWith(compareByDescending<BrotherAssignmentCount> { it.count }.thenBy { AssignmentGenerator.normalizeName(it.brother.name) })

        val unassigned = ranking.filter { it.count == 0 }.map { it.brother }

        // Média só sobre quem foi designado; null quando ninguém entrou na escala.
        val assignedCount = ranking.count { it.count > 0 }
        val average = if (assignedCount == 0) null else assignments.size.toDouble() / assignedCount

        return MonthEquityReport(
            month = month,
            totalMeetings = monthMeetings.size,
            totalAssignments = assignments.size,
            ranking = ranking,
            unassignedActiveBrothers = unassigned,
            privilegeTotals = privilegeCounts.entries
                // toSortedMap() usava a ordem natural de String, que compara
                // pontos de codigo: "Áudio" (U+00C1) ficava depois de "Z". Numa
                // lista lida por gente, o esperado e "Áudio" no começo.
                .sortedWith(Comparator { a, b -> TextOrder.ptBr.compare(a.key, b.key) })
                .associate { it.key to it.value },
            averageAssignmentsPerAssignedBrother = average
        )
    }
}
