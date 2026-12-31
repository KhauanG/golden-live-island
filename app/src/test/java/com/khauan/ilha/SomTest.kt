package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

class SomTest {
    @Test fun audDuracao() { val a = Ficha("9","Ao vivo","R","",600_000); assertEquals("9", Faixas.faixa(a,"9",a.copy(duracao=610_000),500_000)); assertNotEquals("9", Faixas.faixa(a,"9",a.copy(duracao=300_000),0)) }
    @Test fun audAssume() { val a = Item("a",Tipo.MUSICA,tocando=false,vez=1); val b = Item("b",Tipo.MUSICA,tocando=true,vez=2); assertEquals("a", Regras.arranjar(listOf(a,b),"a").principal?.chave); assertTrue(Regras.assume(b,a)); assertFalse(Regras.assume(b,a.copy(tocando=true))); assertFalse(Regras.assume(a,b)) }
    @Test fun trocarDeFaixaNaoEPausa() {
        for (e in listOf(3, 4, 5, 6, 8, 9, 10, 11)) assertTrue("$e", Faixas.toca(e))
        for (e in listOf(null, 0, 1, 2, 7)) assertFalse("$e", Faixas.toca(e))
        assertEquals(listOf(3, 4, 5), (0..11).filter { Faixas.anda(it) })
    }
    @Test fun posicaoCerta() {
        val m = Musica(10_000, 60_000, em = 1_000, tocando = true)
        assertEquals(10_000L, m.copy(em = 0).agora(9_000_000)) // sem hora do aviso, não conta desde que o celular ligou
        assertEquals(10_000L, m.copy(vel = 0f).agora(5_000)); assertEquals(6_000L, m.copy(vel = -1f).agora(5_000)); assertEquals(0L, m.copy(vel = -8f).agora(50_000))
    }
    @Test fun faixaNovaESoFaixaNova() {
        val a = Ficha("", "Verão", "Aurora", "Praia", 200_000); val k = Faixas.faixa(null, "", a, 0)
        fun f(b: Ficha, pos: Long = 50_000, de: Ficha = a, ch: String = k) = Faixas.faixa(de, ch, b, pos)
        assertEquals(k, f(a)); assertEquals(k, f(a.copy(id = "7"))) // o número veio depois
        assertEquals(k, f(a.copy(titulo = "uma linha da letra"))) // letra no título
        assertNotEquals(k, f(a.copy(titulo = "Inverno"), 100)); assertNotEquals(k, f(a.copy(titulo = "Inverno", duracao = 180_000))); assertNotEquals(k, f(a.copy(artista = "Outra")))
        val semDados = Ficha(titulo = "Verão"); assertEquals("Verão||", f(a, 0, semDados, "Verão||")) // artista e duração chegam depois
        val r = Ficha("radio", "Fulano - Uma"); assertEquals("radio", f(r.copy(titulo = "Fulano - Duas"), 0, r, "radio"))
        // Player que usa o mesmo número para tudo.
        val u = Ficha("1", "A", "X", "", 100_000); val n = f(u.copy(titulo = "B", duracao = 150_000), 0, u, "1"); assertNotEquals("1", n)
        assertNotEquals(n, f(u, 0, u.copy(titulo = "B", duracao = 150_000), n))
    }
    @Test fun prazoDaPausaNaoCorreEmLigacao() {
        val p = Pausas(); assertTrue(p.vazia); assertNull(p.falta(0))
        p.parou("m", 0, 60_000); p.parou("m", 30_000, 60_000); assertEquals(30_000L, p.falta(30_000)) // avisos repetidos não esticam
        p.ligacao(true, 40_000, 60_000); assertNull(p.falta(500_000)); assertTrue(p.vencidas(500_000, null).isEmpty())
        p.ligacao(false, 600_000, 60_000); assertTrue(p.vencidas(659_999, null).isEmpty()); assertEquals(listOf("m"), p.vencidas(660_000, null))
        assertTrue(p.vencidas(660_000, "m").isEmpty()); assertEquals(5_000L, p.falta(660_000)) // na mão de quem usa
        p.sai("m"); assertTrue(p.vazia)
    }
    @Test fun nomeDaSaida() {
        assertEquals("Este celular", Rotas.nome(null, null, "SM-S931B")); assertEquals("Este celular", Rotas.nome(2, "SM-S931B", "SM-S931B"))
        assertEquals("Fone com fio", Rotas.nome(3, "x", "")); assertEquals("Galaxy Buds FE", Rotas.nome(8, "Galaxy Buds FE (4F2A)", "S")); assertEquals("Fone", Rotas.nome(8, "S", "S"))
        assertEquals("TV", Rotas.nome(9, "", "S")); assertEquals("Outro aparelho", Rotas.nome(25, "S", "S"))
    }
    @Test fun padraoDaPausaSoParaQuemNaoEscolheu() {
        assertEquals(60, Prefs.de(org.json.JSONObject()).pausaSome); assertEquals(15, Prefs.de(org.json.JSONObject().put("pausaSome", 15)).pausaSome)
    }
    @Test fun entreDoisPlayersOMaisRecente() {
        fun m(k: String, vez: Long, t: Boolean = true) = Item(k, Tipo.MUSICA, tocando = t, vez = vez)
        assertEquals(listOf("z", "a", "b"), Regras.emOrdem(listOf(m("a", 1), m("z", 9), m("b", 20, false))).map { it.chave })
    }

