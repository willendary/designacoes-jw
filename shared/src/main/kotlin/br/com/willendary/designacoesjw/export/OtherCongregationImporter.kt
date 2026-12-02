package br.com.willendary.designacoesjw.export

import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.UnavailableKind
import br.com.willendary.designacoesjw.data.UnavailablePeriod
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import java.time.LocalDate
import java.time.Month

enum class MatchConfidence(val label: String) {
    EXACT("Nome completo"),
    FIRST_LAST("Nome e sobrenome"),
    FIRST_NAME_UNIQUE("Primeiro nome único")
}

data class ImportedUnavailabilityMatch(
    val brother: Brother,
    val startDate: String, // dd/MM/yyyy
    val endDate: String,   // dd/MM/yyyy
    val reason: String,
    val confidence: MatchConfidence,
    val sourceLine: String,
    val selected: Boolean = true
)

data class OtherCongregationImportResult(
    val matches: List<ImportedUnavailabilityMatch>,
    val unmatchedLines: List<String>
)

/**
 * Importador local (100% offline, sem API key de IA) para listas de designações
 * de outra congregação ou reunião em outro idioma (ex.: texto copiado do WhatsApp).
 *
 * Reconhece:
 * - Cabeçalhos de data ("05/12/2026 - Quinta", "12 de dezembro", "05/12") aplicados às linhas seguintes;
 * - Datas inline ("05/12 - João Silva (Som)");
 * - Intervalos de data ("05/12 a 08/12");
 * - Nomes completos, nome + sobrenome ou primeiro nome único entre irmãos ativos.
 */
object OtherCongregationImporter {

