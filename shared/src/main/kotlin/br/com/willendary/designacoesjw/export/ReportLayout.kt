package br.com.willendary.designacoesjw.export

import java.time.YearMonth

/**
 * Formatos de lista disponíveis para exportação (PDF / Word .docx) e impressão.
 */
enum class ReportLayout(val label: String, val description: String) {
    MONTHLY_GRID(
        label = "Quadro do mês",
        description = "Tabela em paisagem com datas nas linhas e privilégios nas colunas"
    ),
    MEETING_LIST(
        label = "Lista por reunião",
        description = "Detalhamento de cada reunião do mês com privilégios e programa"
    ),
    BROTHERS_LIST(
        label = "Lista de irmãos",
        description = "Relação de irmãos ativos, situação, contato e privilégios habilitados"
    );

    fun fileName(month: YearMonth, extension: String): String {
        val ext = extension.trimStart('.')
        val ym = "${month.year}-${month.monthValue.toString().padStart(2, '0')}"
        return when (this) {
            MONTHLY_GRID -> "quadro-designacoes-$ym.$ext"
            MEETING_LIST -> "lista-designacoes-$ym.$ext"
            BROTHERS_LIST -> "lista-irmaos.$ext"
        }
    }

    val isLandscape: Boolean
        get() = this == MONTHLY_GRID
}
