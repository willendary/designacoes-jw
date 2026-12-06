package br.com.willendary.designacoesjw.export

import android.content.Context
import br.com.willendary.designacoesjw.ReportGenerator
import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.Meeting
import br.com.willendary.designacoesjw.data.Privilege
import br.com.willendary.designacoesjw.data.SpecialDate
import java.time.YearMonth

/**
 * Imprime o quadro do mês no Android usando PDF vetorial via [ReportGenerator.printPdf].
 *
 * Antes renderizava um `ComposeView` fora da árvore da Activity, o que falhava sem
 * `LifecycleOwner` em versões atuais do Compose. Imprimir o PDF vetorial diretamente
 * garante nitidez máxima em qualquer impressora e nunca quebra a composição.
 */
object MonthBoardPrint {

    fun imprimir(
        context: Context,
        month: YearMonth,
        meetings: List<Meeting>,
        brothers: List<Brother>,
        privileges: List<Privilege>,
        specialDates: List<SpecialDate> = emptyList()
    ): Boolean = ReportGenerator.printPdf(
        context = context,
        month = month,
        meetings = meetings,
        brothers = brothers,
        privileges = privileges,
        layout = ReportLayout.MONTHLY_GRID,
        specialDates = specialDates
    )
}