    private val numericDateRegex = Regex("""\b(\d{1,2})[/. -](\d{1,2})(?:[/. -](\d{2,4}))?\b""")
    private val isoDateRegex = Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""")
    private val writtenDateRegex = Regex(
        """\b(\d{1,2})\s*(?:de\s+|/\s*)?(janeiro|jan|fevereiro|fev|marco|mar|abril|abr|maio|mai|junho|jun|julho|jul|agosto|ago|setembro|set|outubro|out|novembro|nov|dezembro|dez)(?:\s*(?:de\s+|/\s*)?(\d{2,4}))?\b""",
        RegexOption.IGNORE_CASE
    )

    private val monthMap = mapOf(
        "jan" to Month.JANUARY, "janeiro" to Month.JANUARY,
        "fev" to Month.FEBRUARY, "fevereiro" to Month.FEBRUARY,
        "mar" to Month.MARCH, "marco" to Month.MARCH,
        "abr" to Month.APRIL, "abril" to Month.APRIL,
        "mai" to Month.MAY, "maio" to Month.MAY,
        "jun" to Month.JUNE, "junho" to Month.JUNE,
        "jul" to Month.JULY, "julho" to Month.JULY,
        "ago" to Month.AUGUST, "agosto" to Month.AUGUST,
        "set" to Month.SEPTEMBER, "setembro" to Month.SEPTEMBER,
        "out" to Month.OCTOBER, "outubro" to Month.OCTOBER,
        "nov" to Month.NOVEMBER, "novembro" to Month.NOVEMBER,
        "dez" to Month.DECEMBER, "dezembro" to Month.DECEMBER
    )

    fun parse(
        rawText: String,
        brothers: List<Brother>,
        defaultYear: Int = LocalDate.now().year,
        defaultReason: String = "Designação em outra congregação/idioma"
    ): OtherCongregationImportResult {
        if (rawText.isBlank()) return OtherCongregationImportResult(emptyList(), emptyList())

        val activeBrothers = brothers.filter { it.active }
        val indexed = buildBrotherIndex(activeBrothers)

        val matches = mutableListOf<ImportedUnavailabilityMatch>()
        val unmatched = mutableListOf<String>()
        val seenKeys = mutableSetOf<Triple<Long, String, String>>()

        var currentRange: Pair<LocalDate, LocalDate>? = null

        rawText.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isBlank()) return@forEach

            val normalizedLine = AssignmentGenerator.normalizeName(line)
            val datesInLine = extractDates(normalizedLine, defaultYear)
            if (datesInLine.isNotEmpty()) {
                currentRange = if (datesInLine.size >= 2 && !datesInLine[1].isBefore(datesInLine[0])) {
                    datesInLine[0] to datesInLine[1]
                } else {
                    datesInLine[0] to datesInLine[0]
                }
            }

            val foundBrothers = findBrothersInLine(normalizedLine, indexed)
            val range = currentRange

            if (foundBrothers.isNotEmpty() && range != null) {
                val startStr = range.first.format(AssignmentGenerator.DATE_FORMATTER)
                val endStr = range.second.format(AssignmentGenerator.DATE_FORMATTER)
                foundBrothers.forEach { (brother, confidence) ->
                    val key = Triple(brother.id, startStr, endStr)
                    if (seenKeys.add(key)) {
                        matches += ImportedUnavailabilityMatch(
                            brother = brother,
                            startDate = startStr,
                            endDate = endStr,
                            reason = defaultReason.ifBlank { "Designação em outra congregação/idioma" },
                            confidence = confidence,
                            sourceLine = line
                        )
                    }
                }
            } else if (foundBrothers.isNotEmpty() && range == null) {
                unmatched += "Sem data identificada: $line"
            } else if (datesInLine.isEmpty() && line.length >= 4 && line.any { it.isLetter() } && line.contains(Regex("""[:\-–|•]"""))) {
                unmatched += line
            }
        }

        return OtherCongregationImportResult(
            matches = matches.sortedWith(
                compareBy<ImportedUnavailabilityMatch> { AssignmentGenerator.parseDate(it.startDate) }
                    .thenBy { AssignmentGenerator.normalizeName(it.brother.name) }
            ),
            unmatchedLines = unmatched.distinct()
        )
    }

    fun toUnavailablePeriod(match: ImportedUnavailabilityMatch): UnavailablePeriod =
        UnavailablePeriod(
            id = AssignmentGenerator.nextId(),
            startDate = match.startDate,
            endDate = match.endDate,
            reason = match.reason.trim().ifBlank { "Designação em outra congregação/idioma" },
            kind = UnavailableKind.OTHER_CONGREGATION
        )

    private data class IndexedBrother(
        val brother: Brother,
        val fullName: String,
        val firstName: String,
        val firstAndLast: String?,
        val uniqueFirstName: Boolean
    )

    private fun buildBrotherIndex(brothers: List<Brother>): List<IndexedBrother> {
        val normalizedNames = brothers.map { b ->
            val norm = AssignmentGenerator.normalizeName(b.name).replace(Regex("""\s+"""), " ").trim()
            val parts = norm.split(" ").filter { it.isNotBlank() }
            Triple(b, norm, parts)
        }
        val firstNameCounts = normalizedNames
            .mapNotNull { it.third.firstOrNull() }
            .groupingBy { it }
            .eachCount()

        return normalizedNames.map { (brother, full, parts) ->
            val first = parts.firstOrNull().orEmpty()
            val firstLast = if (parts.size >= 2) "${parts.first()} ${parts.last()}" else null
            IndexedBrother(
                brother = brother,
                fullName = full,
                firstName = first,
                firstAndLast = firstLast,
                uniqueFirstName = first.length >= 4 && (firstNameCounts[first] ?: 0) == 1
            )
        }.sortedByDescending { it.fullName.length }
    }

    private fun findBrothersInLine(
        normalizedLine: String,
        index: List<IndexedBrother>
    ): List<Pair<Brother, MatchConfidence>> {
        val result = mutableListOf<Pair<Brother, MatchConfidence>>()
        val matchedIds = mutableSetOf<Long>()

        // 1. Nome completo exato
        index.forEach { entry ->
            if (entry.fullName.length >= 3 && containsWordPhrase(normalizedLine, entry.fullName)) {
                if (matchedIds.add(entry.brother.id)) {
                    result += entry.brother to MatchConfidence.EXACT
                }
            }
        }

        // 2. Primeiro + último nome
        index.forEach { entry ->
            val fl = entry.firstAndLast
            if (fl != null && entry.brother.id !in matchedIds && containsWordPhrase(normalizedLine, fl)) {
                if (matchedIds.add(entry.brother.id)) {
                    result += entry.brother to MatchConfidence.FIRST_LAST
                }
            }
        }

        // 3. Primeiro nome único (apenas se nenhum outro irmão com esse primeiro nome existe)
        index.forEach { entry ->
            if (entry.uniqueFirstName && entry.brother.id !in matchedIds && containsWordPhrase(normalizedLine, entry.firstName)) {
                if (matchedIds.add(entry.brother.id)) {
                    result += entry.brother to MatchConfidence.FIRST_NAME_UNIQUE
                }
            }
        }

        return result
    }

    private fun containsWordPhrase(text: String, phrase: String): Boolean {
        val pattern = Regex("""(?<![a-z0-9])${Regex.escape(phrase)}(?![a-z0-9])""")
        return pattern.containsMatchIn(text)
    }

    private fun extractDates(normalizedLine: String, defaultYear: Int): List<LocalDate> {
        val found = mutableListOf<Pair<Int, LocalDate>>()

        isoDateRegex.findAll(normalizedLine).forEach { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@forEach
            val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
            val d = m.groupValues[3].toIntOrNull() ?: return@forEach
            safeDate(y, mo, d)?.let { found += m.range.first to it }
        }

        writtenDateRegex.findAll(normalizedLine).forEach { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@forEach
            val monthKey = m.groupValues[2].lowercase()
            val month = monthMap[monthKey] ?: return@forEach
            val rawYear = m.groupValues[3].toIntOrNull()
            val year = normalizeYear(rawYear, defaultYear)
            safeDate(year, month.value, d)?.let { found += m.range.first to it }
        }

        numericDateRegex.findAll(normalizedLine).forEach { m ->
            // Ignora sobreposição com data ISO já capturada
            if (found.any { kotlin.math.abs(it.first - m.range.first) <= 4 }) return@forEach
            val d = m.groupValues[1].toIntOrNull() ?: return@forEach
            val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
            val rawYear = m.groupValues[3].toIntOrNull()
            if (d !in 1..31 || mo !in 1..12) return@forEach
            val year = normalizeYear(rawYear, defaultYear)
            safeDate(year, mo, d)?.let { found += m.range.first to it }
        }

        return found.sortedBy { it.first }.map { it.second }.distinct()
    }

    private fun normalizeYear(rawYear: Int?, defaultYear: Int): Int = when {
        rawYear == null -> defaultYear
        rawYear < 100 -> 2000 + rawYear
        rawYear in 2000..2100 -> rawYear
        else -> defaultYear
    }

    private fun safeDate(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()
}