    // ---- Bluetooth ----
    private val fone = Lido("AA", "Galaxy Buds FE", Modelo3D.BUDS_FE, true, 80, true); private val relogio = Lido("BB", "Galaxy Watch7", Modelo3D.WATCH7, false, -1, true)
    private val t0 = 1_000_000L
    @Test fun oQueJaEstavaLigadoNaoAbreCartao() {
        val v = Vinculos(); v.semear(listOf(fone, relogio)); assertFalse(v.anunciar("AA", fone.nome, t0, 0)); assertFalse(v.anunciar("BB", relogio.nome, t0, 120_000))
        assertEquals(listOf("Galaxy Buds FE · conectado · 80%", "Galaxy Watch7 · conectado"), v.resumo())
        v.bateria("AA", 70); v.semear(listOf(fone)); assertEquals(70, v["AA"]!!.bateria) // o aviso vale mais que a leitura
    }
    @Test fun umCartaoPorConexao() {
        val v = Vinculos(); v.conectou(fone); assertTrue(v.anunciar("AA", fone.nome, t0, 0)) // A2DP
        assertFalse(v.anunciar("AA", fone.nome, t0 + 900, 0)); assertFalse(v.anunciar("AA", fone.nome, t0 + 3_600_000, 0)) // rota de áudio, e o áudio voltando de outra saída
        val w = Vinculos(); w.conectou(fone); w.conectou(fone.copy(id = "AB")); assertTrue(w.anunciar("AA", fone.nome, t0, 0)); assertFalse(w.anunciar("AB", fone.nome, t0 + 500, 0)) // dois lados LE
    }
    @Test fun desconexaoConfirmadaUmaVez() {
        val v = Vinculos(); v.semear(listOf(fone)); assertTrue(v.caiu("AA", t0)); assertFalse(v.caiu("AA", t0 + 10)) // segundo transporte
        assertEquals("AA", v.confirmar("AA", t0 + 1500)?.id); assertNull(v.confirmar("AA", t0 + 1600)); assertEquals(80, v["AA"]!!.bateria)
        assertFalse(v.caiu("ZZ", t0)); assertNull(v.confirmar("ZZ", t0))
        v.conectou(fone); assertTrue(v.anunciar("AA", fone.nome, t0 + 60_000, 0)) // conexão nova, cartão novo
    }
    @Test fun oscilarNaoAvisaNada() {
        val v = Vinculos(); v.conectou(relogio); assertTrue(v.anunciar("BB", relogio.nome, t0, 120_000))
        v.caiu("BB", t0 + 60_000); v.conectou(relogio); assertNull(v.confirmar("BB", t0 + 61_500)); assertFalse(v.anunciar("BB", relogio.nome, t0 + 61_000, 120_000)); assertTrue(v["BB"]!!.ligado)
        v.caiu("BB", t0 + 200_000); assertNotNull(v.confirmar("BB", t0 + 201_500)); v.conectou(relogio); assertFalse(v.anunciar("BB", relogio.nome, t0 + 230_000, 120_000)) // voltou no limite do alcance
        v.caiu("BB", t0 + 300_000); assertNull(v.confirmar("BB", t0 + 301_500)) // no máximo um aviso a cada 10 min
    }
    @Test fun somQueCaiEVoltaComOAparelhoLigado() {
        val v = Vinculos(); v.semear(listOf(fone)); v.somCaiu("AA", t0); assertFalse(v.anunciar("AA", fone.nome, t0 + 2_000, 0))
        v.somCaiu("AA", t0 + 100_000); assertTrue(v.anunciar("AA", fone.nome, t0 + 200_000, 0)) // o fone foi para outro celular e voltou
    }
    @Test fun desligarOBluetoothCala() {
        val v = Vinculos(); v.semear(listOf(fone, relogio)); v.caiu("AA", t0); v.apagou(); assertNull(v.confirmar("AA", t0 + 1500)); assertFalse(v.caiu("BB", t0 + 10)); assertTrue(v.resumo().all { "desconectado" in it })
        v.conectou(fone); assertTrue(v.anunciar("AA", fone.nome, t0 + 60_000, 0))
    }
    @Test fun foneFracoAvisaUmaVez() {
        val v = Vinculos(); v.semear(listOf(fone, relogio)); v.bateria("BB", 5); assertNull(v.fraca()) // relógio avisa por conta própria
        fun chega(n: Int): Boolean { v.bateria("AA", n); return v.fraca()?.let { v.avisada(it.id); true } == true }
        assertEquals(listOf(false, true, false, false, false, false, true), listOf(21, 20, 15, 30, 20, 31, 20).map(::chega))
        chega(50); assertFalse(chega(-1)); assertEquals(50, v["AA"]!!.bateria)
        v.bateria("AA", 10); v.caiu("AA", t0); assertNull(v.fraca()) // fora do alcance não avisa
    }
    @Test fun pilulasDeAparelho() {
        val s = Aparelhos.saiu("Galaxy Buds FE (4F2A)", Modelo3D.BUDS_FE, 40); assertEquals("Desconectado", s.texto); assertEquals("Galaxy Buds FE", s.titulo); assertTrue(s.curto.isNotEmpty()); assertTrue(Aparelhos.item("x", Modelo3D.TWS).curto.isEmpty())
        assertEquals("18%", Aparelhos.fraca("Buds", 18).curto)
    }
}
