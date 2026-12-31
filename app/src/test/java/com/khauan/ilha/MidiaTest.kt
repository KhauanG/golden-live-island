package com.khauan.ilha

import android.media.session.PlaybackState
import org.junit.Assert.*
import org.junit.Test

class MidiaTest {
    @Test fun encerrarNaoEPausar() {
        for (e in listOf(null, PlaybackState.STATE_NONE, PlaybackState.STATE_STOPPED)) assertTrue("$e", Faixas.fechou(e))
        for (e in listOf(PlaybackState.STATE_PAUSED, PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING)) assertFalse("$e", Faixas.fechou(e))
        val p = Pausas(); p.parou("m", 0, 60_000); p.parou("m", 10_000, 60_000); assertEquals(50_000L, p.falta(10_000)) // repetido não estica
        p.parou("m", 20_000, 5_000); assertEquals(5_000L, p.falta(20_000)); p.parou("m", 21_000, 5_000); assertEquals(listOf("m"), p.vencidas(25_000, null))
        assertTrue(p.vencidas(25_000, "m").isEmpty()) // com o cartão aberto fica
    }
    private val relogio = Lido("BB", "Galaxy Watch7", Modelo3D.WATCH7, false, -1, true); private val fone = Lido("AA", "Galaxy Buds FE", Modelo3D.BUDS_FE, true, 80, true)
    @Test fun relogioNoLimiteDoAlcanceNaoRepeteAAnimacao() {
        val v = Vinculos(); var t = 1_000_000L; var cartoes = 0
        repeat(12) { v.conectou(relogio, t); if (v.anunciar("BB", relogio.nome, t, 120_000)) cartoes++; t += 100_000; v.caiu("BB", t); v.confirmar("BB", t + 1500); t += 180_000 }
        assertEquals(4, cartoes) // 56 minutos caindo e voltando: eram 12
        t += 3_600_000; v.conectou(relogio, t); assertTrue(v.anunciar("BB", relogio.nome, t, 120_000)) // voltou para casa
        t += 60_000; v.apagou(); v.conectou(relogio, t); assertTrue(v.anunciar("BB", relogio.nome, t, 120_000)) // a pessoa desligou e ligou o Bluetooth
    }
    @Test fun foneQueOscilaNaoRepeteNemOCartaoNemASaida() {
        val v = Vinculos(); var t = 1_000_000L; var cartoes = 0; var saidas = 0
        repeat(10) { v.conectou(fone, t); if (v.anunciar("AA", fone.nome, t, 10_000)) cartoes++; t += 20_000; v.caiu("AA", t); if (v.confirmar("AA", t + 1500) != null) saidas++; t += 6_000 }
        assertEquals(1, cartoes); assertEquals(2, saidas) // eram 10 e 5
        t += 30_000; v.conectou(fone, t); assertTrue(v.anunciar("AA", fone.nome, t, 10_000)) // tirou do estojo de novo
    }
}
