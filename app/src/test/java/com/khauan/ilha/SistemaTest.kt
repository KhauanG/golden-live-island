package com.khauan.ilha

import com.khauan.ilha.Porteiro.Vez
import org.junit.Assert.*
import org.junit.Test

class SistemaTest {
    private fun i(k: String, t: Tipo) = Item(k, t)
    private val msg = i("n:a", Tipo.NOTIFICACAO); private val fim = i(Relogio.FIM, Tipo.NOTIFICACAO); private val som = i("s:som", Tipo.SOM); private val foco = i("s:foco", Tipo.FOCO)
    private val sinais = listOf(Tipo.CARGA, Tipo.FRACA, Tipo.FONE, Tipo.SOM, Tipo.APARELHO, Tipo.FOCO, Tipo.REDE).map { i("s:$it", it) }
    private fun d(novo: Item, atual: Item?, ha: Long = 5_000, ocupada: Boolean = false, toca: Boolean = false) = Porteiro.decidir(novo, atual, ha, ocupada, toca)

    @Test fun sinalNuncaApagaMensagemNemAtividade() {
        for (s in sinais) { for (a in listOf(msg, i("n:v", Tipo.VIVO), i("n:p", Tipo.PROGRESSO), fim)) assertEquals("$s $a", Vez.ESPERA, d(s, a)); assertEquals(Vez.ENTRA, d(s, null)) }
        assertEquals("cadeado velho não interessa", Vez.FORA, d(i("s:cadeado", Tipo.DESBLOQUEIO), msg))
    }
    @Test fun chamadaEAlarmeSeguramTudo() {
        for (s in sinais + msg) assertEquals(Vez.ESPERA, d(s, null, toca = true)); assertEquals("fim do timer passa", Vez.ENTRA, d(fim, null, toca = true)); assertEquals(Vez.ENTRA, d(fim, msg, ocupada = true))
    }
    @Test fun cartaoAbertoSegura() {
        assertEquals(Vez.ESPERA, d(msg, null, ocupada = true)); assertEquals(Vez.ESPERA, d(som, som, ocupada = true)); assertEquals(Vez.FORA, d(i("n:v", Tipo.VIVO), null, ocupada = true))
    }
    @Test fun mensagemPassaNaFrenteDoSinal() { for (s in sinais) assertEquals(Vez.ENTRA, d(msg, s, ha = 0)); assertEquals(Vez.ENTRA, d(i("n:b", Tipo.NOTIFICACAO), msg)); assertEquals(Vez.ESPERA, d(msg, fim)) }
    @Test fun sinaisJuntosAparecemUmDepoisDoOutro() {
        assertEquals(Vez.ESPERA, d(foco, som, ha = 40)); assertEquals(Vez.ENTRA, d(foco, som, ha = 1_000)); assertEquals("repetido atualiza no lugar", Vez.ENTRA, d(som.copy(valor = 1), som, ha = 40))
        assertEquals(Vez.ENTRA, d(i("s:carga", Tipo.CARGA), i("s:fraca", Tipo.FRACA), ha = 0).also { assertEquals(Vez.ESPERA, d(som, i("s:fraca", Tipo.FRACA))) }.let { d(som, i("s:cadeado", Tipo.DESBLOQUEIO), ha = 0) })
        assertEquals("a animação do aparelho vai até o fim", Vez.ESPERA, d(foco, i("s:aparelho", Tipo.APARELHO)))
    }
    @Test fun filaCurtaESemRepetir() {
        fun e(x: Item, ate: Long = 100) = Porteiro.Espera(x, 2, ate)
        var f = emptyList<Porteiro.Espera>(); for (x in listOf(som, msg, som.copy(titulo = "Som"), i("n:b", Tipo.NOTIFICACAO))) f = Porteiro.juntar(f, e(x))
        assertEquals(listOf("s:som", "n:b"), f.map { it.i.chave }); assertEquals("Som", f[0].i.titulo)
        f = Porteiro.juntar(Porteiro.juntar(f, e(i("s:fraca", Tipo.FRACA))), e(foco)); assertEquals("cabe três: sai o sinal mais velho", listOf("n:b", "s:fraca", "s:foco"), f.map { it.i.chave })
        val (a, r) = Porteiro.proximo(f, 50); assertEquals("n:b", a?.i?.chave); assertEquals("s:fraca", Porteiro.proximo(r, 50).first?.i?.chave)
        Porteiro.proximo(f, 100).let { assertNull("tudo venceu", it.first); assertTrue(it.second.isEmpty()) }
    }
    @Test fun modoSeguroDepoisDeQuedas() {
        val m = 60_000L; val t = 1_000 * m
        assertEquals(0, Saude.pausa(emptyList(), t)); assertEquals("uma queda: só passa dos dois minutos do Android", 150_000L, Saude.pausa(listOf(t), t)); assertEquals(0, Saude.pausa(listOf(t - 3 * m), t))
        assertEquals("caiu de novo", 9 * m, Saude.pausa(listOf(t - 20 * m, t - m), t)); assertEquals(0, Saude.pausa(listOf(t - 40 * m, t - 11 * m), t))
        assertEquals("antiga demais para somar", 150_000L, Saude.pausa(listOf(t - 40 * m, t), t)); assertEquals("relógio que voltou no tempo não prende", 0, Saude.pausa(listOf(t + 90 * m), t))
        assertEquals(listOf(1L, 22L), Saude.quedas("1,x,22")); assertTrue(Saude.quedas(null).isEmpty())
    }
    @Test fun modoSeguroMantemOBasico() {
        for (t in listOf(Tipo.CHAMADA, Tipo.ALARME, Tipo.TIMER, Tipo.FRACA)) assertTrue(Saude.basico(i("x", t))); assertTrue(Saude.basico(fim))
        for (t in listOf(Tipo.NOTIFICACAO, Tipo.RECADO, Tipo.VIVO, Tipo.PROGRESSO, Tipo.MUSICA, Tipo.APARELHO, Tipo.GRAVACAO)) assertFalse(Saude.basico(i("x", t)))
    }
    @Test fun quedaNaoGuardaTexto() {
        val s = Saude.ponto(RuntimeException("Ana: senha 1234", IllegalStateException("conta 99"))); assertTrue(s, s.startsWith("IllegalStateException em SistemaTest.")); assertFalse(s.contains("Ana") || s.contains("1234") || s.contains("99,"))
    }
    @Test fun motivosDaParada() { assertEquals("Faltou memória no celular", Saude.motivo(13, "MemoryLimiter:AnonSwap")); assertEquals("O app foi atualizado ou alterado", Saude.motivo(16, "")); assertEquals("O sistema encerrou", Saude.motivo(13, "")) }
    @Test fun forcaDaLanterna() {
        assertEquals(1, Sistema.nivel(0f, 5)); assertEquals(5, Sistema.nivel(1f, 5)); assertEquals(3, Sistema.nivel(.5f, 5)); assertEquals(5, Sistema.nivel(9f, 5)); assertEquals(1, Sistema.nivel(Float.NaN, 5)); assertEquals(1, Sistema.nivel(1f, 0))
    }
    @Test fun nomesDoNaoPerturbe() { assertEquals(listOf("Desligado", "Ligado", "Silêncio", "Só alarmes"), (1..4).map(Sistema::nomeDoFiltro)) }
    @Test fun ajustesNovosIdaEVolta() {
        val p = Prefs(foco = false, roteador = false, aviao = true, gravacoes = false, alarmes = false, desconexao = false, foneFraco = false, juntarPedidos = false, anotar = true)
        assertEquals(p, Prefs.de(org.json.JSONObject(p.json().toString())))
    }
}
