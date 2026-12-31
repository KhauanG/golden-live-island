package com.khauan.ilha

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Mensagem que espera a vez, e o que o registro diz dela. */
class EstadosTest {
    private lateinit var s: IslandService
    private fun chega(k: String) { Chegadas.por(k, "com.whatsapp", Chegadas.PARADA); Central.avisar(Item(k, Tipo.NOTIFICACAO, k)) }
    private fun fim(k: String) = Chegadas.lista().first { it.chave == k }.fim
    private fun limpa() { Central.esquecerFila(); Central.aviso.value = null; Central.continuos.value = emptyMap(); Central.preferida.value = null; Chegadas.limpar() }
    private fun ocupa() { s.estado.expandida = true; s.estado.aberto = "musica:x" }
    @Before fun liga() { limpa(); s = IslandService(); IslandService.ativo = s }
    @After fun solta() { limpa(); IslandService.ativo = null }

    @Test fun apagarATelaNaoPerdeAMensagemQueEspera() {
        ocupa(); Central.avisar(Item("s:som", Tipo.SOM)); chega("n:mae"); assertEquals(Chegadas.ESPERA, fim("n:mae"))
        Central.soMensagens(); s.recolher(); assertEquals("n:mae", Central.aviso.value?.chave)
        Central.fecharAviso(); assertNull("o sinal do sistema não volta", Central.aviso.value)
    }
    @Test fun quemPerdeuAVezNaoFicaEsperandoNoRegistro() {
        ocupa(); chega("n:ana"); chega("n:bia"); assertEquals(Chegadas.PASSOU, fim("n:ana")); assertEquals(Chegadas.ESPERA, fim("n:bia"))
        Central.tirar("n:bia"); assertEquals(Chegadas.PASSOU, fim("n:bia"))
    }
    @Test fun fimDoTimerNaoTiraAMensagemDaFilaNemDoRegistro() { ocupa(); chega("n:ana"); Central.avisar(Item(Relogio.FIM, Tipo.NOTIFICACAO)); assertFalse(s.estado.expandida); assertEquals(Relogio.FIM, Central.aviso.value?.chave); assertEquals(Chegadas.ESPERA, fim("n:ana")) }
    @Test fun ilhaLigadaNuncaDizQueEstavaDesligada() { chega("n:a"); chega("n:b"); chega("n:c"); for (k in listOf("n:a", "n:b", "n:c")) assertNotEquals(k, Chegadas.PARADA, fim(k)) }
}
