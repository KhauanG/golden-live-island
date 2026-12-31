package com.khauan.ilha
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** O que o teste de caos (um dia inteiro de uso, ao acaso) achou, reduzido ao mínimo. */
class UsoTest {
    private lateinit var s: IslandService
    private fun msg(k: String) = Item(k, Tipo.NOTIFICACAO, k)
    private fun fila() = Central::class.java.getDeclaredField("fila").apply { isAccessible = true }.get(Central) as List<*>
    private fun limpa() { Central.esquecerFila(); Central.aviso.value = null; Central.continuos.value = emptyMap(); Central.preferida.value = null }
    @Before fun liga() { limpa(); s = IslandService(); IslandService.ativo = s }
    @After fun solta() { limpa(); IslandService.ativo = null }

    @Test fun fimDoTimerNaoApagaMensagemQueEspera() {
        s.estado.expandida = true; s.estado.aberto = "musica:x"; Central.avisar(msg("n:mae")); assertNull("espera o cartão aberto", Central.aviso.value)
        Central.avisar(msg(Relogio.FIM)); assertEquals(Relogio.FIM, Central.aviso.value?.chave); assertFalse("o cartão deu lugar ao alarme", s.estado.expandida)
        IslandService.ativo = null; Central.aviso.value = null; IslandService.ativo = s // dispensou o alarme, sem o serviço de notificações do Android
        s.estado.expandida = true; s.estado.aberto = "musica:x"; s.recolher(); assertEquals("n:mae", Central.aviso.value?.chave)
    }
    @Test fun fimDoTimerSemCartaoTambemNaoApaga() {
        Central.por(Item("n:tel", Tipo.CHAMADA, chamando = true)); Central.avisar(msg("n:mae")); assertEquals(1, fila().size)
        Central.avisar(msg(Relogio.FIM)); assertEquals(1, fila().size)
    }
    @Test fun recadoEscolhidoNaoMandaDepoisDaTelaApagar() {
        Central.por(Item("ilha.timer", Tipo.TIMER)); Central.guardar(msg("n:ana")); Central.preferida.value = "n:ana" // deslizou até a Ana
        Central.guardar(msg("n:bia")); assertFalse("n:ana" in Central.continuos.value)
        Central.esquecerEscolha(); Central.guardar(msg("n:ana")) // horas depois a Ana escreve de novo
        assertEquals("ilha.timer", Regras.arranjar(Central.continuos.value.values, Central.preferida.value).principal?.chave)
    }
    @Test fun atividadeEscolhidaContinuaDepoisDaTelaApagar() { Central.por(Item("ilha.crono", Tipo.CRONOMETRO)); Central.preferida.value = "ilha.crono"; Central.esquecerEscolha(); assertEquals("ilha.crono", Central.preferida.value) }
}
