package com.khauan.ilha

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class HoraCertaTest {
    private val s = 1_700_000_000_000L
    private fun nova(a: Vista, b: Vista, umaVez: Boolean = true, conversa: Boolean = true) = Regras.novidade(a, b, umaVez, conversa = conversa)
    /** Censurada: a hora da mensagem é a da entrega; [quando] é a que o app escreveu. */
    private fun oculta(quando: Long, entregue: Long) = Vista(7, entregue, falas = listOf(entregue.hashCode()), em = entregue, quando = quando, oculta = true)
    private fun comum(hora: Long, em: Long = hora, quando: Long = hora) = Vista(hora.hashCode(), hora, falas = listOf(hora.hashCode()), em = em, quando = quando)
    @After fun solta() = Chegadas.limpar()

    @Test fun censuradaRepostaNaoReabre() = assertFalse(nova(oculta(s, s + 1000), oculta(s, s + 60_000)))
    @Test fun censuradaNovaAbre() { assertTrue(nova(oculta(s, s + 1000), oculta(s + 5000, s + 6000))); assertTrue("chegou atrasada", nova(oculta(s, s + 1000), oculta(s - 5000, s + 6000))) }
    /** Volta o sinal às 10:05: a das 10:00 vem censurada, a das 10:01 vem comum. */
    @Test fun comumDepoisDeCensuradaAbre() { assertTrue(nova(oculta(s, s + 300_000), comum(s + 60_000, s + 301_000))); assertFalse("a mesma, agora sem censura", nova(oculta(s, s + 300_000), comum(s, s + 301_000))) }
    @Test fun censuradaDepoisDeComumAbre() { assertTrue(nova(comum(s), oculta(s + 5000, s + 5100))); assertFalse("a mesma, agora censurada", nova(comum(s), oculta(s, s + 60_000))) }
    @Test fun semHoraDoAppNaDuvidaAbre() { assertTrue(nova(oculta(0, s), oculta(0, s + 60_000))); assertTrue("hora do app parada, mensagem mais nova", nova(oculta(s, s + 1000), comum(s + 90_000, quando = s))) }
    @Test fun appQueNaoMexeNaHora() {
        assertTrue(Regras.horaParada(comum(s), comum(s + 9000, quando = s))); assertFalse(Regras.horaParada(comum(s), comum(s + 9000)))
        assertFalse("a resposta da pessoa não prova nada", Regras.horaParada(comum(s), comum(s + 9000, quando = s).copy(minha = true)))
    }
    @Test fun okEOkEmConversaSemLista() {
        val a = Vista(1, em = s, quando = s); val reposta = Vista(1, em = s + 10_000, quando = s)
        assertFalse(nova(a, reposta)); assertTrue(Regras.firmou(a, reposta, false)); assertFalse("reposta pelo Android ao agrupar", Regras.firmou(a, reposta, true)); assertFalse(Regras.firmou(a, reposta.copy(em = s + 900), false))
        assertTrue(nova(reposta.copy(firme = true), Vista(1, em = s + 20_000, quando = s + 20_000)))
        assertTrue("conversa que toca sempre: na dúvida abre", nova(a, reposta, umaVez = false))
    }
    @Test fun repostaNaoENovaEmAppComum() {
        val a = Vista(1, em = s, quando = s); fun n(b: Vista, de: Vista = a) = nova(de, b, umaVez = false, conversa = false)
        assertFalse(n(Vista(1, em = s + 60_000, quando = s))); assertTrue("ok e ok", n(Vista(1, em = s + 60_000, quando = s + 60_000))); assertTrue("sem hora vale a regra antiga", n(Vista(1, em = s + 60_000), Vista(1, em = s)))
        assertTrue("saiu da barra e voltou", n(Vista(1, em = s + 60_000, quando = s), a.copy(saiu = true))); assertTrue(n(Vista(2, em = s + 60_000, quando = s)))
    }
    @Test fun silenciosaQueSoTrocaDeTexto() {
        assertTrue("clima", Regras.soTroca(true, false, "com.sec.android.daemonapp", false)); assertFalse("a que toca", Regras.soTroca(false, false, "x", false)); assertFalse("iFood", Regras.soTroca(true, false, "br.com.brainweb.ifood", false))
        assertFalse("e-mail ou com botão de responder", Regras.soTroca(true, false, "com.google.android.gm", true)); assertTrue("barra de progresso", Regras.soTroca(true, true, "br.com.brainweb.ifood", true))
    }
    @Test fun chavesQueFaltaram() { assertEquals(listOf("b"), Regras.faltam(arrayOf("a", "b", "c"), setOf("n:a"), setOf("c"))); assertTrue(Regras.faltam(null, emptySet(), emptySet()).isEmpty()) }
    @Test fun canalDePropaganda() {
        for (c in listOf("Promoções", "Ofertas e novidades", "Marketing", "Cupons", "Mensagens promocionais")) assertTrue(c, Leitura.propaganda(null, "x", c))
        for (c in listOf("Pedidos e promoções", "Atualizações da entrega", "Compromissos", "Mensagens", "Geral", "", null)) assertFalse("$c", Leitura.propaganda(null, "x", c))
        assertTrue(Leitura.propaganda("promo", "x", "Geral")); assertTrue(Leitura.propaganda(null, "android.app.promotions", null)); assertFalse("notícia não é propaganda", Leitura.propaganda(null, "android.app.news", "Notícias"))
    }
    @Test fun atualizacaoNaoApagaAQueEsperaSerVista() {
        Chegadas.por("n:a", "w", Chegadas.PARADA); Chegadas.atualizou("n:a", "w"); assertEquals(listOf(Chegadas.PARADA), Chegadas.lista().map { it.fim })
        Chegadas.viu("n:a"); repeat(3) { Chegadas.atualizou("n:a", "w") }; assertEquals(listOf(Chegadas.ATUALIZOU, Chegadas.APARECEU), Chegadas.lista().map { it.fim }); assertTrue(Chegadas.vista("n:a"))
    }
}
