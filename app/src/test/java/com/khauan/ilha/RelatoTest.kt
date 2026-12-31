package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

class RelatoTest {
    @Test fun naoLevaNadaPessoal() {
        val p = Prefs(altura = 34, favoritos = listOf("com.banco"), semAviso = setOf("com.a"), semIlha = setOf("com.b"), soVivos = setOf("com.c"), modelos = mapOf("Fone da Ana" to "TWS"), respostas = listOf("oi Ana"))
        assertEquals(listOf("altura 34"), Relato.mudados(p.json(), Prefs().json()))
    }
    @Test fun contaSemDizerOApp() {
        val l = listOf(Chegadas.Vez("a", "com.whatsapp", 1, Chegadas.APARECEU), Chegadas.Vez("b", "com.banco", 2, Chegadas.APARECEU), Chegadas.Vez("c", "com.x", 3, Chegadas.REPETIDA + ". Última mensagem desta conversa: 10:00:00, 3 na lista"))
        assertEquals(listOf("2x " + Chegadas.APARECEU, "1x " + Chegadas.REPETIDA), Relato.contas(l))
    }
    @Test fun oneUi() { assertEquals("7.1", Relato.oneUi(160100)); assertEquals("9.0", Relato.oneUi(180000)); assertEquals("", Relato.oneUi(0)) }
    @Test fun endereco() {
        val u = Relato.endereco(Relato.Tipo.PROBLEMA, "Não abriu & sumiu #1\nmais", "é 👍 ".repeat(3000), "dono/ilha")
        assertTrue(u.length <= 7500); assertTrue(u.startsWith("https://github.com/dono/ilha/issues/new?labels=bug&title=%5BProblema%5D%20N%C3%A3o%20abriu%20%26%20sumiu%20%231&body="))
        java.net.URLDecoder.decode(u, "UTF-8").let { assertFalse('\uFFFD' in it) }
    }
    @Test fun semDiagnosticoVaiSoOBasico() { val t = Relato.texto("oi", listOf("a", "b", "c", "d"), false); assertTrue("- c" in t); assertFalse("- d" in t) }
}
