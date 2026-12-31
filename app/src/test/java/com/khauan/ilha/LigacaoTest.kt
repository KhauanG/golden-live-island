package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

class LigacaoTest {
    private val zap = "com.whatsapp"; private val tel = "com.samsung.android.incallui"
    private val nao = Botao("Recusar", null, tom = Tom.NAO); private val sim = Botao("Atender", null, tom = Tom.SIM)

    @Test fun triagemTocandoTemOsDoisBotoes() {
        assertEquals("fim" to "atende", Ligacao.tocando("atende", null, "fim")); assertEquals("recusa" to "atende", Ligacao.tocando("atende", "recusa", "fim"))
        assertNull(Ligacao.tocando(null, null, "fim")) // em curso: o ramo do mudo e do encerrar
        for (t in 0..3) assertTrue("$t", Ligacao.chamando(t, listOf(nao, sim)))
        assertFalse(Ligacao.chamando(2, listOf(nao))); assertFalse(Ligacao.chamando(0, listOf(nao))); assertTrue(Ligacao.chamando(1, emptyList()))
    }
    @Test fun textoDeQuemAindaNaoFala() {
        for (s in listOf("Chamando…", "Ligando…", "Tocando", "Conectando...", "Calling…", "Ringing", "Chamada de voz · Chamando…", "Sem resposta", "Chamada não atendida", "Ocupado", "Chamada encerrada")) assertTrue(s, Ligacao.calada(s))
        for (s in listOf("Chamada de voz em andamento", "Reconectando…", "Chamada de vídeo", "Ongoing voice call", "Toque para voltar à chamada", "", "Em espera")) assertFalse(s, Ligacao.calada(s))
    }
    @Test fun feitaPelaPessoa() {
        assertEquals(0L, Ligacao.inicio(zap, true, 1_000, 0, null, 1_000)) // cronômetro ligado desde o toque
        val e = Ligacao.Espera(9_000, false)
        assertEquals(20_000L, Ligacao.inicio(zap, false, 1_000, 0, e, 20_000)); assertEquals(20_000L, Ligacao.inicio(zap, false, 1_000, 20_000, e, 60_000)) // corrigida uma vez, não anda mais
        assertEquals(19_800L, Ligacao.inicio(zap, false, 19_800, 0, e, 20_000)) // o app trocou a hora: vale a dele
        assertEquals(0L, Ligacao.inicio(zap, false, 0, 0, e, 20_000)) // sem cronômetro, "em curso" não prova que atenderam
    }
    @Test fun recebidaContaDeQuandoFoiAtendida() {
        val e = Ligacao.Espera(5_000, true)
        assertEquals(8_000L, Ligacao.inicio("org.telegram.messenger", false, 0, 0, e, 8_000)); assertEquals(8_000L, Ligacao.inicio("org.telegram.messenger", false, 0, 8_000, e, 90_000))
        assertEquals(0L, Ligacao.inicio(zap, true, 0, 0, e, 8_000)) // atendeu e ainda conecta
        assertEquals(8_000L, Ligacao.inicio(zap, true, 0, 8_000, e, 30_000)) // conectando de novo no meio da conversa
        assertEquals(0L, Ligacao.inicio(zap, false, 0, 0, null, 8_000)) // o leitor voltou no meio: não inventa
    }
    @Test fun cronometroNormalSegueComoEra() {
        assertEquals(5_000L, Ligacao.inicio(zap, false, 5_000, 0, null, 6_000)); assertEquals(5_000L, Ligacao.inicio(zap, false, 5_300, 5_000, null, 9_000)); assertEquals(5_000L, Ligacao.inicio(zap, false, 0, 5_000, null, 9_000))
        assertEquals(5_000L, Ligacao.inicio(tel, true, 5_000, 0, Ligacao.Espera(7_000, true), 8_000)); assertEquals(0L, Ligacao.inicio(tel, false, 0, 5_000, null, 9_000)) // em espera o telefone tira o tempo
    }
    @Test fun copiaDoAndroid() {
        fun i(p: String, toca: Boolean = true) = Item("n:$p", Tipo.CHAMADA, pacote = p, chamando = toca)
        assertTrue(Ligacao.propria(i(zap))); assertFalse(Ligacao.propria(i(zap, false))); assertFalse(Ligacao.propria(i(tel))); assertFalse(Ligacao.propria(i("com.android.server.telecom"))); assertFalse(Ligacao.propria(i("com.google.android.dialer")))
    }
    @Test fun anotacaoSemNomeEQueNaoEncheALista() {
        fun l(ha: Long) = Anotado.ligacao(2, listOf("answer", "hangUp"), false, ha)
        assertEquals(" | ligacao tipo=2 oficiais=[answer, hangUp] falando relogio=0s", l(3)); assertEquals(l(61), l(900)); assertEquals(l(-9), l(-3_000))
    }
}
