package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

/** Imita o serviço: lê quando a barra avisa e quando o medidor pede, e anota cada mudança da pílula. */
private class Ensaio(val m: Medidor = Medidor(), var e: Float = 0f, var d: Float = 0f, val trava: Boolean = false, var primeira: Boolean = false) {
    val passos = ArrayList<Triple<Long, Float, Float>>(); var leituras = 0; var maisEsq = 1000f
    fun roda(de: Long, ate: Long, avisos: List<Long>, barra: (Long) -> Lida) {
        val fila = java.util.TreeSet(avisos.flatMap { listOf(it, it + 450) }); var ultima = -100L; var volta = -1L
        while (true) {
            val aviso = fila.pollFirst(); val t = maxOf(listOfNotNull(aviso, volta.takeIf { it >= 0 }).minOrNull() ?: break, ultima + 30)
            if (aviso != null && volta in 0 until aviso) fila += aviso
            if (t > ate) break
            val r = m.avaliar(barra(t), e, d, t, primeira, trava); leituras++; ultima = t; if (r.valeu) primeira = false
            if (r.esq != e || r.dir != d) { e = r.esq; d = r.dir; passos += Triple(t, e, d) }
            maisEsq = minOf(maisEsq, e); volta = if (r.espera > 0) t + r.espera else -1L
        }
        assertTrue("leituras demais: $leituras", leituras < 200); assertTrue(de <= ate)
    }
}

