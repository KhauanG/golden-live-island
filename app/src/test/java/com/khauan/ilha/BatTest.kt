package com.khauan.ilha
import org.junit.Test
/** Copia barraAvisou + medirAteAssentar (sem mudança de largura), leitura de 10 ms. */
class BatTest {
    private fun roda(periodo: Long, total: Long): List<Long> {
        val f = Freio(); var lida = 0L; val l = ArrayList<Long>(); var assentar = -1L; var lendoAte = -1L; var pendente = false; var t = 20_000L; val fim = t + total; var prox = t
        var surdaAte = -1L; var surdez = 0
        fun mede() { if (t < lendoAte) { pendente = true; return }; val x = t + f.falta(t, lida); l += x - 20_000; lida = x + 10; lendoAte = x + 10; f.leu(false) }
        while (t < fim) {
            if (pendente && t >= lendoAte) { pendente = false; mede() }
            if (t == prox) { prox += periodo; if (t >= surdaAte) { mede(); assentar = t + 450; if (f.cansado && f.inutil(t)) { surdaAte = t + 4000; surdez++ } } }
            if (t == assentar) { assentar = -1; mede() }
            t++
        }
        println("RES periodo=$periodo ms leituras=${l.size} por minuto=${l.count { it >= total - 60_000 }} surdez=$surdez"); return l
    }
    @Test fun a() { for (p in listOf(100L, 500L, 1000L, 3000L, 5000L, 60_000L)) roda(p, 600_000) }
    @Test fun pilula() {
        val a = Item("n:1", Tipo.VIVO, "Corrida", "3,20 km", "com.strava", curto = "3,20 km", base = 0)
        println("RES treino igual=" + Regras.mesmaPilula(mapOf("n:1" to a), mapOf("n:1" to a.copy(curto = "3,21 km"))) + " campos novos igual=" +
            Regras.mesmaPilula(mapOf("n:1" to a), mapOf("n:1" to a.copy(medidas = listOf(Medida("a", "b")), trechos = listOf(Trecho(0f, 1f)), pontos = listOf(Trecho(0f, 0f)), publico = "x", chegada = "z"))) +
            " base 3ms igual=" + Regras.mesmaPilula(mapOf("n:1" to a.copy(base = 1000)), mapOf("n:1" to a.copy(base = 1003))))
        println("RES assunto treino=" + Vivos.assunto("com.strava", "workout", Tipo.VIVO, "Corrida 3,20 km") + " frase=" + Vivos.frase(a.copy(titulo = "3,20 km · 12:34")) + "|" + Vivos.frase(a.copy(titulo = "3,21 km · 12:35")))
    }
}
