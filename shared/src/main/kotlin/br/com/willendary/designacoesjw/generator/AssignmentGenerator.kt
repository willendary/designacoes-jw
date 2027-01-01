package br.com.willendary.designacoesjw.generator

import br.com.willendary.designacoesjw.data.Assignment
import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.BrotherStatus
import br.com.willendary.designacoesjw.data.Gender
import br.com.willendary.designacoesjw.data.Meeting
import br.com.willendary.designacoesjw.data.MeetingSchedule
import br.com.willendary.designacoesjw.data.MeetingType
import br.com.willendary.designacoesjw.data.Privilege
import br.com.willendary.designacoesjw.data.PartKind
import br.com.willendary.designacoesjw.data.ProgramItem
import br.com.willendary.designacoesjw.data.ReaderGrant
import br.com.willendary.designacoesjw.data.SpecialDate
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class ReplacementSuggestion(
    val brother: Brother,
    val monthlyCount: Int,
    val privilegeCount: Int,
    val inPreviousMeeting: Boolean,
    val lastDate: LocalDate?,
    val recommended: Boolean,
    val summary: String
)

object AssignmentGenerator {
    val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu")
        .withResolverStyle(ResolverStyle.STRICT)

    fun generateMonth(
        yearMonth: YearMonth,
        schedule: MeetingSchedule,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        existingMeetings: List<Meeting>,
        recalculate: Boolean = false,
        specialDates: List<SpecialDate> = emptyList()
    ): List<Meeting> {
        require(schedule.firstDay in 1..7 && schedule.secondDay in 1..7 && schedule.firstDay != schedule.secondDay) {
            "Escolha dois dias de reunião diferentes."
        }
        val meetingDays = listOf(schedule.firstDay, schedule.secondDay)
        val dates = (1..yearMonth.lengthOfMonth())
            .map { yearMonth.atDay(it) }
            .filter { it.dayOfWeek.value in meetingDays && !SpecialDateRules.isNoMeetingDate(it, specialDates) }
            .sorted()

        val generated = mutableListOf<Meeting>()
        val currentMonth = existingMeetings.filter {
            val date = parseDate(it.date)
            date != LocalDate.MIN && YearMonth.from(date) == yearMonth
        }
        var history = existingMeetings.filterNot { it in currentMonth }

        dates.forEach { date ->
            val existing = currentMonth.filter { parseDate(it.date) == date }
            // Reuniões importadas e ajustes manuais mantêm identidade e conteúdo.
            val original = existing.firstOrNull()
            val prevMeeting = history
                .filter { val d = parseDate(it.date); d != LocalDate.MIN && d < date }
                .maxByOrNull { parseDate(it.date) }
            val meeting = generateMeeting(
                date = date,
                blocked = original?.blockedBrotherIds.orEmpty(),
                brothers = brothers,
                privileges = privileges,
                history = history,
                previousMeeting = prevMeeting,
                initialAssignments = if (recalculate) emptyList() else original?.assignments.orEmpty(),
                reservedBrotherIds = original?.programAssignments.orEmpty().flatMap { it.brotherIds }.toSet(),
                specialDates = specialDates
            )
            val updated = original?.copy(assignments = meeting.assignments) ?: meeting.copy(
                type = if (date.dayOfWeek.value == schedule.firstDay) MeetingType.MIDWEEK.label else MeetingType.WEEKEND.label
            )
            generated += updated
            generated += existing.drop(1)
            history = history + updated
        }
        // Uma reunião transferida para outra data não pode desaparecer ao completar o mês,
        // exceto se pertencer a uma semana de Assembleia/Congresso (sem reuniões locais).
        val keptExtra = currentMonth.filter { old ->
            generated.none { it.id == old.id } &&
                !SpecialDateRules.isNoMeetingDate(parseDate(old.date), specialDates)
        }
        return (generated + keptExtra)
            .sortedBy { parseDate(it.date) }
    }

