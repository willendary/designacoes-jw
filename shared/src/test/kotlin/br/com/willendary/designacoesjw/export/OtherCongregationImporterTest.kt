package br.com.willendary.designacoesjw.export

import br.com.willendary.designacoesjw.data.Brother
import br.com.willendary.designacoesjw.data.UnavailableKind
import br.com.willendary.designacoesjw.generator.AssignmentGenerator
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class OtherCongregationImporterTest {

    @Test
    fun `importador local reconhece lista de whatsapp com datas em cabecalho e inline`() {
        val brothers = listOf(
            Brother(id = 1, name = "João Carlos Silva"),
            Brother(id = 2, name = "Pedro Henrique Costa"),
            Brother(id = 3, name = "Marcos Oliveira"),
            Brother(id = 4, name = "João Paulo Souza")
        )

        val text = """
            05/12/2026 - Quinta (Grupo Espanhol)
            Som: João Silva
            Microfone: Marcos
            
            12 de dezembro
            Indicador: Pedro Henrique Costa
            
            19/12 a 20/12 - João Paulo Souza
        """.trimIndent()

        val result = OtherCongregationImporter.parse(text, brothers, defaultYear = 2026)

        assertEquals(4, result.matches.size)

        val joaoSilva = result.matches.first { it.brother.id == 1L }
        assertEquals("05/12/2026", joaoSilva.startDate)
        assertEquals("05/12/2026", joaoSilva.endDate)
        assertEquals(MatchConfidence.FIRST_LAST, joaoSilva.confidence)

        val marcos = result.matches.first { it.brother.id == 3L }
        assertEquals("05/12/2026", marcos.startDate)
        assertEquals(MatchConfidence.FIRST_NAME_UNIQUE, marcos.confidence)

        val pedro = result.matches.first { it.brother.id == 2L }
        assertEquals("12/12/2026", pedro.startDate)
        assertEquals(MatchConfidence.EXACT, pedro.confidence)

        val joaoPaulo = result.matches.first { it.brother.id == 4L }
        assertEquals("19/12/2026", joaoPaulo.startDate)
        assertEquals("20/12/2026", joaoPaulo.endDate)

        // Verifica bloqueio real no gerador
        val period = OtherCongregationImporter.toUnavailablePeriod(joaoSilva)
        assertEquals(UnavailableKind.OTHER_CONGREGATION, period.kind)
        val updatedBrother = brothers[0].copy(unavailabilities = listOf(period))
        assertTrue(AssignmentGenerator.isBrotherUnavailableOn(updatedBrother, LocalDate.of(2026, 12, 5)))
        assertFalse(AssignmentGenerator.isBrotherUnavailableOn(updatedBrother, LocalDate.of(2026, 12, 6)))
    }
}
