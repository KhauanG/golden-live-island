package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

class ConversaTest {
    private fun f(q: String, t: String, minha: Boolean = false, foto: String = "") = Fala(q, t, minha, foto)
    private fun cabem(l: List<Fala>, espaco: Float = 15.5f, grupo: Boolean = true) = Conversa.cabem(l, grupo, espaco, 1f)

    @Test fun ultimasQuatroSemVazias() { val l = Conversa.ultimas(listOf(f("A", "1"), f("A", "2"), f("A", " "), f("A", "3"), f("A", "4"), f("A", " 5 "))); assertEquals(listOf("2", "3", "4", "5"), l.map { it.texto }) }
    @Test fun soAFotoMaisNova() { val l = Conversa.ultimas(listOf(f("A", "", foto = "content://1"), f("A", "x", foto = "content://2"), f("A", "y"))); assertEquals(listOf("", "content://2", ""), l.map { it.foto }) }
    @Test fun umaSoFicaComoAntes() { assertFalse(Conversa.tem(emptyList())); assertFalse(Conversa.tem(listOf(f("A", "oi")))); assertTrue(Conversa.tem(listOf(f("A", "oi", foto = "content://1")))) }
    @Test fun nomeSoQuandoMudaQuemFala() { val l = listOf(f("Ana", "1"), f("Ana", "2"), f("", "3", true), f("Ana", "4"))
        assertEquals(listOf("Ana", "", "", "Ana"), cabem(l).map { it.nome }); assertTrue(cabem(l, grupo = false).all { it.nome.isEmpty() }) }
    @Test fun nuncaPassaDoEspaco() { val longa = "palavra ".repeat(40)
        for (n in 1..4) for (espaco in listOf(2.7f, 3.5f, 5f, 6f, 8f, 15.5f)) { val r = cabem(List(n) { f("P$it", longa) }, espaco); assertTrue(r.isNotEmpty()); assertEquals("a mais nova entra sempre", "P${n - 1}", r.last().fala.quem)
            assertTrue("$n em $espaco", if (r.size == 1) r[0].max <= espaco else r.sumOf { it.max + 1.25 } <= espaco) } }
    @Test fun quatroLongasCabemEmPe() = assertEquals(listOf(2, 2, 2, 4), cabem(List(4) { f("P$it", "palavra ".repeat(40)) }).map { it.max })
    @Test fun comOTecladoCabeMenos() { val l = List(4) { f("P", "palavra ".repeat(9)) }; assertTrue(Conversa.espaco(false, true, true, 1f) < Conversa.espaco(false, false, true, 1f)); assertTrue(cabem(l, Conversa.espaco(true, false, true, 1f)).size < cabem(l).size) }

    @Test fun naTelaBloqueadaNadaDaConversaAparece() {
        val v = Item("n:1", Tipo.RECADO, "Ana", "segredo", "p", "WhatsApp", privado = true, conversa = listOf(f("Ana", "segredo", foto = "content://segredo")), grupo = "segredo da família", sugestoes = listOf("segredo"), botoes = listOf(Botao("segredo", null))).visto()
        assertTrue(v.conversa.isEmpty()); assertEquals("", v.grupo); assertTrue(v.sugestoes.isEmpty()); assertFalse(v.toString().contains("segredo"))
    }

    @Test fun prontasNaOrdemESemRepetir() { val m = listOf("👍", "Ok", "Já respondo"); fun p(a: List<String>, s: List<String>, x: List<String> = m) = Conversa.prontas(a, s, x, 320f)
        assertEquals(m, p(emptyList(), emptyList())); assertEquals(listOf("Sim", "👍", "Ok"), p(listOf("Sim"), emptyList())); assertEquals("do Android entra uma só", listOf("Oi!", "👍", "Ok"), p(emptyList(), listOf("Oi!", "Olá", "E aí")))
        assertEquals(listOf("ok", "👍", "Já respondo"), p(listOf("ok"), emptyList())); assertEquals(emptyList<String>(), p(emptyList(), emptyList(), emptyList())); assertEquals(3, p(List(9) { "r$it" }, emptyList()).size)
        assertEquals("a que não cabe inteira cede o lugar", listOf("Ok"), Conversa.prontas(emptyList(), emptyList(), listOf("Estou no trânsito, já respondo", "Ok"), 160f)) }
    @Test fun doisToquesUmEnvio() { assertFalse(Conversa.repetida(5_000, 0)); assertTrue(Conversa.repetida(5_300, 5_000)); assertFalse(Conversa.repetida(6_500, 5_000)) }
    @Test fun fotoReduzida() { assertEquals(1, Fotos.divisor(720, 400)); assertEquals(6, Fotos.divisor(4000, 3000)); assertNull(Fotos.divisor(20_000, 20_000)); assertNull(Fotos.divisor(0, 10)); for (l in 1..9000 step 37) assertTrue(l / Fotos.divisor(l, 1)!! <= 720) }

    @Test fun alturaMudaComAsFalasESoNoCartaoAberto() { val i = Item("n", Tipo.RECADO, "Ana", "oi"); fun m(l: List<Fala>, f: Forma = Forma.EXPANDIDA) = Alturas.modelo(i.copy(conversa = l), f, false, 1f)
        val a = f("A", "a"); val b = f("A", "b")
        assertNotEquals(m(listOf(a, b)), m(listOf(a, b, a))); assertEquals(m(listOf(a, b)), m(listOf(b, a))); assertEquals(m(emptyList(), Forma.AVISO), m(listOf(a, b), Forma.AVISO)); assertFalse(m(listOf(f("A", "segredo"), b)).contains("segredo")) }
    @Test fun timerParadoPelosBotoes() { assertTrue(Leitura.parado(listOf("Cancelar", "Retomar"))); assertTrue(Leitura.parado(listOf("CONTINUAR"))); assertFalse(Leitura.parado(listOf("Cancelar", "Pausar"))); assertFalse(Leitura.parado(emptyList())) }
}
