package com.khauan.ilha

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.exp
import kotlin.math.sqrt

class DesenhoTest {
    @After fun limpa() = Escondidas.mostrar()

    @Test fun freioRespeitaOAjusteSemExagerar() {
        assertEquals(.8f, Movimento.freio(.2f, 60, false), .001f); assertEquals(1f, Movimento.freio(.2f, 0, false), .001f); assertEquals(1f, Movimento.freio(.2f, 100, true), .001f)
        assertTrue(Movimento.freio(.2f, 100, false) >= .6f)
    }
    @Test fun ritmoValeUmaVezSoERemoverAnimacoesManda() {
        val p = Prefs()
        for (r in Ritmo.entries) for (v in listOf(50, 100, 200)) assertEquals(0f, Movimento.escala(0f, p.copy(ritmo = r, velocidade = v)), 0f)
        assertEquals(1f, Movimento.escala(.5f, p), 0f); assertEquals(.75f, Movimento.escala(.5f, p.copy(ritmo = Ritmo.AGIL)), 0f); assertEquals(.5f, Movimento.escala(.5f, p.copy(ritmo = Ritmo.SISTEMA)), 0f)
        assertEquals(2f, Movimento.escala(.5f, p.copy(velocidade = 50)), 0f); assertEquals(.25f, Movimento.escala(.5f, p.copy(ritmo = Ritmo.SISTEMA, velocidade = 200)), 0f)
        // Na barra, a mola vista (rigidez dividida pelo quadrado da escala) fica sempre entre 900 e 3600.
        for (v in 50..200) { val e = Movimento.escala(1f, p.copy(velocidade = v)); assertTrue("$v", Movimento.rigidezBarra(v) / (e * e) in 899f..3601f) }
    }
    @Test fun dedoPuxaMenosQuantoMaisLonge() {
        var antes = 0f; for (d in 1..600) { val x = Movimento.borracha(d.toFloat(), 14f); assertTrue(x > antes && x < 14f); assertEquals(-x, Movimento.borracha(-d.toFloat(), 14f), .001f); antes = x }
        assertEquals(0f, Movimento.borracha(0f, 14f), 0f); assertTrue(Movimento.borracha(7f, 14f) < 5f && Movimento.borracha(9f, 14f) > 5f) // a prévia liga perto de 11 dp de dedo
    }
    @Test fun numeroQueDiminuiDesce() {
        assertEquals(-1, Movimento.sentido("8 min", "7 min")); assertEquals(1, Movimento.sentido("7 min", "8 min")); assertEquals(-1, Movimento.sentido("10 min", "9 min")); assertEquals(-1, Movimento.sentido("25-35 min", "20-30 min"))
        assertEquals(1, Movimento.sentido("", "8 min")); assertEquals(1, Movimento.sentido("Chegou", "Saiu")); assertEquals(-1, Movimento.sentido("9".repeat(30), "1"))
    }
    @Test fun entradaAconteceUmaVezPorNovidade() {
        assertTrue(Entradas.nova("mu|a")); assertFalse(Entradas.nova("mu|a")); assertTrue(Entradas.nova("mu|b")); assertTrue(Entradas.nova("mu2|a"))
        Entradas.esquecer("mu"); assertTrue(Entradas.nova("mu|a")); assertFalse(Entradas.nova("mu2|a"))
        for (k in 1..60) Entradas.nova("x$k|"); assertFalse(Entradas.nova("x60|")); assertFalse(Entradas.nova("x30|")); assertTrue(Entradas.nova("mu|a"))
    }
    @Test fun azulTambemSeLe() {
        fun luz(c: Int): Double { fun f(v: Int) = (v / 255.0).let { if (it <= .04045) it / 12.92 else Math.pow((it + .055) / 1.055, 2.4) }
            return .2126 * f(c shr 16 and 255) + .7152 * f(c shr 8 and 255) + .0722 * f(c and 255) }
        for (c in listOf(0xFF3636D9.toInt(), 0xFF365FD9.toInt(), 0xFFD93636.toInt(), 0xFF8036D9.toInt())) assertTrue(Integer.toHexString(c), (luz(Trilhos.legivel(c, .175)) + .05) / .05 >= 4.5)
        assertEquals(0xFF30D158.toInt(), Trilhos.legivel(0xFF30D158.toInt(), .175)) // a que já se lê não muda
    }
    /** Mola sem balanço, resolvida como a do Compose: com a velocidade segura, nunca atravessa o alvo, venha de onde vier. */
    @Test fun naBarraNuncaPassaDoAlvo() {
        for (k in listOf(900f, 1200f, 3600f)) for (de in listOf(60f, 104f, 364f)) for (alvo in listOf(60f, 90f, 122f, 200f)) for (v in listOf(-9000f, -800f, 0f, 800f, 9000f)) {
            val w = sqrt(k); val x0 = de - alvo; val b = Movimento.segura(de, alvo, v, k) + w * x0
            for (ms in 0..600 step 4) { val t = ms / 1000f; val x = (x0 + b * t) * exp(-w * t)
                assertTrue("$k $de $alvo $v $ms $x", if (x0 >= 0) x >= -.01f && x <= x0 + .01f else x <= .01f && x >= x0 - .01f) }
        }
    }
    @Test fun cantoVaiDaPilulaAoCartaoSemDegrau() {
        assertEquals(16f, Movimento.canto(32f, 32f, 44f), .001f); assertEquals(44f, Movimento.canto(160f, 32f, 44f), .001f); assertEquals(29f, Movimento.canto(58f, 58f, 12f), .001f)
        assertEquals(24f, Movimento.canto(48f, 48f, 12f), .001f); assertEquals(12f, Movimento.canto(160f, 48f, 12f), .001f)
        for (r in listOf(12f, 24f, 44f, 56f)) for (h in 1..200) { val a = Movimento.canto(h.toFloat(), 40f, r); val b = Movimento.canto(h + 1f, 40f, r); assertTrue(a <= h / 2f + .001f); assertTrue(kotlin.math.abs(a - b) <= .51f) }
    }
    @Test fun petelecoCurtoContaEToqueTremidoNao() {
        assertTrue(Movimento.passou(23f, 0f)); assertTrue(Movimento.passou(-9f, -700f)); assertFalse(Movimento.passou(9f, -700f)); assertFalse(Movimento.passou(4f, 900f)); assertFalse(Movimento.passou(15f, 100f))
    }
    @Test fun larguraAcompanhaOTexto() {
        val p = Prefs(); fun l(s: String) = lado(Item("x", Tipo.VIVO, curto = s), p)
        assertTrue(l("7 min") < l("25-35 min")); assertTrue(l("7 min") in 28f..50f); assertTrue(l("m".repeat(80)) <= 72f)
        assertTrue(lado(Item("n", Tipo.NOTIFICACAO, "Oi", "Ok"), p) < lado(Item("n", Tipo.NOTIFICACAO, "Mariana Alves", "Você chega que horas?"), p))
        assertEquals(lado(Item("t", Tipo.TIMER, base = 1, total = 60_000), p), lado(Item("t", Tipo.TIMER, base = 9, total = 3_600_000), p), 0f)
    }
    @Test fun linhaDoPlayer() {
        val a = Movimento.ANTERIOR; val x = Movimento.PROXIMA; val t = Movimento.TOCAR
        assertEquals(listOf(null, a, t, x, null), Movimento.linha(true, true, 0)); assertEquals(listOf(0, a, t, x, 1), Movimento.linha(true, true, 4)); assertEquals(listOf(0, a, t, x, null), Movimento.linha(true, true, 1))
        assertEquals(listOf(null, 0, t, 1, null), Movimento.linha(false, false, 2)); assertEquals(listOf(1, 0, t, x, null), Movimento.linha(false, true, 2)); assertEquals(listOf(null, null, t, null, null), Movimento.linha(false, false, 0))
    }
    @Test fun papelDosBotoes() {
        fun p(vararg s: String) = s.map(Papel::de).toSet()
        assertEquals(setOf(Papel.SONECA), p("Soneca", "Adiar", "Snooze")); assertEquals(setOf(Papel.PARAR), p("Parar", "Dispensar", "Desativar", "Stop", "Desligar", "Encerrar"))
        assertEquals(setOf(Papel.MUDO), p("Mudo", "Silenciar", "Mute", "Desativar microfone")); assertEquals(setOf(Papel.SOM), p("Ativar som", "Unmute", "Desativar mudo", "Reativar o som"))
        assertEquals(setOf(Papel.ALTO), p("Viva-voz", "Viva voz", "Alto-falante", "Speaker")); assertEquals(setOf(Papel.OUTRO), p("Suspender", "Responder com mensagem", ""))
    }
    @Test fun semNovidade() {
        val i = Item("e", Tipo.VIVO, assunto = Assunto.ENTREGA); val m = 60_000L
        assertNull(Movimento.parada(i, 5 * m)); assertEquals("Sem novidade há 25 min", Movimento.parada(i, 25 * m)); assertEquals("Sem novidade há 1h05", Movimento.parada(i, 65 * m))
        assertNull(Movimento.parada(i.copy(concluido = true), 90 * m)); assertNull(Movimento.parada(i.copy(assunto = Assunto.ENCOMENDA), 90 * m)); assertNull(Movimento.parada(Item("m", Tipo.MUSICA), 90 * m))
    }
    @Test fun escondidaVoltaSozinhaComNovidade() {
        fun fora(i: Item) = Escondidas.fora(i, Escondidas.marcas.value)
        val e = Item("e", Tipo.VIVO, "Preparando", assunto = Assunto.ENTREGA, etapa = 1, etapas = 4)
        assertFalse(fora(e)); Escondidas.esconder(e); assertTrue(fora(e)); assertTrue(fora(e.copy(curto = "7 min"))); assertFalse(fora(e.copy(etapa = 2))); assertFalse(fora(e.copy(concluido = true)))
        val r = Item("r", Tipo.RECADO, "Ana", "oi"); Escondidas.esconder(r); assertTrue(fora(r)); assertFalse(fora(r.copy(texto = "cadê você?")))
        val m = Item("m", Tipo.MUSICA, "Uma"); Escondidas.esconder(m); assertTrue(fora(m.copy(titulo = "Outra"))); Escondidas.esquecer("m"); assertFalse(fora(m)); assertTrue(fora(r))
        val c = Item("c", Tipo.CHAMADA, chamando = true); Escondidas.esconder(c); assertFalse(fora(c)); Escondidas.esconder(c.copy(chamando = false)); assertTrue(fora(c.copy(chamando = false))); assertFalse(fora(c))
        Escondidas.mostrar(); assertFalse(fora(r)); assertFalse(fora(e))
    }
}