    fun generateMeeting(
        date: LocalDate,
        blocked: Set<Long>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        history: List<Meeting>,
        previousMeeting: Meeting? = null,
        initialAssignments: List<Assignment> = emptyList(),
        reservedBrotherIds: Set<Long> = emptySet(),
        specialDates: List<SpecialDate> = emptyList()
    ): Meeting {
        val activeBrothers = brothers.filter {
            it.active && it.id !in blocked && !isBrotherUnavailableOn(it, date)
        }

        // Ordena privilégios por escassez (menos candidatos elegíveis primeiro) para evitar
        // que privilégios com muitos candidatos consumam os poucos irmãos de privilégios restritos.
        val activePrivileges = privileges
            .filter { isPrivilegeApplicableToMeeting(it, date, specialDates) }
            .sortedWith(
                compareBy<Privilege> { p ->
                    activeBrothers.count { b ->
                        b.role.ordinal >= p.minRole.ordinal && isBrotherAuthorizedForPrivilege(b, p, privileges)
                    }
                }.thenBy { it.name.lowercase(Locale.ROOT) }
            )

        val currentMonth = if (date != LocalDate.MIN) YearMonth.from(date) else null
        val monthHistory = if (currentMonth != null) {
            history.filter {
                val d = parseDate(it.date)
                d != LocalDate.MIN && YearMonth.from(d) == currentMonth
            }
        } else emptyList()

        val monthlyAssignmentsCount = monthHistory.flatMap { it.assignments }
            .groupingBy { it.brotherId }
            .eachCount()
            .toMutableMap()

        val monthlyPrivilegeCount = monthHistory.flatMap { it.assignments }
            .groupingBy { it.brotherId to it.privilegeId }
            .eachCount()

        val privilegeHistoryCount = history.flatMap { it.assignments }
            .groupingBy { it.brotherId to it.privilegeId }
            .eachCount()

        val totalAssignmentsCount = history.flatMap { it.assignments }
            .groupingBy { it.brotherId }
            .eachCount()

        val brothersInPreviousMeeting = previousMeeting?.assignments?.map { it.brotherId }?.toSet() ?: emptySet()

        // Designações antigas só podem ser preservadas se o irmão ainda existir,
        // estiver ativo e continuar autorizado. Sem esta revalidação, uma habilitação
        // removida no cadastro deixava o leitor antigo na escala indefinidamente.
        val result = initialAssignments.filter { assignment ->
            val privilege = privileges.firstOrNull { it.id == assignment.privilegeId }
            val brother = brothers.firstOrNull { it.id == assignment.brotherId }
            privilege != null &&
                brother != null &&
                brother in activeBrothers &&
                brother.role.ordinal >= privilege.minRole.ordinal &&
                isAuthorized(brother, privilege) &&
                isPrivilegeApplicableToMeeting(privilege, date, specialDates)
        }.toMutableList()
        result.forEach { a ->
            monthlyAssignmentsCount[a.brotherId] = (monthlyAssignmentsCount[a.brotherId] ?: 0) + 1
        }
        val usedInMeeting = (result.map { it.brotherId } + reservedBrotherIds).toMutableSet()

        activePrivileges.forEach { privilege ->
            val remaining = (privilege.quantity - result.count { it.privilegeId == privilege.id }).coerceAtLeast(0)
            if (remaining == 0) return@forEach
            val candidates = activeBrothers
                .filter { brother ->
                    brother.id !in usedInMeeting &&
                        brother.role.ordinal >= privilege.minRole.ordinal &&
                        isBrotherAuthorizedForPrivilege(brother, privilege, privileges)
                }
                .sortedWith(
                    // 1. Equilíbrio mensal: quem tem MENOS designações no mês atual sempre tem prioridade
                    // (inclusive aprendizes com o privilégio habilitado, para não ficarem de fora da escala).
                    compareBy<Brother> { monthlyAssignmentsCount[it.id] ?: 0 }
                        // 2. Evita escalar na reunião imediatamente seguinte quando empatados no mês
                        .thenBy { if (it.id in brothersInPreviousMeeting) 1 else 0 }
                        // 3. Evita repetir o mesmo privilégio dentro do mesmo mês
                        .thenBy { monthlyPrivilegeCount[it.id to privilege.id] ?: 0 }
                        // 4. Prioriza quem fez menos esse privilégio no histórico geral
                        .thenBy { privilegeHistoryCount[it.id to privilege.id] ?: 0 }
                        // 5. Prioriza quem tem menos designações no histórico geral
                        .thenBy { totalAssignmentsCount[it.id] ?: 0 }
                        // 6. Prioriza quem está há mais tempo sem fazer esse privilégio
                        .thenBy { lastAssignmentDate(it.id, privilege.id, history)?.toEpochDay() ?: 0L }
                        // 7. Em igualdade total, qualificados (batizados e não aprendizes) primeiro
                        .thenBy { if (it.isUnqualified()) 1 else 0 }
                        // 8. Ordem alfabética para consistência determinística
                        .thenBy { normalizeName(it.name) }
                )

            // Em privilégios com 2+ vagas, no máximo um não qualificado (aprendiz ou não batizado)
            // por parte na mesma reunião, preservando o acompanhamento por irmão qualificado.
            val existingForPrivilege = result.filter { it.privilegeId == privilege.id }
            val existingUnqualified = existingForPrivilege.any { a ->
                brothers.firstOrNull { it.id == a.brotherId }?.isUnqualified() == true
            }
            val selected = mutableListOf<Brother>()
            for (candidate in candidates) {
                if (selected.size >= remaining) break
                val alreadyHasUnqualified = existingUnqualified || selected.any { it.isUnqualified() }
                if (privilege.quantity >= 2 && candidate.isUnqualified() && alreadyHasUnqualified) continue
                selected += candidate
            }
            selected.forEach { brother ->
                result += Assignment(privilege.id, brother.id)
                usedInMeeting += brother.id
                monthlyAssignmentsCount[brother.id] = (monthlyAssignmentsCount[brother.id] ?: 0) + 1
            }
        }

        val type = if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) {
            MeetingType.WEEKEND.label
        } else {
            MeetingType.MIDWEEK.label
        }

