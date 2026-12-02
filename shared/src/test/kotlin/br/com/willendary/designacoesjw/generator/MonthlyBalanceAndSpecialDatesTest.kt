package br.com.willendary.designacoesjw.generator

import br.com.willendary.designacoesjw.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth

class MonthlyBalanceAndSpecialDatesTest {

    @Test
    fun `geracao mensal distribui privilegios com diferenca maxima de 1 entre irmaos elegiveis`() {
        val privs = listOf(
            Privilege(id = 1, name = "Indicador", quantity = 2),
            Privilege(id = 2, name = "Microfone", quantity = 2),
            Privilege(id = 3, name = "Som", quantity = 1)
        )
        val allPrivIds = privs.map { it.id }.toSet()
        val brothers = (1L..12L).map { id ->
            Brother(id = id, name = "Irmão $id", privileges = allPrivIds, active = true, baptized = true)
        }

        // Histórico anterior propositalmente desequilibrado (simula meses anteriores)
        val oldHistory = listOf(
            Meeting(100, "04/11/2026", MeetingType.MIDWEEK.label, listOf(Assignment(1, 1), Assignment(2, 2))),
            Meeting(101, "07/11/2026", MeetingType.WEEKEND.label, listOf(Assignment(1, 1), Assignment(3, 1)))
        )

        val monthMeetings = AssignmentGenerator.generateMonth(
            yearMonth = YearMonth.of(2026, 12),
            schedule = MeetingSchedule(firstDay = 3, secondDay = 6), // quarta e sábado
            brothers = brothers,
            privileges = privs,
            existingMeetings = oldHistory,
            recalculate = true
        )

        assertTrue("Deve gerar reuniões no mês", monthMeetings.size >= 8)

        val counts = brothers.associate { b ->
            b.id to monthMeetings.sumOf { m -> m.assignments.count { it.brotherId == b.id } }
        }
        val min = counts.values.min()
        val max = counts.values.max()
        assertTrue(
            "Diferença mensal entre irmãos igualmente elegíveis deve ser <= 1 (encontrado min=$min, max=$max, mapa=$counts)",
            max - min <= 1
        )
    }

    @Test
    fun `semana de assembleia e congresso nao gera reuniao de meio nem fim de semana`() {
        val priv = Privilege(id = 1, name = "Som", quantity = 1)
        val brothers = listOf(Brother(id = 1, name = "João", privileges = setOf(1)))
        val specialDates = listOf(
            // Sábado 12/12/2026 é Assembleia -> cancela quarta 09/12 e sábado 12/12
            SpecialDate(id = 1, startDate = "12/12/2026", endDate = "12/12/2026", kind = SpecialDateKind.ASSEMBLY),
            // Sexta 25/12 a Domingo 27/12 é Congresso -> cancela quarta 23/12 e sábado 26/12
            SpecialDate(id = 2, startDate = "25/12/2026", endDate = "27/12/2026", kind = SpecialDateKind.CONVENTION)
        )

        val meetings = AssignmentGenerator.generateMonth(
            yearMonth = YearMonth.of(2026, 12),
            schedule = MeetingSchedule(firstDay = 3, secondDay = 6),
            brothers = brothers,
            privileges = listOf(priv),
            existingMeetings = emptyList(),
            recalculate = true,
            specialDates = specialDates
        )

        val dates = meetings.map { it.date }.toSet()
        assertFalse("Quarta da semana de assembleia não deve ter reunião", "09/12/2026" in dates)
        assertFalse("Sábado da semana de assembleia não deve ter reunião", "12/12/2026" in dates)
        assertFalse("Quarta da semana de congresso não deve ter reunião", "23/12/2026" in dates)
        assertFalse("Sábado da semana de congresso não deve ter reunião", "26/12/2026" in dates)
        assertTrue("Outras semanas do mês continuam normalmente", "02/12/2026" in dates && "16/12/2026" in dates)
    }

    @Test
    fun `visita do viajante mantem reunioes mas omite leitor de A Sentinela`() {
        val som = Privilege(id = 1, name = "Som", quantity = 1)
        val sentinela = Privilege(
            id = 2,
            name = "Leitor de A Sentinela",
            quantity = 1,
            allowedDays = setOf(6),
            readerGrant = ReaderGrant.SENTINEL
        )
        val brothers = listOf(
            Brother(id = 1, name = "João", privileges = setOf(1), isSentinelReader = true),
            Brother(id = 2, name = "Pedro", privileges = setOf(1), isSentinelReader = true)
        )
        val visit = listOf(
            SpecialDate(id = 10, startDate = "15/12/2026", endDate = "20/12/2026", kind = SpecialDateKind.CO_VISIT)
        )

        val meetings = AssignmentGenerator.generateMonth(
            yearMonth = YearMonth.of(2026, 12),
            schedule = MeetingSchedule(firstDay = 3, secondDay = 6),
            brothers = brothers,
            privileges = listOf(som, sentinela),
            existingMeetings = emptyList(),
            recalculate = true,
            specialDates = visit
        )

        val visitWeekend = meetings.firstOrNull { it.date == "19/12/2026" }
        assertNotNull("Fim de semana da visita deve existir", visitWeekend)
        assertTrue("Som continua designado na visita", visitWeekend!!.assignments.any { it.privilegeId == som.id })
        assertFalse("Leitor de A Sentinela não deve ser designado na visita", visitWeekend.assignments.any { it.privilegeId == sentinela.id })

        val normalWeekend = meetings.firstOrNull { it.date == "12/12/2026" }
        assertNotNull(normalWeekend)
        assertTrue("Em semana normal, Leitor de A Sentinela é designado", normalWeekend!!.assignments.any { it.privilegeId == sentinela.id })

        val review = MeetingPlanner.reviewSupport(visitWeekend, brothers, listOf(som, sentinela), visit)
        assertFalse("Revisão não deve acusar falta de Leitor de A Sentinela na visita: ${review.issues}", review.pending)
    }

    @Test
    fun `sugestoes de troca priorizam quem tem menos partes no mes e remocao deixa vaga em branco`() {
        val priv = Privilege(id = 1, name = "Som", quantity = 1)
        val b1 = Brother(id = 1, name = "Carlos", privileges = setOf(1))
        val b2 = Brother(id = 2, name = "Bruno", privileges = setOf(1))
        val b3 = Brother(id = 3, name = "Daniel", privileges = setOf(1))
        val brothers = listOf(b1, b2, b3)

        val m1 = Meeting(1, "02/12/2026", MeetingType.MIDWEEK.label, listOf(Assignment(1, 2)))
        val m2 = Meeting(2, "05/12/2026", MeetingType.WEEKEND.label, listOf(Assignment(1, 2)))
        val target = Meeting(3, "09/12/2026", MeetingType.MIDWEEK.label, listOf(Assignment(1, 1)))

        val suggestions = AssignmentGenerator.suggestedCandidatesFor(
            meeting = target,
            privilegeId = 1,
            currentBrotherId = 1,
            brothers = brothers,
            privileges = listOf(priv),
            allMeetings = listOf(m1, m2, target)
        )

        assertEquals(2, suggestions.size)
        assertEquals("Daniel (0x no mês) deve vir antes de Bruno (2x no mês)", 3L, suggestions.first().brother.id)
        assertTrue(suggestions.first().recommended)

        val cleared = AssignmentGenerator.removeAssignment(target, privilegeId = 1, brotherId = 1)
        assertTrue("Após remover, a designação fica em branco", cleared.assignments.isEmpty())
        assertEquals(1, AssignmentGenerator.missingAssignments(cleared, listOf(priv)).size)
    }
}
