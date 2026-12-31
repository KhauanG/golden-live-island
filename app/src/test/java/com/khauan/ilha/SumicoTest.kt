package com.khauan.ilha

import com.khauan.ilha.Barra.Capa
import org.junit.Assert.*
import org.junit.Test

/** O que o Android responde num instante. A lista só avisa quando ela mesma muda; os insets mudam calados. */
private data class Cena(val barra: Boolean, val lista: Boolean?, val capa: Capa = Capa.NADA, val video: Boolean? = false, val trava: Boolean = false)

/** Imita o serviço no relógio: lê quando a lista muda, 4 s depois, na ronda e quando a regra pede; para voltar confere de novo 120 ms depois. */
private class Servico(private val cenas: List<Pair<Long, Cena>>, var cheia: Boolean = false, private val sumir: Boolean = true, private val videos: Boolean = true) {
    val s = Sumico(); val mapa = ArrayList<Pair<Long, Boolean>>(); var leituras = 0
    private fun em(t: Long) = cenas.last { it.first <= t }.second
    private fun le(t: Long): Boolean? { leituras++; val c = em(t); return s.avaliar(t, cheia, c.barra, sumir, videos, c.trava, { c.lista }, { c.capa }, { c.video }) }
    fun roda(ate: Long): Servico {
        val fila = java.util.TreeSet<Long>(); cenas.forEachIndexed { i, (t, c) -> if (i == 0 || c.lista != cenas[i - 1].second.lista || c.capa != cenas[i - 1].second.capa || c.video != cenas[i - 1].second.video) { fila += t; fila += t + 4000 } }
        var pede = -1L; var ronda = 20_000L
        while (true) {
            val t = listOfNotNull(fila.firstOrNull(), pede.takeIf { it >= 0 }).minOrNull() ?: break
            if (t > ate) break; fila.remove(t); if (pede == t) pede = -1
            var r = le(t); var quando = t
            if (r == false && cheia) { quando = t + 120; if (le(quando) != false) r = null }
            pede = if (s.espera > 0) quando + s.espera + 50 else -1
            if (r != null && r != cheia) { cheia = r; mapa += quando to r; if (r) { ronda = 20_000; fila += quando + ronda } }
            else if (cheia && fila.none { it > t + 4000 }) { ronda = minOf(ronda * 2, 60_000); fila += t + ronda }
        }
        assertTrue("leituras demais: $leituras em $ate ms", leituras < 25 + ate / 2000); return this
    }
}

class SumicoTest {
    private val normal = Cena(true, true); private val jogo = Cena(false, false); private val puxada = Cena(false, true)
    private fun roda(ate: Long, vararg c: Pair<Long, Cena>, cheia: Boolean = false) = Servico(c.toList(), cheia).roda(ate).mapa
    /** Some assim que a barra sai da lista, no fim da animação dela, e volta em menos de um quarto de segundo. */
    @Test fun entraESai() = assertEquals(listOf(1340L to true, 9120L to false), roda(30_000, 0L to normal, 1000L to puxada, 1340L to jogo, 9000L to normal))
    @Test fun barraPuxadaNaoTrazAIlha() = assertEquals(emptyList<Any>(), roda(60_000, 0L to jogo, 5000L to puxada, 8500L to jogo, 9000L to puxada, 15_000L to jogo, cheia = true))
    /** Com a barra puxada o app sai da tela cheia: nenhuma janela muda. */
    @Test fun saiComABarraPuxada() = assertEquals(listOf(9120L to false), roda(60_000, 0L to jogo, 5000L to puxada, 7000L to normal, cheia = true))
    @Test fun cortinaPorMuitoTempo() = assertEquals(emptyList<Any>(), roda(200_000, 0L to jogo, 5000L to Cena(true, null, Capa.CORTINA_EM_USO, null), 150_000L to puxada, 150_340L to jogo, cheia = true))
    @Test fun cortinaEAbreOutroApp() = assertEquals(listOf(9120L to false), roda(60_000, 0L to jogo, 5000L to Cena(true, null, Capa.CORTINA_EM_USO, null), 9000L to normal, cheia = true))
    /** O Android força a barra enquanto o aviso flutuante está na tela, mesmo sobre tela cheia. */
    @Test fun avisoFlutuanteSobreTelaCheia() { for (l in listOf(true, null)) assertEquals(emptyList<Any>(), roda(60_000, 0L to jogo, 5000L to Cena(true, l, Capa.AVISO), 10_400L to puxada, 10_740L to jogo, cheia = true)) }
    @Test fun avisoFlutuanteNoUsoNormal() { for (l in listOf(true, null)) for (b in listOf(true, false)) assertEquals("lista=$l barra=$b", emptyList<Any>(), roda(60_000, 0L to normal, 5000L to Cena(b, l, Capa.AVISO), 25_000L to normal)) }
    /** Uma janela do sistema que nunca sai do topo não prende a ilha. */
    @Test fun camadaQueNuncaFecha() { val m = roda(600_000, 0L to jogo, 5000L to Cena(true, true, Capa.CORTINA), cheia = true); assertEquals(1, m.size); assertTrue("$m", m[0].first in 13_000..13_300 && !m[0].second) }
    @Test fun appDeVideo() { val v = Cena(true, true, video = true)
        assertEquals("aviso e camada por cima não mudam nada", listOf(1000L to true, 90_120L to false), roda(200_000, 0L to normal, 1000L to v, 5000L to v.copy(capa = Capa.AVISO), 40_000L to v, 90_000L to normal)) }
    /** App que não responde: escondida por palpite, só até o limite. */
    @Test fun appCalado() { val m = roda(60_000, 0L to Cena(true, true, video = null), cheia = true); assertEquals(1, m.size); assertTrue("$m", m[0].first <= 8300); assertEquals(emptyList<Any>(), roda(60_000, 0L to Cena(true, true, video = null))) }
    @Test fun dividiuTelaOuJanelaPopUp() = assertEquals(listOf(5120L to false, 20_340L to true), roda(60_000, 0L to jogo, 5000L to normal, 20_000L to puxada, 20_340L to jogo, cheia = true))
    @Test fun bloqueio() {
        val tranca = Cena(false, null, Capa.CORTINA, trava = true)
        for (b in listOf(true, false)) for (c in listOf(Capa.CORTINA, Capa.CORTINA_EM_USO)) assertEquals(emptyList<Any>(), roda(60_000, 0L to tranca.copy(barra = b, capa = c)))
        assertEquals("câmera por cima do bloqueio e volta", listOf(2000L to true, 9120L to false), roda(60_000, 0L to tranca, 2000L to jogo.copy(trava = true), 9000L to tranca))
        assertEquals("chamada com a barra à vista", emptyList<Any>(), roda(60_000, 0L to tranca, 2000L to normal.copy(trava = true)))
    }
    /** Desbloqueou de volta no jogo, ou em outro app: a cortina do bloqueio ainda está saindo. */
    @Test fun desbloqueio() { val saindo = Cena(true, null, Capa.CORTINA_EM_USO, null)
        assertEquals(emptyList<Any>(), roda(60_000, 0L to saindo, 500L to jogo, cheia = true)); assertEquals(listOf(620L to false), roda(60_000, 0L to saindo, 500L to normal, cheia = true)) }

