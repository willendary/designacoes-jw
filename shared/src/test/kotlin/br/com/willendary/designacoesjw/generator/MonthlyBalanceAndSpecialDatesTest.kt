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
        val livro = Privilege(
            id = 2,
            name = "Leitor do Livro",
            quantity = 1,
            allowedDays = setOf(3),
            readerGrant = ReaderGrant.BOOK
        )
        val sentinela = Privilege(
            id = 3,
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
            privileges = listOf(som, livro, sentinela),
            existingMeetings = emptyList(),
            recalculate = true,
            specialDates = visit
        )

        val visitWeekend = meetings.firstOrNull { it.date == "19/12/2026" }
        assertNotNull("Fim de semana da visita deve existir", visitWeekend)
        assertTrue("Som continua designado na visita", visitWeekend!!.assignments.any { it.privilegeId == som.id })
        assertFalse("Leitura do Livro não deve ser aplicável na visita", AssignmentGenerator.isPrivilegeApplicableToMeeting(livro, AssignmentGenerator.parseDate(visitWeekend.date), visit))
        assertFalse("Leitor de A Sentinela não deve ser designado na visita", visitWeekend.assignments.any { it.privilegeId == sentinela.id })
        assertFalse("Leitor de A Sentinela não deve ser aplicável na visita", AssignmentGenerator.isPrivilegeApplicableToMeeting(sentinela, AssignmentGenerator.parseDate(visitWeekend.date), visit))

        val normalWeekend = meetings.firstOrNull { it.date == "12/12/2026" }
        assertNotNull(normalWeekend)
        assertTrue("Em semana normal, Leitor de A Sentinela é designado", normalWeekend!!.assignments.any { it.privilegeId == sentinela.id })

        val review = MeetingPlanner.reviewSupport(visitWeekend, brothers, listOf(som, livro, sentinela), visit)
        assertFalse("Revisão não deve acusar falta de Leitor de A Sentinela na visita: ${review.issues}", review.pending)
    }

    @Test
    fun updateMeetingDatePreservesCompatibleAssignmentsAndRemovesReadersDuringVisit() {
        val som = Privilege(id = 1, name = "Som", quantity = 1)
        val livro = Privilege(id = 2, name = "Leitor do Livro", quantity = 1, allowedDays = setOf(3), readerGrant = ReaderGrant.BOOK)
        val sentinela = Privilege(id = 3, name = "Leitor de A Sentinela", quantity = 1, allowedDays = setOf(6), readerGrant = ReaderGrant.SENTINEL)
        val visit = listOf(SpecialDate(10, "15/12/2026", "20/12/2026", SpecialDateKind.CO_VISIT))
        val original = Meeting(
            id = 50,
            date = "12/12/2026",
            type = MeetingType.WEEKEND.label,
            assignments = listOf(Assignment(1, 10), Assignment(2, 11), Assignment(3, 12)),
            theme = "Tema preservado",
            program = listOf(ProgramItem(title = "Parte preservada")),
            programAssignments = listOf(ProgramAssignment(1, listOf(10)))
        )
        val movedIntoVisit = MeetingPlanner.updateMeetingDate(
            original, java.time.LocalDate.of(2026, 12, 19), visit, listOf(som, livro, sentinela)
        )
        assertEquals("19/12/2026", movedIntoVisit.date)
        assertEquals(listOf(Assignment(1, 10)), movedIntoVisit.assignments)
        assertEquals(original.theme, movedIntoVisit.theme)
        assertEquals(original.program, movedIntoVisit.program)
        assertEquals(original.programAssignments, movedIntoVisit.programAssignments)

        val movedOutOfVisit = MeetingPlanner.updateMeetingDate(
            movedIntoVisit, java.time.LocalDate.of(2026, 12, 12), visit, listOf(som, livro, sentinela)
        )
        assertEquals("12/12/2026", movedOutOfVisit.date)
        assertEquals(movedIntoVisit.assignments, movedOutOfVisit.assignments)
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


    @Test
    fun geraTodasAsDatasDeReuniaoDoMesSemPularSemanas() {
        val meetings = AssignmentGenerator.generateMonth(
            yearMonth = YearMonth.of(2026, 12),
            schedule = MeetingSchedule(firstDay = 3, secondDay = 6),
            brothers = listOf(Brother(id = 1, name = "João", privileges = setOf(1))),
            privileges = listOf(Privilege(id = 1, name = "Som")),
            existingMeetings = emptyList(),
            recalculate = true
        )

        assertEquals(
            listOf("02/12/2026", "05/12/2026", "09/12/2026", "12/12/2026",
                "16/12/2026", "19/12/2026", "23/12/2026", "26/12/2026", "30/12/2026"),
            meetings.map { it.date }
        )
    }

    @Test
    fun assembleiaNoDomingoCancelaReuniaoAnteriorEConservaAsOutrasSemanas() {
        val specialDates = listOf(
            SpecialDate(
                id = 20,
                startDate = "13/12/2026",
                endDate = "13/12/2026",
                kind = SpecialDateKind.ASSEMBLY
            )
        )
        val existing = listOf(
            Meeting(900, "09/12/2026", MeetingType.MIDWEEK.label),
            Meeting(901, "12/12/2026", MeetingType.WEEKEND.label)
        )

        val meetings = AssignmentGenerator.generateMonth(
            yearMonth = YearMonth.of(2026, 12),
            schedule = MeetingSchedule(firstDay = 3, secondDay = 6),
            brothers = listOf(Brother(id = 1, name = "João", privileges = setOf(1))),
            privileges = listOf(Privilege(id = 1, name = "Som")),
            existingMeetings = existing,
            recalculate = true,
            specialDates = specialDates
        )

        assertEquals(
            listOf("02/12/2026", "05/12/2026", "16/12/2026", "19/12/2026",
                "23/12/2026", "26/12/2026", "30/12/2026"),
            meetings.map { it.date }
        )
        assertFalse(meetings.any { it.id == 900L || it.id == 901L })
    }

    @Test
    fun aprendizNaoBatizadoPodeSerDesignadoQuandoConfiguracaoPermiteEHaParQualificado() {
        val privilege = Privilege(
            id = 1,
            name = "Som",
            quantity = 2,
            allowedStatus = setOf(BrotherStatus.BAPTIZED, BrotherStatus.UNBAPTIZED)
        )
        val apprentice = Brother(
            id = 2,
            name = "Pedro Aprendiz",
            privileges = setOf(1),
            baptized = false,
            trainee = true
        )
        val qualified = Brother(
            id = 1,
            name = "João",
            privileges = setOf(1),
            baptized = true
        )

        val meeting = AssignmentGenerator.generateMeeting(
            date = java.time.LocalDate.of(2026, 12, 2),
            blocked = emptySet(),
            brothers = listOf(apprentice, qualified),
            privileges = listOf(privilege),
            history = emptyList()
        )

        assertEquals(setOf(1L, 2L), meeting.assignments.map { it.brotherId }.toSet())
        val review = MeetingPlanner.reviewSupport(meeting, listOf(apprentice, qualified), listOf(privilege))
        assertFalse("Aprendiz autorizado e acompanhado não deve deixar pendência: ${review.issues}", review.pending)
    }

    @Test
    fun aprendizComPrivilegioDeUmaVagaEhEscaladoEApareceAoPreencherVaga() {
        val privilege = Privilege(
            id = 1,
            name = "Som",
            quantity = 1,
            allowedStatus = setOf(BrotherStatus.BAPTIZED, BrotherStatus.UNBAPTIZED)
        )
        val apprentice = Brother(
            id = 2,
            name = "Pedro Aprendiz",
            privileges = setOf(1),
            baptized = false,
            trainee = true
        )

        val meeting = AssignmentGenerator.generateMeeting(
            date = java.time.LocalDate.of(2026, 12, 2),
            blocked = emptySet(),
            brothers = listOf(apprentice),
            privileges = listOf(privilege),
            history = emptyList()
        )

        assertEquals(listOf(apprentice.id), meeting.assignments.map { it.brotherId })
        val review = MeetingPlanner.reviewSupport(meeting, listOf(apprentice), listOf(privilege))
        assertFalse("Aprendiz com privilégio definido não deve deixar pendência: ${review.issues}", review.pending)

        val emptyMeeting = Meeting(id = 11, date = "02/12/2026", type = MeetingType.MIDWEEK.label)
        val candidates = AssignmentGenerator.candidatesFor(
            meeting = emptyMeeting,
            privilegeId = privilege.id,
            currentBrotherId = 0L,
            brothers = listOf(apprentice),
            privileges = listOf(privilege)
        )
        assertTrue("Aprendiz com privilégio definido deve aparecer ao preencher vaga", candidates.any { it.id == apprentice.id })
    }

    @Test
    fun aprendizComPrivilegioDeDuasVagasEhEscaladoNoMesMesmoComVariosQualificados() {
        val privilege = Privilege(
            id = 1,
            name = "Indicador",
            quantity = 2,
            allowedStatus = setOf(BrotherStatus.BAPTIZED, BrotherStatus.UNBAPTIZED)
        )
        val qualified = (1L..4L).map { id ->
            Brother(id = id, name = "Qualificado $id", privileges = setOf(1), baptized = true)
        }
        val apprentice1 = Brother(id = 10, name = "Pedro Aprendiz", privileges = setOf(1), baptized = true, trainee = true)
        val apprentice2 = Brother(id = 11, name = "Lucas Aprendiz", privileges = setOf(1), baptized = false, trainee = true)
        val all = qualified + listOf(apprentice1, apprentice2)

        val meetings = AssignmentGenerator.generateMonth(
            yearMonth = YearMonth.of(2026, 12),
            schedule = MeetingSchedule(firstDay = 3, secondDay = 6),
            brothers = all,
            privileges = listOf(privilege),
            existingMeetings = emptyList(),
            recalculate = true
        )

        val apprentice1Count = meetings.sumOf { m -> m.assignments.count { it.brotherId == apprentice1.id } }
        val apprentice2Count = meetings.sumOf { m -> m.assignments.count { it.brotherId == apprentice2.id } }
        assertTrue("Aprendiz 1 precisa ser escalado no mês (obteve $apprentice1Count)", apprentice1Count >= 2)
        assertTrue("Aprendiz 2 precisa ser escalado no mês (obteve $apprentice2Count)", apprentice2Count >= 2)

        // Nunca dois aprendizes/não batizados juntos na mesma reunião
        meetings.forEach { m ->
            val assigned = m.assignments.filter { it.privilegeId == privilege.id }
                .mapNotNull { a -> all.firstOrNull { it.id == a.brotherId } }
            val unqualifiedCount = assigned.count { it.trainee || !it.baptized }
            assertTrue("Não pode juntar dois aprendizes na mesma parte em ${m.date}", unqualifiedCount <= 1)
        }
    }

    @Test
    fun preencherPrimeiraVagaDeDuasMostraAprendizAutorizadoEExcluiSemPrivilegio() {
        val privilege = Privilege(id = 1, name = "Microfone", quantity = 2)
        val apprenticeWithPriv = Brother(id = 2, name = "Pedro Aprendiz", privileges = setOf(1), trainee = true)
        val apprenticeWithoutPriv = Brother(id = 3, name = "Sem Privilegio", privileges = emptySet(), trainee = true)
        val emptyMeeting = Meeting(id = 12, date = "02/12/2026", type = MeetingType.MIDWEEK.label)

        val candidates = AssignmentGenerator.candidatesFor(
            meeting = emptyMeeting,
            privilegeId = privilege.id,
            currentBrotherId = 0L,
            brothers = listOf(apprenticeWithPriv, apprenticeWithoutPriv),
            privileges = listOf(privilege)
        )

        assertEquals(listOf(apprenticeWithPriv.id), candidates.map { it.id })
    }

    @Test
    fun substituicaoPodeSugerirAprendizAutorizadoQuandoJaHaIrmaoQualificadoNaParte() {
        val privilege = Privilege(
            id = 1,
            name = "Som",
            quantity = 2,
            allowedStatus = setOf(BrotherStatus.BAPTIZED, BrotherStatus.UNBAPTIZED)
        )
        val qualified = Brother(id = 1, name = "João", privileges = setOf(1), baptized = true)
        val apprentice = Brother(id = 2, name = "Pedro Aprendiz", privileges = setOf(1), baptized = false, trainee = true)
        val meeting = Meeting(
            id = 10,
            date = "02/12/2026",
            type = MeetingType.MIDWEEK.label,
            assignments = listOf(Assignment(1, qualified.id))
        )

        val candidates = AssignmentGenerator.candidatesFor(
            meeting = meeting,
            privilegeId = privilege.id,
            currentBrotherId = 0L,
            brothers = listOf(qualified, apprentice),
            privileges = listOf(privilege)
        )

        assertTrue(candidates.any { it.id == apprentice.id })
    }

    @Test
    fun aprendizNaoBatizadoApareceEEhEscaladoMesmoEmPrivilegioRestritoABatizados() {
        val privilege = Privilege(
            id = 1,
            name = "Indicador",
            quantity = 2,
            allowedStatus = setOf(BrotherStatus.BAPTIZED)
        )
        val apprenticeUnbaptized = Brother(
            id = 2,
            name = "Pedro Aprendiz",
            privileges = setOf(1),
            baptized = false,
            trainee = true
        )
        val unbaptizedNotTrainee = Brother(
            id = 3,
            name = "Lucas Não Batizado",
            privileges = setOf(1),
            baptized = false,
            trainee = false
        )
        val qualified = Brother(
            id = 1,
            name = "João",
            privileges = setOf(1),
            baptized = true,
            trainee = false
        )

        assertTrue(AssignmentGenerator.isAuthorized(apprenticeUnbaptized, privilege))
        assertFalse(AssignmentGenerator.isAuthorized(unbaptizedNotTrainee, privilege))

        val emptyMeeting = Meeting(id = 20, date = "02/12/2026", type = MeetingType.MIDWEEK.label)
        val candidates = AssignmentGenerator.candidatesFor(
            meeting = emptyMeeting,
            privilegeId = privilege.id,
            currentBrotherId = 0L,
            brothers = listOf(qualified, apprenticeUnbaptized, unbaptizedNotTrainee),
            privileges = listOf(privilege)
        )
        assertTrue("Aprendiz não batizado deve aparecer para preencher vaga", candidates.any { it.id == apprenticeUnbaptized.id })
        assertFalse("Não batizado sem ser aprendiz continua bloqueado em privilégio só de batizados", candidates.any { it.id == unbaptizedNotTrainee.id })

        val generated = AssignmentGenerator.generateMeeting(
            date = java.time.LocalDate.of(2026, 12, 2),
            blocked = emptySet(),
            brothers = listOf(qualified, apprenticeUnbaptized, unbaptizedNotTrainee),
            privileges = listOf(privilege),
            history = emptyList()
        )
        assertEquals(setOf(qualified.id, apprenticeUnbaptized.id), generated.assignments.map { it.brotherId }.toSet())
    }
}
 
    @Test
    fun leitorDeSentinelaExigeHabilitacaoExplicitaMesmoComIdLegado() {
        val sentinel = Privilege(id = 90, name = "Sentinela", quantity = 1)
        val oldName = Privilege(id = 91, name = "Leitura da Sentinela", quantity = 1)
        val habilitado = Brother(id = 1, name = "Leitor habilitado", isSentinelReader = true)
        val naoHabilitadoComIdAntigo = Brother(
            id = 2,
            name = "Sem habilitação",
            privileges = setOf(sentinel.id, oldName.id),
            isSentinelReader = false
        )

        assertTrue(AssignmentGenerator.isAuthorized(habilitado, sentinel))
        assertFalse(
            "ID legado não pode substituir a habilitação de leitor de A Sentinela",
            AssignmentGenerator.isAuthorized(naoHabilitadoComIdAntigo, sentinel)
        )
        assertFalse(
            "Nomes legados de leitura da Sentinela também exigem a flag específica",
            AssignmentGenerator.isAuthorized(naoHabilitadoComIdAntigo, oldName)
        )

        val meeting = Meeting(id = 900, date = "02/01/2027", type = MeetingType.WEEKEND.label)
        val candidates = AssignmentGenerator.candidatesFor(
            meeting = meeting,
            privilegeId = sentinel.id,
            currentBrotherId = 0L,
            brothers = listOf(naoHabilitadoComIdAntigo),
            privileges = listOf(sentinel)
        )
        assertTrue("Irmão sem habilitação não pode aparecer como candidato", candidates.isEmpty())
    }

    @Test
    fun geracaoDescartaDesignacaoAntigaQuandoLeitorPerdeHabilitacao() {
        val sentinel = Privilege(id = 92, name = "Leitor de A Sentinela", quantity = 1)
        val antigoLeitor = Brother(
            id = 3,
            name = "Leitor desabilitado",
            privileges = setOf(sentinel.id),
            isSentinelReader = false
        )

        val generated = AssignmentGenerator.generateMeeting(
            date = java.time.LocalDate.of(2027, 1, 2),
            blocked = emptySet(),
            brothers = listOf(antigoLeitor),
            privileges = listOf(sentinel),
            history = emptyList(),
            initialAssignments = listOf(Assignment(sentinel.id, antigoLeitor.id))
        )

        assertTrue(
            "A geração não pode preservar designação de leitor que perdeu a habilitação",
            generated.assignments.none { it.privilegeId == sentinel.id && it.brotherId == antigoLeitor.id }
        )
    }