class BarraTest {
    private val cheia = Lida(120f, 290f); private val folgada = Lida(60f, 290f)
    @Test fun encolheNaPrimeiraLeitura() {
        val s = Ensaio(e = 60f, d = 300f); s.roda(0, 2000, listOf(100)) { Lida(90f, 280f) }
        assertEquals(listOf(Triple(100L, 90f, 280f)), s.passos)
    }
    @Test fun cresceEntre350E600() {
        val s = Ensaio(e = 120f, d = 290f); s.roda(0, 3000, listOf(100)) { folgada }
        assertEquals(1, s.passos.size); assertTrue("${s.passos}", s.passos[0].first - 100 in 350..600); assertEquals(60f, s.e, 0f)
    }
    @Test fun ladoVazioEsperaMaisDeUmSegundo() {
        val vazia = Lida(0f, 290f, vazioE = true)
        val s = Ensaio(e = 120f, d = 290f); s.roda(0, 5000, listOf(100)) { vazia }
        assertEquals(1, s.passos.size); assertTrue("${s.passos}", s.passos[0].first - 100 in 1200..1500)
        // Some por meio segundo numa troca de tela: a pílula nem se mexe.
        val c = Ensaio(e = 120f, d = 290f); c.roda(0, 5000, listOf(100, 600)) { if (it in 100 until 600) vazia else cheia }; assertTrue(c.passos.isEmpty())
    }
    /** Ícones entrando um atrás do outro: cada leitura só aperta, e no fim o tamanho é o certo. */
    @Test fun rajada() {
        val s = Ensaio(e = 60f, d = 300f); val l = (0..9L).map { it * 100 }
        s.roda(0, 4000, l) { t -> Lida(60f + minOf(t / 100, 9) * 5, 300f - minOf(t / 100, 9) * 3) }
        assertEquals(105f, s.e, 0f); assertEquals(273f, s.d, 0f); assertEquals(s.passos.map { it.second }.sorted(), s.passos.map { it.second }); assertTrue("${s.leituras}", s.leituras <= 25)
    }
    /** O relógio some por 5 s embaixo do aviso flutuante e depois volta: a pílula não pode ir para o lugar dele. */
    @Test fun avisoFlutuanteDeCincoSegundos() {
        val barra = { t: Long -> if (t in 200 until 5200) Lida(0f, 290f, vazioE = true, coberta = true) else cheia }
        val s = Ensaio(e = 120f, d = 290f); s.roda(0, 9000, listOf(200, 5200), barra); assertTrue("${s.passos}", s.passos.isEmpty())
        // Sem janela visível para a acessibilidade, vale o aviso de que chegou uma notificação importante.
        val c = Ensaio(e = 120f, d = 290f); c.m.segurar(100, 5500); c.roda(0, 9000, listOf(200, 5200)) { barra(it).copy(coberta = false) }; assertTrue("${c.passos}", c.passos.isEmpty())
        // Enquanto segura, encolher continua na hora.
        val f = Ensaio(e = 120f, d = 290f); f.m.segurar(0, 5500); f.roda(0, 1000, listOf(100)) { Lida(140f, 290f) }; assertEquals(140f, f.passos.single().second, 0f)
    }
    @Test fun janelaEsquecidaNoTopoNaoPrendeAIlha() {
        val s = Ensaio(e = 120f, d = 290f); s.roda(0, 20_000, listOf(100)) { folgada.copy(coberta = true) }
        assertEquals(60f, s.e, 0f); assertTrue("${s.passos}", s.passos.single().first in 10_000..11_500); assertTrue("${s.leituras}", s.leituras <= 8)
    }
    @Test fun carregadorNaoFazCrescer() {
        val s = Ensaio(e = 120f, d = 290f); s.m.segurar(0, 4300); s.roda(0, 9000, listOf(100, 600, 2300)) { if (it in 100 until 2300) Lida(120f, 384f, vazioD = true) else cheia }; assertTrue("${s.passos}", s.passos.isEmpty())
        // O ícone saiu mesmo: cresce assim que a espera acaba, sem precisar de outro aviso.
        val c = Ensaio(e = 120f, d = 290f); c.m.segurar(0, 4300); c.roda(0, 9000, listOf(100)) { folgada }; assertTrue("${c.passos}", c.passos.single().first in 4300..5000)
    }
    /** Uma contagem que muda de largura a cada segundo: a pílula acompanha pouco e nunca fica por cima do número. */
    @Test fun numeroOscilando() {
        val s = Ensaio(e = 90f, d = 290f); s.roda(0, 60_000, (0..59L).map { it * 1000 }) { Lida(if (it / 1000 % 2 == 0L) 90f else 80f, 290f) }
        assertTrue("${s.passos.size}", s.passos.size <= 8); assertTrue("para de insistir", s.passos.none { it.first > 10_000 })
        val p = Ensaio(e = 90f, d = 290f); p.roda(0, 30_000, (0..29L).map { it * 1000 }) { Lida(if (it / 1000 % 2 == 0L) 90f else 87f, 290f) }; assertTrue(p.passos.isEmpty())
    }
    @Test fun bloqueadoSoApertaDepoisDaPrimeira() {
        val s = Ensaio(e = 192f, d = 192f, trava = true, primeira = true); s.roda(0, 3000, listOf(0, 1000, 2000)) { t -> if (t < 1000) Lida(120f, 297f) else if (t < 2000) Lida(40f, 384f, vazioD = true) else Lida(150f, 297f) }
        assertEquals(listOf(120f, 150f), s.passos.map { it.second }); assertTrue("${s.passos}", s.passos[0].first in 100..200); assertEquals(297f, s.d, 0f)
    }
    @Test fun primeiraMedidaIncompletaPedeDuasIguais() {
        val m = Medidor(); assertFalse(m.avaliar(Lida(0f, 290f, vazioE = true), 0f, 0f, 0, true, false).valeu); assertFalse(m.avaliar(Lida(118f, 290f, vazioD = true), 0f, 0f, 120, true, false).valeu)
        m.avaliar(Lida(120f, 289f, vazioD = true), 0f, 0f, 240, true, false).let { assertTrue(it.valeu); assertEquals(120f, it.esq, 0f); assertEquals(289f, it.dir, 0f) }
        assertTrue(Medidor().avaliar(cheia, 0f, 0f, 0, true, false).valeu)
    }
    @Test fun freioSoParaOQueNaoPara() {
        val f = Freio(); assertEquals(0, f.falta(1000, 900)); assertEquals(20, f.falta(1000, 990)); repeat(16) { f.leu(false) }
        assertEquals(1400, f.falta(1000, 900)); f.soltar(); assertEquals(0, f.falta(1000, 900)); repeat(16) { f.leu(false) }; assertEquals("parou por 10 s", 0, f.falta(20_000, 900)); assertFalse(f.cansado)
        repeat(40) { assertFalse(f.inutil(30_000)) }; assertTrue(f.inutil(30_001)); repeat(39) { assertFalse(f.inutil(30_002)) }; assertFalse(f.inutil(40_000))
    }
    @Test fun telaCheia() {
        fun t(barra: Boolean, sumir: Boolean = true, videos: Boolean = true, trava: Boolean = false, ja: Boolean = false, capa: Barra.Capa = Barra.Capa.NADA, video: Boolean? = false, lista: Boolean? = false) = Sumico().avaliar(0, ja, barra, sumir, videos, trava, { lista }, { capa }, { video })
        assertEquals(true, t(false)); assertEquals(false, t(true)); assertEquals(true, t(true, video = true)); assertNull("o app ainda não disse quem é", t(true, video = null))
        assertNull("cortina sobre o jogo", t(true, ja = true, capa = Barra.Capa.CORTINA_EM_USO)); assertEquals("cortina no uso normal", false, t(true, capa = Barra.Capa.CORTINA_EM_USO))
        assertEquals(false, t(false, sumir = false)); assertEquals(false, t(true, videos = false, video = true)); assertEquals(false, t(false, trava = true, capa = Barra.Capa.CORTINA)); assertEquals("câmera por cima do bloqueio", true, t(false, trava = true))
        // Para sumir, os dois jeitos têm de concordar.
        assertEquals(false, t(false, lista = true)); assertEquals(false, t(false, lista = null))
        // A barra escondida decide sem perguntar que app é.
        assertEquals(true, Sumico().avaliar(0, false, false, true, true, false, { false }, { fail(); Barra.Capa.NADA }, { fail(); false }))
    }
    @Test fun cobreENomes() {
        assertTrue(Barra.cobre(90, 1000, 300, 1080, 100)); assertTrue(Barra.cobre(0, 1080, 2340, 1080, 100)); assertFalse("barra", Barra.cobre(0, 1080, 94, 1080, 100)); assertFalse("ficha", Barra.cobre(0, 300, 200, 1080, 100)); assertFalse("navegação", Barra.cobre(2200, 1080, 140, 1080, 100))
        assertEquals("system_icons", Barra.nomeTecnico("com.android.systemui:id/system_icons")); assertEquals("", Barra.nomeTecnico("0|com.app|12|Maria|10")); assertEquals("", Barra.nomeTecnico(null))
        assertEquals("ImageView#clock 17-51  View 60-70 oculto", Barra.texto(listOf(Barra.Peca("ImageView", 17, 51, id = "clock"), Barra.Peca("View", 60, 70, true))))
    }

    /** Uma observação interrompida pela tela cheia não pode valer minutos depois. */
    @Test fun audCandidatoVelho() {
        val m = Medidor(); val falta = Lida(0f, 290f, vazioE = true)
        assertEquals(120f, m.avaliar(falta, 120f, 290f, 0, false, false).esq, 0f)
        val r = m.avaliar(falta, 120f, 290f, 600_000, false, false); assertEquals("cresceu com uma leitura", 120f, r.esq, 0f)
    }
    @Test fun audCobertaVelha() {
        val m = Medidor(); val c = Lida(0f, 290f, vazioE = true, coberta = true)
        m.avaliar(c, 120f, 290f, 0, false, false)
        var e = 120f; for (t in longArrayOf(600_000, 600_700, 601_300, 601_900)) e = m.avaliar(c, e, 290f, t, false, false).esq
        assertEquals("cresceu coberta", 120f, e, 0f)
    }
}
