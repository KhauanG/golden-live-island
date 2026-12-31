package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class ServicoTest {
    private val tela = 1080; private val faixa = 95; private val barra = Triple(0, 1080, 79); private val aviso = Triple(0, 1080, 420)
    @Test fun avisoFlutuanteNaoETelaCheia() {
        assertEquals(true, Barra.naLista(listOf(barra), tela, faixa)); assertEquals(true, Barra.naLista(listOf(Triple(0, 1024, 420), barra), tela, faixa))
        assertNull("o pop-up cobre a barra: não dá para saber", Barra.naLista(listOf(aviso), tela, faixa))
        assertEquals("num jogo não sobra nada no topo", false, Barra.naLista(listOf(Triple(2300, 1080, 40)), tela, faixa)); assertEquals(false, Barra.naLista(emptyList(), tela, faixa))
    }
    /** A linha principal pede, a fila grava depois, e uma gravação pode falhar: em qualquer ordem, o que fica é o último pedido. */
    @Test fun configuracaoAntigaNuncaGanhaDaNova() { for (semente in 0 until 3000) {
        val r = Random(semente); val u = Ultimo<String>(); var pedidos = 0; val fila = ArrayDeque<Unit>(); val volta = ArrayDeque<String>(); var gravado = "?"; var ultimo = "?"
        fun grava() { fila.removeFirst(); val a = u.alvo ?: return; if (r.nextInt(5) == 0) volta += a else gravado = a }
        fun pede(s: String) { ultimo = s; if (u.pede(s)) { fila += Unit; pedidos++ } }
        repeat(30) { when (r.nextInt(3)) { 0 -> pede("c" + r.nextInt(3)); 1 -> if (fila.isNotEmpty()) grava(); else -> if (volta.isNotEmpty()) u.falhou(volta.removeFirst()) } }
        while (fila.isNotEmpty()) grava(); while (volta.isNotEmpty()) u.falhou(volta.removeFirst())
        if (u.alvo != null) assertEquals("semente $semente", ultimo, gravado)
        else { assertTrue("a falha deixa pedir de novo", u.pede(ultimo)); assertEquals(ultimo, u.alvo) }
    } }
    @Test fun pedidoRepetidoNaoGravaDeNovo() { val u = Ultimo<String>(); assertTrue(u.pede("a")); assertFalse(u.pede("a")); assertTrue(u.pede("b")); u.falhou("a"); assertEquals("a falha do antigo não apaga o novo", "b", u.alvo) }

    @Test fun insisteNoLeitorTresVezesEPara() {
        assertEquals("primeira: já", 0L, Saude.insistir(1_000, -60_000, 0, true)); assertEquals("com a tela apagada só a primeira", 0L, Saude.insistir(1_000, -60_000, 0, false)); assertNull(Saude.insistir(100_000, 1_000, 1, false))
        assertEquals("um minuto entre elas", 50_000L, Saude.insistir(11_000, 1_000, 1, true)); assertEquals(0L, Saude.insistir(61_000, 1_000, 2, true)); assertNull(Saude.insistir(500_000, 1_000, 3, true))
    }

    @Test fun limparLevaSoOResumoQueSobraria() {
        val a = Posta("a", "zap", false, true); val b = Posta("b", "zap", false, true); val resumo = Posta("r", "zap", true, true); val outro = Posta("o", "mail", true, true)
        assertEquals(listOf("a", "r"), aLimpar("a", listOf(a, resumo, outro))); assertEquals("outra conversa ainda usa o resumo", listOf("a"), aLimpar("a", listOf(a, b, resumo)))
        assertEquals("a irmã não é resumo", listOf("a"), aLimpar("a", listOf(a, b))); assertEquals(listOf("a"), aLimpar("a", listOf(a, Posta("r", "zap", true, false))))
        assertTrue("presa não sai", aLimpar("x", listOf(Posta("x", "zap", false, false), resumo)).isEmpty()); assertTrue("já saiu", aLimpar("a", listOf(resumo)).isEmpty())
    }
}