    /** Pior caso: o aparelho responde sempre a mesma coisa. Nunca esconde onde a barra está à vista por mais que o limite. */
    @Test fun respostaSempreErrada() {
        fun mente(b: Boolean, c: Cena) = c.copy(barra = b)
        val avisos = (0..9L).flatMap { listOf(100_000 + it * 9000 to Cena(false, null, Capa.AVISO), 105_000 + it * 9000 to mente(false, normal)) }
        val m = roda(300_000, *(listOf(0L to mente(false, normal), 10_000L to jogo, 70_000L to mente(false, normal)) + avisos).toTypedArray())
        assertEquals("$m", listOf(true, false), m.map { it.second }); assertTrue("$m", m[1].first in 78_000..78_300)
        assertEquals("sempre à vista: nunca some", emptyList<Any>(), roda(300_000, 0L to normal, 10_000L to mente(true, jogo), 70_000L to normal))
    }
    /** Mil sequências quaisquer: com a barra à vista e nada por cima, a ilha volta; ao entrar em tela cheia (a barra sai da lista no fim da animação), some. */
    @Test fun qualquerSequencia() { val r = java.util.Random(7)
        val todas = listOf(normal, jogo, puxada, Cena(true, null, Capa.CORTINA_EM_USO, null), Cena(true, true, Capa.AVISO), Cena(true, null, Capa.AVISO), Cena(false, null, Capa.AVISO), Cena(true, true, video = true), Cena(true, true, video = null), Cena(true, true, Capa.CORTINA), Cena(true, false))
        repeat(1000) { k -> var t = 0L; val c = ArrayList<Pair<Long, Cena>>(); repeat(12) { c += t to todas[r.nextInt(todas.size)]; t += 200 + r.nextInt(12_000) }
            for (fim in listOf(normal to false, jogo to true)) { val s = Servico(c + (if (fim.second) listOf(t to puxada, t + 340 to jogo) else listOf(t to normal)), r.nextBoolean()).roda(t + 4_500); assertEquals("$k ${fim.second} ${c.takeLast(3)} ${s.mapa}", fim.second, s.cheia) } }
    }
    @Test fun capas() {
        fun c(vararg j: Pair<Triple<Int, Int, Int>, Boolean>) = Barra.capa(j.toList(), 1080, 2340, 95)
        val barra = Triple(0, 1080, 79) to false
        assertEquals(Capa.NADA, c()); assertEquals(Capa.NADA, c(barra)); assertEquals(Capa.AVISO, c(Triple(0, 1024, 420) to false, barra)); assertEquals(Capa.CORTINA, c(Triple(90, 1080, 2250) to false, barra)); assertEquals(Capa.CORTINA_EM_USO, c(Triple(0, 1080, 2340) to true))
        assertEquals("alça do painel lateral e botões de navegação", Capa.NADA, c(Triple(600, 40, 400) to false, Triple(2200, 1080, 140) to false, barra))
    }
}
