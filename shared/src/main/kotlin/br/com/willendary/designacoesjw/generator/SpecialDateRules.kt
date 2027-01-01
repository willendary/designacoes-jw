package br.com.willendary.designacoesjw.generator

import br.com.willendary.designacoesjw.data.Privilege
import br.com.willendary.designacoesjw.data.ReaderGrant
import br.com.willendary.designacoesjw.data.SpecialDate
import br.com.willendary.designacoesjw.data.SpecialDateKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Regras de datas especiais da congregação:
 * - Assembleia e Congresso: não há reunião de meio de semana nem de fim de semana na semana do evento.
 * - Visita do Superintendente de Circuito: há reuniões, mas não há Leitura do Livro nem leitura de A Sentinela.
 */
object SpecialDateRules {

    /**
     * Verifica se [date] cai na semana (segunda a domingo) coberta por [specialDate].
     * Assim, mesmo que o usuário informe apenas o dia da assembleia (ex.: sábado ou domingo)
     * ou o dia inicial da visita (ex.: terça-feira), toda a semana correspondente é afetada.
     */
    fun isDateInSpecialWeek(date: LocalDate, specialDate: SpecialDate): Boolean {
        if (date == LocalDate.MIN) return false
        val start = AssignmentGenerator.parseDate(specialDate.startDate)
        val end = AssignmentGenerator.parseDate(specialDate.endDate).let {
            if (it == LocalDate.MIN || it.isBefore(start)) start else it
        }
        if (start == LocalDate.MIN) return false
        val weekStart = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = end.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        return !date.isBefore(weekStart) && !date.isAfter(weekEnd)
    }

    /** Retorna o primeiro evento especial aplicável à semana de [date], priorizando bloqueio de reunião. */
    fun specialDateForDate(date: LocalDate, specialDates: List<SpecialDate>): SpecialDate? {
        if (date == LocalDate.MIN || specialDates.isEmpty()) return null
        val matching = specialDates.filter { isDateInSpecialWeek(date, it) }
        return matching.firstOrNull { it.kind == SpecialDateKind.ASSEMBLY || it.kind == SpecialDateKind.CONVENTION }
            ?: matching.firstOrNull()
    }

    /** Verdadeiro quando a semana de [date] tem Assembleia ou Congresso (sem reuniões locais). */
    fun isNoMeetingDate(date: LocalDate, specialDates: List<SpecialDate>): Boolean =
        specialDates.any {
            (it.kind == SpecialDateKind.ASSEMBLY || it.kind == SpecialDateKind.CONVENTION) &&
                isDateInSpecialWeek(date, it)
        }

    /** Verdadeiro quando a semana de [date] é semana de Visita do Viajante. */
    fun isCoVisitWeek(date: LocalDate, specialDates: List<SpecialDate>): Boolean =
        specialDates.any { it.kind == SpecialDateKind.CO_VISIT && isDateInSpecialWeek(date, it) }

    /** Identifica o privilégio de Leitura do Livro (omitido durante a visita). */
    fun isBookReaderPrivilege(privilege: Privilege): Boolean {
        if (privilege.readerGrant == ReaderGrant.BOOK) return true
        val name = AssignmentGenerator.normalizeName(privilege.name)
        return "leitor do livro" in name || "leitura do livro" in name || "leitor livro" in name
    }

    /** Identifica se o privilégio corresponde à Leitura de A Sentinela (omitida na visita). */
    fun isSentinelReaderPrivilege(privilege: Privilege): Boolean {
        if (privilege.readerGrant == ReaderGrant.SENTINEL) return true
        val name = AssignmentGenerator.normalizeName(privilege.name)
        return ("leitor" in name || "leitura" in name) && "sentinela" in name
    }
}