        return Meeting(
            id = nextId(),
            date = date.format(DATE_FORMATTER),
            type = type,
            assignments = result,
            blockedBrotherIds = blocked
        )
    }

    /** Remove um irmão de um privilégio específico na reunião, deixando a vaga em branco. */
    fun removeAssignment(meeting: Meeting, privilegeId: Long, brotherId: Long): Meeting {
        var removed = false
        val updated = meeting.assignments.filter { assignment ->
            if (!removed && assignment.privilegeId == privilegeId && assignment.brotherId == brotherId) {
                removed = true
                false
            } else {
                true
            }
        }
        return meeting.copy(assignments = updated)
    }

    /**
     * Lista candidatos elegíveis ordenados por recomendação de equilíbrio (menor carga no mês,
     * não escalado na reunião anterior, menor repetição do privilégio e maior tempo sem fazer).
     */
    fun suggestedCandidatesFor(
        meeting: Meeting,
        privilegeId: Long,
        currentBrotherId: Long,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        allMeetings: List<Meeting>,
        specialDates: List<SpecialDate> = emptyList()
    ): List<ReplacementSuggestion> {
        val eligible = candidatesFor(meeting, privilegeId, currentBrotherId, brothers, privileges, specialDates)
            .filter { currentBrotherId == 0L || it.id != currentBrotherId }
        if (eligible.isEmpty()) return emptyList()

        val meetingDate = parseDate(meeting.date)
        val currentMonth = if (meetingDate != LocalDate.MIN) YearMonth.from(meetingDate) else null
        val otherMeetings = allMeetings.filter { it.id != meeting.id }
        val monthMeetings = if (currentMonth != null) {
            otherMeetings.filter {
                val d = parseDate(it.date)
                d != LocalDate.MIN && YearMonth.from(d) == currentMonth
            }
        } else emptyList()

        val prevMeeting = otherMeetings
            .filter { val d = parseDate(it.date); d != LocalDate.MIN && d < meetingDate }
            .maxByOrNull { parseDate(it.date) }
        val prevBrothers = prevMeeting?.assignments?.map { it.brotherId }?.toSet().orEmpty()

        val monthlyCounts = monthMeetings.flatMap { it.assignments }.groupingBy { it.brotherId }.eachCount()
        val monthlyPrivCounts = monthMeetings.flatMap { it.assignments }.groupingBy { it.brotherId to it.privilegeId }.eachCount()
        val historyPrivCounts = otherMeetings.flatMap { it.assignments }.groupingBy { it.brotherId to it.privilegeId }.eachCount()
        val historyTotalCounts = otherMeetings.flatMap { it.assignments }.groupingBy { it.brotherId }.eachCount()

        val sorted = eligible.sortedWith(
            compareBy<Brother> { monthlyCounts[it.id] ?: 0 }
                .thenBy { if (it.id in prevBrothers) 1 else 0 }
                .thenBy { monthlyPrivCounts[it.id to privilegeId] ?: 0 }
                .thenBy { historyPrivCounts[it.id to privilegeId] ?: 0 }
                .thenBy { historyTotalCounts[it.id] ?: 0 }
                .thenBy { lastAssignmentDate(it.id, privilegeId, otherMeetings)?.toEpochDay() ?: 0L }
                .thenBy { if (it.isUnqualified()) 1 else 0 }
                .thenBy { normalizeName(it.name) }
        )

        val minMonthly = sorted.minOf { monthlyCounts[it.id] ?: 0 }
        return sorted.mapIndexed { index, brother ->
            val mCount = monthlyCounts[brother.id] ?: 0
            val pCount = historyPrivCounts[brother.id to privilegeId] ?: 0
            val inPrev = brother.id in prevBrothers
            val last = lastAssignmentDate(brother.id, privilegeId, otherMeetings)
            val isRecommended = index < 3 && mCount <= minMonthly + 1 && !inPrev
            val parts = mutableListOf<String>()
            if (brother.trainee) parts += "Aprendiz"
            parts += if (mCount == 0) "Sem partes no mês" else "${mCount}x no mês"
            if (inPrev) parts += "Fez na reunião anterior"
            if (last != null) parts += "Última: ${last.format(DATE_FORMATTER)}"
            ReplacementSuggestion(
                brother = brother,
                monthlyCount = mCount,
                privilegeCount = pCount,
                inPreviousMeeting = inPrev,
                lastDate = last,
                recommended = isRecommended,
                summary = parts.joinToString(" • ")
            )
        }
    }

    fun candidatesFor(
        meeting: Meeting,
        privilegeId: Long,
        currentBrotherId: Long,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList()
    ): List<Brother> {
        val meetingDate = parseDate(meeting.date)
        if (meetingDate == LocalDate.MIN) return emptyList()
        val used = meeting.assignments
            .filterNot { it.privilegeId == privilegeId && it.brotherId == currentBrotherId }
            .map { it.brotherId }
            .toSet() + meeting.programAssignments.flatMap { it.brotherIds }

        val privilege = privileges.firstOrNull { it.id == privilegeId } ?: return emptyList()
        if (!isPrivilegeApplicableToMeeting(privilege, meetingDate, specialDates)) return emptyList()
        if (currentBrotherId == 0L && meeting.assignments.count { it.privilegeId == privilegeId } >= privilege.quantity) return emptyList()
        if (currentBrotherId != 0L && meeting.assignments.none { it.privilegeId == privilegeId && it.brotherId == currentBrotherId }) return emptyList()

        // Já existe um não qualificado entre os demais designados desta parte?
        // Em partes com 2+ vagas, a troca/preenchimento manual não pode juntar dois não qualificados.
        val otherBrothersForPrivilege = meeting.assignments
            .filter { it.privilegeId == privilegeId && it.brotherId != currentBrotherId }
            .map { it.brotherId }
            .toSet()
        val hasUnqualifiedOther = privilege.quantity >= 2 && otherBrothersForPrivilege.any { id ->
            brothers.firstOrNull { it.id == id }?.isUnqualified() ?: false
        }

        return brothers.filter { brother ->
            brother.active &&
                brother.id !in meeting.blockedBrotherIds &&
                brother.id !in used &&
                !isBrotherUnavailableOn(brother, meetingDate) &&
                brother.role.ordinal >= privilege.minRole.ordinal &&
                isBrotherAuthorizedForPrivilege(brother, privilege, privileges) &&
                !(hasUnqualifiedOther && brother.isUnqualified())
        }.sortedBy { normalizeName(it.name) }
    }

    fun missingAssignments(
        meeting: Meeting,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList()
    ): List<Privilege> {
        val meetingDate = parseDate(meeting.date)
        return privileges.filter { p ->
            isPrivilegeApplicableToMeeting(p, meetingDate, specialDates) &&
                meeting.assignments.count { it.privilegeId == p.id } < p.quantity
        }
    }

    fun isPrivilegeApplicableToMeeting(
        privilege: Privilege,
        date: LocalDate,
        specialDates: List<SpecialDate> = emptyList()
    ): Boolean {
        if (!privilege.active || date == LocalDate.MIN) return false
        if (SpecialDateRules.isNoMeetingDate(date, specialDates)) return false
        if (SpecialDateRules.isCoVisitWeek(date, specialDates) &&
            (SpecialDateRules.isBookReaderPrivilege(privilege) || SpecialDateRules.isSentinelReaderPrivilege(privilege))) {
            return false
        }
        val meetingDay = date.dayOfWeek.value

        // Dia da semana agora é configurado por allowedDays, não pelo nome do privilégio.
        // "Leitor do Livro" = meio de semana, "Leitor de A Sentinela" = fim de semana:
        // isso é dado (allowedDays), não código. Sem allowedDays, vale qualquer dia.
        if (privilege.allowedDays.isNotEmpty()) {
            return meetingDay in privilege.allowedDays
        }

        return true
    }

    fun isBrotherUnavailableOn(brother: Brother, date: LocalDate): Boolean {
        if (brother.unavailabilities.isEmpty()) return false
        return brother.unavailabilities.any { period ->
            val start = runCatching { LocalDate.parse(period.startDate, DATE_FORMATTER) }.getOrNull()
            val end = runCatching { LocalDate.parse(period.endDate, DATE_FORMATTER) }.getOrNull()
            if (start != null && end != null) {
                !date.isBefore(start) && !date.isAfter(end)
            } else false
        }
    }

    /**
     * Concede este privilégio a este irmão?
     *
     * Fonte única de verdade: o gerador e as telas usam esta função. A regra
     * estava duplicada entre gerador e UI e já divergiu — era isso que
     * permitia a tela dizer que o irmão podia e o gerador recusar.
     */
    fun isAuthorized(brother: Brother, privilege: Privilege): Boolean {
        // Tarefas de som, leitor, indicador e orações são para irmãos.
        if (privilege.maleOnly && brother.gender == Gender.FEMALE) {
            return false
        }

        // allowedStatus: não batizado (que não está marcado como aprendiz) não pode
        // fazer partes restritas a batizados (ex.: Leitor do Livro, Leitor de A Sentinela).
        // Quem está marcado como aprendiz pode exercer os privilégios definidos para ele
        // mesmo ainda não sendo batizado. Conjunto vazio = qualquer um (compatibilidade).
        val status = if (brother.baptized) BrotherStatus.BAPTIZED else BrotherStatus.UNBAPTIZED
        if (!brother.trainee && privilege.allowedStatus.isNotEmpty() && status !in privilege.allowedStatus) return false

        // Para leitores, a opção do cadastro prevalece sobre os IDs
        // antigos de privilégios associados ao irmão.
        val grant = if (privilege.readerGrant != ReaderGrant.NONE) {
            privilege.readerGrant
        } else {
            // Dados legados podem não ter readerGrant preenchido. O nome da
            // designação "Sentinela" é uma restrição de leitor: nunca cair no
            // fallback genérico de IDs, pois eles podem estar obsoletos.
            val name = normalizeName(privilege.name)
            when {
                "sentinela" in name &&
                    ("leitor" in name || "leitura" in name || name == "sentinela" || name == "a sentinela") ->
                    ReaderGrant.SENTINEL
                ("leitor" in name || "leitura" in name) && "livro" in name -> ReaderGrant.BOOK
                else -> ReaderGrant.NONE
            }
        }
        return when (grant) {
            ReaderGrant.SENTINEL -> brother.isSentinelReader
            ReaderGrant.BOOK -> brother.isReader || brother.isSentinelReader
            ReaderGrant.NONE -> privilege.id in brother.privileges
        }
    }

    fun isBrotherAuthorizedForPrivilege(
        brother: Brother,
        privilege: Privilege,
        allPrivileges: List<Privilege>
    ): Boolean = isAuthorized(brother, privilege)

    private fun Brother.isUnqualified(): Boolean = trainee || !baptized

    /**
     * Quantas pessoas a parte do programa pede.
     *
     * O tipo vem do programa da semana (`ProgramItem.kind`), não de um
     * privilégio cadastrado. `PAIR` são as partes de duas pessoas — a
     * designação, o estudo de campo. `GROUP` e `DEMONSTRATION` são livres.
     */
    fun expectedCountFor(item: ProgramItem): Int = when (item.kind) {
        PartKind.INDIVIDUAL -> 1
        PartKind.PAIR -> 2
        PartKind.DEMONSTRATION, PartKind.GROUP -> 2
    }

    /**
     * Uma parte do programa pode levar mais de um não qualificado
     * (aprendiz ou não batizado)?
     *
     * **Sim, isso é aviso, não bloqueio.** Quem decide quem faz a parte é o
     * responsável, e a quase totalidade das partes do programa é aberta a
     * qualquer irmão ativo — irmãs fazem leituras, irmãos fazem encenações.
     * A qualificação teocrática de verdade é do privilégio **mecânico**, que
     * continua na lista cadastrada e é checada em [isAuthorized].
     *
     * A regra que existe é a mesma dos privilégios com `quantity >= 2`: dois
     * não qualificados na mesma parte não se aceita numa demonstração. O app
     * avisa para quem conduz corrigir, e não recusa o designar.
     */
    fun unqualifiedWarning(item: ProgramItem, brotherIds: List<Long>, brothers: List<Brother>): String? {
        if (item.kind == PartKind.INDIVIDUAL) return null
        val naoQualificados = brotherIds.count { id ->
            brothers.firstOrNull { it.id == id }?.isUnqualified() ?: false
        }
        if (naoQualificados < 2) return null
        return "Esta parte tem $naoQualificados pessoas ainda não qualificadas " +
            "(aprendiz ou não batizado). Revise se faz sentido."
    }

    fun parseDate(value: String): LocalDate = runCatching {
        LocalDate.parse(value, DATE_FORMATTER)
    }.getOrElse { LocalDate.MIN }

    private fun lastAssignmentDate(brotherId: Long, privilegeId: Long, history: List<Meeting>): LocalDate? =
        history.filter { it.assignments.any { a -> a.brotherId == brotherId && a.privilegeId == privilegeId } }
            .map { parseDate(it.date) }
            .filter { it != LocalDate.MIN }
            .maxOrNull()

    fun normalizeName(value: String): String =
        Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
            .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .lowercase(Locale.ROOT)

    // Sequencial e monotônico dentro do processo: evita colisão de IDs (chave de
    // documento no Firestore e chave de `keep` na limpeza do sync). O valor inicial
    // deriva do relógio, mas o incremento atômico garante unicidade mesmo sob
    // concorrência entre threads.
    private val idCounter = AtomicLong(System.currentTimeMillis() * 1000L)

    fun nextId(): Long = idCounter.incrementAndGet()
}
