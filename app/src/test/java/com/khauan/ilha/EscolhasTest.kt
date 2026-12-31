package com.khauan.ilha

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class EscolhasTest {
    @Test fun umAppNuncaFicaNasDuasListas() {
        val antigo = Prefs(semAviso = setOf("a")); assertEquals("a lista antiga continua valendo", Mostra.NADA, antigo.mostra("a")); assertEquals(Mostra.TUDO, antigo.mostra("b"))
        val v = antigo.mostrar("a", Mostra.VIVOS); assertEquals(Mostra.VIVOS, v.mostra("a")); assertTrue(v.semAviso.isEmpty())
        val n = v.mostrar("a", Mostra.NADA); assertEquals(setOf("a"), n.semAviso); assertTrue(n.soVivos.isEmpty())
        assertEquals(Prefs(), n.mostrar("a", Mostra.TUDO))
    }
    @Test fun padraoGuardaAsListas() {
        val p = Prefs(largura = 200, repouso = false, favoritos = listOf("f"), semAviso = setOf("a"), soVivos = setOf("v"), semIlha = setOf("i"), modelos = mapOf("Buds" to "X"), respostas = listOf("Chego já"))
        val n = p.padrao(); assertEquals(Prefs().largura, n.largura)
        assertEquals(p, n.copy(largura = 200, repouso = false)); assertEquals(p, Prefs.de(JSONObject(p.json().toString())))
    }
    @Test fun alturaComecaNaCamera() { assertEquals(22, alturaMinima(0f)); assertEquals(35, alturaMinima(30f)); assertEquals("a régua nunca fica sem caminho", 47, alturaMinima(60f)) }
    @Test fun respostasSemVaziaNemRepetida() {
        assertEquals(listOf("Ok", "Já vou"), respostasLimpas(listOf(" Ok ", "", "Ok", "  ", "Já vou"))); assertEquals(6, respostasLimpas(List(9) { "r$it" }).size); assertEquals(LETRAS_RESPOSTA, respostasLimpas(listOf("x".repeat(90)))[0].length)
    }
    @Test fun buscaSemAcento() { assertEquals("musica", semAcento("Música")); assertTrue(semAcento("cao") in semAcento("Edição de Vídeo Ação CÃO")) }
    @Test fun testeDizPorQueNaoAparece() {
        assertNull(impede(true, true, true)); assertTrue(impede(true, true, false)!!.contains("Mostrar a ilha")); assertTrue(impede(false, true, true)!!.contains("parou")); assertTrue(impede(false, false, true)!!.contains("Libere"))
    }
    @Test fun blocoEscondeEmVezDeDesligar() {
        assertEquals(Bloco.ESCONDER, toqueNoBloco(true, true, false)); assertEquals(Bloco.DESLIGAR, toqueNoBloco(true, true, true))
        for (pode in listOf(true, false)) assertEquals("escondida: o toque mostra, nunca desliga", Bloco.MOSTRAR, toqueNoBloco(true, false, pode))
        assertEquals(Bloco.LIBERAR, toqueNoBloco(false, true, false)); assertEquals(Bloco.RELIGAR, toqueNoBloco(false, false, true))
    }
    @Test fun consertoSoQuandoMudaAlgo() {
        val p = Prefs(semAviso = setOf("a"), silenciosas = true, noFoco = false)
        assertEquals(Mostra.TUDO, conserto(Chegadas.FORA, "a", p)!!.second(p).mostra("a")); assertNull("já voltou", conserto(Chegadas.FORA, "b", p))
        assertTrue(conserto(Chegadas.FOCO, "a", p)!!.second(p).noFoco); assertNull("canal mínimo cai aqui com o ajuste já ligado", conserto(Chegadas.CALADA, "a", p)); assertNull(conserto(Chegadas.APARECEU, "a", p))
    }
    @Test fun soOCanalDeTesteFuraARegra() { assertTrue(Teste.eDaqui("x", "x", "teste")); assertFalse("o fim do timer continua ignorado", Teste.eDaqui("x", "x", "timer")); assertFalse(Teste.eDaqui("y", "x", "teste")) }
    @Test fun resultadoDizOndeParou() {
        assertTrue(Teste.resultado(null, false).contains("parada")); assertTrue(Teste.resultado(null, true).contains("não entregou"))
        assertTrue(Teste.resultado(Chegadas.Vez("n:t", "x", 0, Chegadas.APARECEU, true), true).startsWith("Funcionou")); assertTrue(Teste.resultado(Chegadas.Vez("n:t", "x", 0, Chegadas.VIDEO), true).endsWith(Chegadas.VIDEO))
    }
}
