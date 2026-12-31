package com.khauan.ilha

import android.media.session.PlaybackState
import org.junit.Assert.*
import org.junit.Test

class PlayerTest {
    private val toca = PlaybackState.STATE_PLAYING; private val pausa = PlaybackState.STATE_PAUSED
    @Test fun velocidadeZeroParaABarra() {
        val m = Faixas.relogio(30_000, 1_000, 0f, toca, Musica(), 5_000); assertFalse(m.tocando); assertEquals(30_000L, m.agora(60_000))
        assertEquals(40_000L, Faixas.relogio(30_000, 1_000, 1f, toca, m, 5_000).agora(11_000)); assertEquals(50_000L, Faixas.relogio(30_000, 1_000, 2f, toca, m, 5_000).agora(11_000))
        assertFalse(Faixas.relogio(30_000, 1_000, 1f, PlaybackState.STATE_BUFFERING, m, 5_000).tocando)
    }
    @Test fun posicaoDesconhecidaNaoVoltaAoComeco() {
        val a = Faixas.relogio(30_000, 1_000, 1f, toca, Musica(), 1_000)
        assertSame(a, Faixas.relogio(-1, 0, 1f, toca, a, 11_000)) // nada mudou: nem republica
        val p = Faixas.relogio(-1, 0, 1f, pausa, a, 11_000); assertEquals(40_000L, p.agora(99_000))
        val v = Faixas.relogio(-1, 0, 1f, toca, p, 20_000); assertEquals(45_000L, v.agora(25_000))
        assertEquals(0L, Faixas.relogio(-1, 0, 1f, toca, Musica(), 50_000).agora(99_000)) // nunca disse: não inventa
    }
    @Test fun dezSegundosNaoPassamParaAFaixaSeguinte() {
        val a = Faixas.pular(null, "um", 50_000, 200_000, 10_000, 1_000); assertEquals(60_000L, a.para)
        assertEquals("dois toques somam", 70_000L, Faixas.pular(a, "um", 50_300, 200_000, 10_000, 1_300).para); assertEquals(63_000L, Faixas.pular(a, "um", 53_000, 200_000, 10_000, 4_000).para)
        val fim = Faixas.pular(null, "um", 195_000, 200_000, 10_000, 1_000); assertEquals(200_000L, fim.para)
        assertEquals("a faixa virou entre um toque e outro", 10_200L, Faixas.pular(fim, "dois", 200, 240_000, 10_000, 1_800).para); assertEquals(0L, Faixas.pular(null, "um", 4_000, 0, -10_000, 1_000).para)
    }
    @Test fun lugaresReservadosEDezSegundos() {
        val a = Movimento.ANTERIOR; val x = Movimento.PROXIMA; val t = Movimento.TOCAR; val v = Movimento.VOLTA; val f = Movimento.AVANCA
        assertEquals(listOf(0, a, t, null, 1), Movimento.linha(true, false, 2, guarda = 2)); assertEquals(listOf(null, a, t, null, null), Movimento.linha(true, false, 0, true, 2)) // fim da fila: o lugar da próxima fica vazio
        assertEquals(listOf(0, null, t, null, 1), Movimento.linha(false, false, 2, guarda = 3)) // anúncio
        assertEquals(listOf(null, v, t, f, null), Movimento.linha(false, false, 0, true)); assertEquals(listOf(null, v, t, x, null), Movimento.linha(false, true, 0, true))
        assertEquals(listOf(0, v, t, f, null), Movimento.linha(false, false, 1, true)); assertEquals(listOf(null, 0, t, 1, null), Movimento.linha(false, false, 2, true)) // dois botões próprios vêm primeiro
        assertEquals(listOf(0, v, t, f, 1), Movimento.linha(false, false, 2, true, 3)); assertEquals(listOf(1, 0, t, x, null), Movimento.linha(false, true, 2, true))
    }
    @Test fun cargaDoFoneNaSaida() {
        fun l(id: String, nome: String, b: Int, som: Boolean = true) = Lido(id, nome, null, som, b, true)
        val w = Vinculos(); w.semear(listOf(l("A", "Galaxy Buds FE (4F2A)", 80), l("B", "Galaxy Buds FE", 75), l("C", "Galaxy Watch7", 40, false), l("D", "Caixa", -1)))
        assertEquals(75, w.carga("Galaxy Buds FE")); assertEquals(-1, w.carga("Galaxy Watch7")); assertEquals(-1, w.carga("Caixa")); assertEquals(-1, w.carga("Este celular"))
        w.caiu("B", 1_000); assertEquals(80, w.carga("Galaxy Buds FE")); w.apagou(); assertEquals(-1, w.carga("Galaxy Buds FE"))
    }
    @Test fun carregandoNaoESom() {
        assertTrue(Item("m", Tipo.MUSICA, tocando = true).soa); assertFalse(Item("m", Tipo.MUSICA, tocando = true, espera = true).soa); assertFalse(Item("m", Tipo.MUSICA).soa)
    }
}
