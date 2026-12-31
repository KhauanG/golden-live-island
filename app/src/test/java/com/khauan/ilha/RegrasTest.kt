package com.khauan.ilha

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RegrasTest {
    private fun i(k: String, t: Tipo, ch: Boolean = false) = Item(k, t, chamando = ch)
    @Test fun prioridadeEPreferida() {
        val l = listOf(i("m", Tipo.MUSICA), i("t", Tipo.TIMER), i("l", Tipo.LANTERNA))
        Regras.arranjar(l, null).let { assertEquals("t", it.principal?.chave); assertEquals("m", it.proxima?.chave); assertEquals("l", it.anterior?.chave); assertEquals(3, it.ordem.size) }
        Regras.arranjar(l, "m").let { assertEquals("m", it.principal?.chave); assertEquals("l", it.proxima?.chave); assertEquals("t", it.anterior?.chave) }
        Regras.arranjar(l.take(2), null).let { assertEquals("m", it.proxima?.chave); assertNull(it.anterior) }
        Regras.arranjar(l.take(1), null).let { assertNull(it.proxima); assertNull(it.anterior) }
        assertNull(Regras.arranjar(emptyList(), "m").principal)
    }
    @Test fun riscosNaOrdemESemPassarDoEspaco() {
        val l = listOf(i("v", Tipo.VIVO), i("m", Tipo.MUSICA), i("l", Tipo.LANTERNA), i("r", Tipo.RECADO))
        fun r(atual: String, cabe: Int) = Regras.riscos(l, atual, cabe).map { it.chave }
        assertEquals(listOf("m", "l", "r"), r("v", 4)); assertEquals(listOf("m", "l"), r("v", 2)); assertEquals(listOf("l", "r", "v"), r("m", 3))
        assertTrue(r("v", 0).isEmpty()); assertTrue(r("v", -1).isEmpty()); assertTrue(r("x", 2).isEmpty()); assertTrue(Regras.riscos(l.take(1), "v", 2).isEmpty())
    }
    @Test fun achaOEspacoEntreOsIcones() {
        assertEquals(200 to 750, Regras.livre(listOf(40 to 130, 150 to 200, 750 to 800, 900 to 1000, 0 to 1080, 500 to 580), 540, 1080))
        assertEquals(0 to 1080, Regras.livre(emptyList(), 540, 1080))
    }
    @Test fun nuncaPassaDosIcones() {
        // Qualquer combinação de ícones, de barra vazia a lotada dos dois lados.
        for (e in 14..100) for (d in 14..100) for (n in listOf(104f, 122f, 166f)) {
            val c0 = Regras.desvio(e.toFloat(), d.toFloat(), 58f)
            for (k in 0..((d - c0 - 46) / 9).toInt().coerceAtLeast(0)) { val (w, c) = Regras.encaixe(e.toFloat(), d.toFloat(), n, 58f, k * 9f)
                assertTrue("$e $d $n $k $w $c", c + w / 2 + k * 9 <= d + .01f); assertTrue("$e $d $n $k $w $c", w / 2 - c <= e + .01f) }
        }
        assertEquals(122f to 0f, Regras.encaixe(90f, 90f, 122f, 58f, 18f)); assertEquals(107f to -4.5f, Regras.encaixe(100f, 49f, 122f, 58f, 0f))
    }
    /** Ficha ao vivo da One UI: a contagem muda de largura a cada segundo e mesmo assim a medida tem de valer. */
    @Test fun fichaAoVivoMudandoDeLargura() {
        assertEquals(306 to 800, Regras.confirma(300 to 800, 306 to 803, 9)); assertNull(Regras.confirma(150 to 800, 420 to 800, 9)); assertNull(Regras.confirma(null, 1 to 2, 9))
        assertEquals(480 to 800, Regras.livre(listOf(40 to 130, 40 to 480, 800 to 900), 540, 1080))
    }
    /** Print do S25 bloqueado: operadora de 18 a 115 dp, um ícone redondo de 121 a 140 e o Wi-Fi em 286. */
    @Test fun telaDeBloqueioDoS25() {
        val (e, d) = Regras.livre(listOf(54 to 345, 363 to 420, 858 to 908, 918 to 950, 962 to 1026), 540, 1080); assertEquals(420 to 858, e to d)
        val le = 180 - e / 3f - 3; val ld = d / 3f - 180 - 3
        for (k in 0..2) { val (w, c) = Regras.encaixe(le, ld, 122f, 58f, k * 9f); assertTrue(180 + c - w / 2 >= 140f); assertTrue(180 + c + w / 2 + k * 9 <= 286f) }
    }
    /** Posições que o S25 informou, em dp de uma tela de 384: três ícones colados na câmera na tela de bloqueio, e a barra normal. */
    @Test fun posicoesReaisDoS25() {
        val trava = listOf(126 to 172, 128 to 142, 144 to 158, 160 to 172, 19 to 124, 299 to 318, 320 to 333, 337 to 364)
        val solta = listOf(17 to 51, 55 to 72, 72 to 88, 88 to 105, 105 to 122, 113 to 122, 297 to 316, 318 to 331, 334 to 362)
        for ((barra, limites) in listOf(trava to (172 to 299), solta to (122 to 297))) {
            val l = Regras.livre(barra, 192, 384); assertEquals(limites, l)
            for (k in 0..2) { val (w, c) = Regras.encaixe(192f - l.first - 3, l.second - 192f - 3, 117f, 58f, k * 9f)
                assertTrue(192 + c - w / 2 >= l.first); assertTrue(192 + c + w / 2 + k * 9 <= l.second) }
        }
    }
    /** O defeito da 1.0: qualquer toque, aviso ou troca empurrava a pílula para o lado. */
    @Test fun aPilulaNaoSaiDoLugar() {
        for (e in listOf(34f, 52f, 70f, 100f)) for (d in listOf(60f, 87f, 100f))
            assertEquals(1, listOf(104f, 122f, 166f).flatMap { n -> (0..2).map { k -> Regras.encaixe(e, d, n, 58f, k * 9f).second } }.toSet().size)
        assertEquals(0f, Regras.encaixe(75f, 87f, 122f, 58f, 18f).second, 0f)
    }
    @Test fun respostaComecadaNaoSePerde() {
        val m = listOf("a", "b", "c").associateWith { i(it, Tipo.RECADO) } + ("m" to i("m", Tipo.MUSICA))
        assertEquals(setOf("b", "c", "m"), Regras.ficam(m, "c", null, setOf("b")).keys); assertEquals(setOf("a", "m"), Regras.ficam(m, null, "a", emptySet()).keys)
    }
    @Test fun quemTocaVemAntesDoPausado() = assertEquals("musica:z", Regras.emOrdem(listOf(i("musica:a", Tipo.MUSICA), i("musica:z", Tipo.MUSICA).copy(tocando = true))).first().chave)
    /** A bolinha de cada lado tem de ser exatamente para onde o deslize leva. */
    @Test fun previaBateComODeslize() {
        val l = listOf(i("m", Tipo.MUSICA), i("t", Tipo.TIMER), i("l", Tipo.LANTERNA), i("v", Tipo.VIVO))
        for (x in l) Regras.arranjar(l, x.chave).let { assertEquals(it.proxima?.chave, Regras.vizinha(l, x.chave, 1)); assertEquals(it.anterior?.chave, Regras.vizinha(l, x.chave, -1)) }
    }
    @Test fun chamadaTocandoVenceAPreferida() = assertEquals("c", Regras.arranjar(listOf(i("m", Tipo.MUSICA), i("c", Tipo.CHAMADA, true)), "m").principal?.chave)
    @Test fun chamadaTocandoVenceOutraChamada() = assertEquals("z", Regras.arranjar(listOf(i("a", Tipo.CHAMADA), i("z", Tipo.CHAMADA, true)), "a").principal?.chave)
    @Test fun soAvisaOQueENovo() {
        val a = Vista(1, 100)
        assertTrue(Regras.novidade(null, a, true)); assertTrue("mensagem igual, mas outra", Regras.novidade(a, Vista(1, 101), false)); assertTrue(Regras.novidade(a, Vista(2, 101), true))
        assertFalse("apagada ou editada", Regras.novidade(a, Vista(2, 100), false)); assertFalse(Regras.novidade(a, Vista(2, 90), false)); assertFalse("resposta minha", Regras.novidade(null, Vista(3, 200, true), false))
        assertTrue(Regras.novidade(Vista(1), Vista(2), false)); assertFalse(Regras.novidade(Vista(1), Vista(2), true)); assertFalse(Regras.novidade(Vista(1), Vista(1), false))
    }
    @Test fun atividadeMaisImportanteAssume() {
        assertTrue(Regras.toma(i("v", Tipo.VIVO), i("m", Tipo.MUSICA))); assertFalse(Regras.toma(i("r", Tipo.RECADO), i("m", Tipo.MUSICA))); assertFalse(Regras.toma(i("v", Tipo.VIVO), null))
    }
    @Test fun telaBloqueadaNaoContaNada() {
        val x = Item("n", Tipo.RECADO, "Ana", "senha 1234", nomeApp = "Mensagens", curto = "1234", botoes = listOf(Botao("Ler", null)), privado = true).visto()
        assertEquals("Mensagens", x.titulo); assertFalse(x.toString().contains("1234")); assertFalse(x.toString().contains("Ana")); assertTrue(x.botoes.isEmpty())
        assertEquals("Faixa", Item("m", Tipo.MUSICA, "Faixa").visto().titulo)
    }
    @Test fun horasNaPilula() { assertEquals("1h23", Regras.tempoCurto(83 * 60_000L)); assertEquals("59:59", Regras.tempoCurto(3_599_000)); assertEquals("1h00", Regras.tempoCurto(3_600_000)) }
    @Test fun vizinhaDaVolta() {
        val l = listOf(i("m", Tipo.MUSICA), i("t", Tipo.TIMER))
        assertEquals("m", Regras.vizinha(l, "t", 1)); assertEquals("t", Regras.vizinha(l, "m", 1)); assertEquals("m", Regras.vizinha(l, "t", -1)); assertNull(Regras.vizinha(emptyList(), null, 1))
    }
    @Test fun tempo() { assertEquals("0:05", Regras.tempo(5400)); assertEquals("12:34", Regras.tempo(754_000)); assertEquals("1:00:01", Regras.tempo(3_601_000)); assertEquals("0:00", Regras.tempo(-9)) }
    @Test fun contagem() {
        val t = Item("t", Tipo.TIMER, base = 60_000, regressiva = true)
        assertEquals("1:00", Regras.tempo(Regras.contagem(t, 0))); assertEquals("0:01", Regras.tempo(Regras.contagem(t, 59_500))); assertEquals("0:00", Regras.tempo(Regras.contagem(t, 90_000)))
        assertEquals(1699L, Regras.contagem(t.copy(pausadoEm = 700), 5)); assertEquals(40L, Regras.contagem(Item("c", Tipo.CRONOMETRO, base = 60), 100))
    }
    @Test fun posicaoDaMusica() {
        val m = Musica(10_000, 60_000, 1_000, 2f, true)
        assertEquals(14_000L, m.agora(3_000)); assertEquals(60_000L, m.agora(900_000)); assertEquals(10_000L, m.copy(tocando = false).agora(3_000))
    }
    @Test fun fracao() { assertNull(Regras.fracao(3, 0, false)); assertNull(Regras.fracao(3, 9, true)); assertEquals(1f, Regras.fracao(12, 10, false)!!, 0f) }
    @Test fun ajustesIdaEVolta() {
        val p = Prefs(largura = 90, visual = Visual.VIDRO_ROXO, cor = -5, onda = Onda.FLUIDA, toque = Gesto.TOCAR, bloqueio = Bloqueio.EMBAIXO, favoritos = listOf("b", "a"), semAviso = setOf("x"), semIlha = setOf("y"),
            repouso = false, musica = false, notificacoes = false, chamadas = false, progresso = false, cronometros = false, carregador = false, bateriaFraca = false, fones = false, somModo = false, lanterna = false, desbloqueio = false,
            previas = Previas.NUNCA, guardar = false, limite = 150, vibrar = false, esconderTexto = false, deitado = Deitado.TUDO, sumirCheia = true, pararNaEconomia = true, autoY = false, ligada = false, deslocX = 7, deslocY = -3, borda = true, brilho = true)
        assertEquals(p, Prefs.de(JSONObject(p.json().toString())))
        assertEquals(Prefs(), Prefs.de(JSONObject()))
    }
    @Test fun ajustesInvalidosSaoCorrigidos() = Prefs.de(JSONObject("""{"largura":9999,"visual":"XX","favoritos":["1","2","3","4","5"]}""")).let { assertEquals(200, it.largura); assertEquals(Visual.PRETO, it.visual); assertEquals(4, it.favoritos.size) }

    @Test fun reconheceAparelhos() {
        val m = Modelo3D.WATCH7
        assertEquals(m, Aparelhos.achar("Galaxy Watch7 (4F2A)")); assertEquals(Modelo3D.BUDS_FE, Aparelhos.achar("Galaxy Buds FE (91C0)")); assertEquals(Modelo3D.BUDS_FE, Aparelhos.achar("Buds FE de Khauan"))
        assertEquals(Modelo3D.WATCH_ULTRA, Aparelhos.achar("Galaxy Watch Ultra")); assertEquals(Modelo3D.BUDS3, Aparelhos.achar("Galaxy Buds3 Pro")); assertEquals(Modelo3D.BUDS2, Aparelhos.achar("Galaxy Buds2 Pro"))
        assertEquals(Modelo3D.TWS, Aparelhos.achar("Xiaomi Buds 4 Pro")); assertEquals(Modelo3D.TWS, Aparelhos.achar("WF-1000XM5")); assertEquals(Modelo3D.HEADPHONE, Aparelhos.achar("WH-1000XM5"))
        assertEquals(Modelo3D.AIRPODS_PRO, Aparelhos.achar("AirPods Pro de Ana")); assertEquals(Modelo3D.CAIXA, Aparelhos.achar("JBL Flip 6")); assertEquals(Modelo3D.CONTROLE, Aparelhos.achar("Wireless Controller"))
        assertEquals(Modelo3D.PULSEIRA, Aparelhos.achar("Xiaomi Smart Band 9")); assertEquals(Modelo3D.CARRO, Aparelhos.achar("HONDA HFT", 0x0408))
        assertNull(Aparelhos.achar("Galaxy S24", 0x020C)); assertNull(Aparelhos.achar("NOTE-CASA", 0x010C)); assertNull(Aparelhos.achar("Lâmpada", 0x1F00)); assertEquals(m, Aparelhos.achar("XYZ", 0x0704))
        assertEquals("Galaxy Watch7", Aparelhos.limpo("Galaxy Watch7 (4F2A)"))
    }
    @Test fun todoFamosoTemModeloDoTipoCerto() {
        val esperado = mapOf("Galaxy Watch6" to Modelo3D.WATCH7, "Galaxy Fit3" to Modelo3D.PULSEIRA, "Galaxy Buds Pro" to Modelo3D.BUDS2, "Beats Solo 4" to Modelo3D.HEADPHONE, "Beats Studio Buds" to Modelo3D.TWS, "JBL Go 4" to Modelo3D.CAIXA, "JBL PartyBox 110" to Modelo3D.CAIXA,
            "JBL Tune 520BT" to Modelo3D.HEADPHONE, "JBL Live 770NC" to Modelo3D.HEADPHONE, "JBL Wave Buds" to Modelo3D.TWS, "JBL Tune 230NC TWS" to Modelo3D.TWS, "LinkBuds S" to Modelo3D.TWS, "Bose QuietComfort" to Modelo3D.HEADPHONE, "Bose SoundLink Flex" to Modelo3D.CAIXA,
            "Redmi Watch 5" to Modelo3D.WATCH7, "Redmi Buds 6" to Modelo3D.TWS, "Garmin Forerunner 265" to Modelo3D.WATCH7, "Soundcore P40i" to Modelo3D.TWS, "Soundcore Motion 300" to Modelo3D.CAIXA, "Nothing Ear (2)" to Modelo3D.TWS, "Echo Dot" to Modelo3D.CAIXA, "Pixel Buds Pro" to Modelo3D.TWS,
            "Multimídia do carro" to Modelo3D.CARRO, "MX Master 3S" to Modelo3D.TECLADO, "Teclado Bluetooth" to Modelo3D.TECLADO, "8BitDo Pro 2" to Modelo3D.CONTROLE)
        Aparelhos.famosos.flatMap { it.second }.forEach { n -> val a = Aparelhos.achar(n); assertNotNull(n, a); esperado[n]?.let { assertEquals(n, it, a) } }
    }
    @Test fun conexaoOscilandoNaoRepete() {
        assertTrue(Aparelhos.vale(500_000, null, null, 120_000)); assertFalse(Aparelhos.vale(500_000, 490_000, null, 120_000))
        assertFalse(Aparelhos.vale(500_000, 100_000, 450_000, 120_000)); assertTrue(Aparelhos.vale(500_000, 100_000, 300_000, 120_000)); assertTrue(Aparelhos.vale(500_000, 100_000, 499_000, 0))
    }
    @Test fun vivosLeemEtapaSemRepetir() {
        val a = Item("n", Tipo.VIVO, "Chega em 8 min", assunto = Assunto.ENTREGA); assertFalse(Vivos.mudouEtapa(a, a.copy(titulo = "Chega em 7 min")))
        assertTrue(Vivos.mudouEtapa(a.copy(etapa = 1), a.copy(etapa = 2))); assertFalse(Vivos.mudouEtapa(a.copy(etapa = 2), a.copy(titulo = "Já vai chegar", etapa = 2)))
        assertEquals(2, Vivos.etapa(Assunto.ENTREGA, "Seu pedido está a caminho")); assertEquals(1, Vivos.etapa(Assunto.ENTREGA, "Entregador a caminho do restaurante"))
        assertTrue(Vivos.concluiu("Pedido entregue")); assertFalse(Vivos.concluiu("Será entregue hoje")); assertFalse(Vivos.concluiu("Não foi entregue"))
    }
    @Test fun rotaSeparaDistancia() {
        val r = Vivos.rota(Item("n", Tipo.VIVO, "200 m · Vire à direita", "Av. Paulista")); assertEquals("200 m", r.curto); assertEquals("Vire à direita", r.titulo)
        val s = Vivos.rota(Item("n", Tipo.VIVO, "1,2 km", "siga em frente")); assertEquals("1,2 km", s.curto); assertEquals("Siga em frente", s.titulo)
        assertEquals("", Vivos.rota(Item("n", Tipo.VIVO, "12 min (5 km)", "")).curto)
    }
    @Test fun trilhaTemCortes() { assertEquals(listOf(.25f, .5f), Vivos.marcos(listOf(25, 25, 50))); assertEquals(.75f, Vivos.posicao(Item("n", Tipo.VIVO, etapa = 2, etapas = 4))!!, .001f) }
    @Test fun republicadaHerdaOLugar() {
        val a = Item("n:a", Tipo.VIVO, pacote = "p"); val m = listOf(a, a.copy(chave = "n:b"), a.copy(chave = "n:c", pacote = "q")).associateBy { it.chave }
        assertEquals("n:b", Regras.herdeiro(m, "n:a", setOf("n:b", "n:c"))); assertNull("outro pedido, já existia", Regras.herdeiro(m, "n:a", emptySet())); assertNull(Regras.herdeiro(m, "n:x", setOf("n:b")))
    }
    @Test fun andamentoAbandonadoVence() {
        val h = 3_600_000L; val v = Item("n:a", Tipo.VIVO); val t = 100 * h
        assertTrue(Regras.velha(v, 7 * h, t)); assertFalse(Regras.velha(v, 5 * h, t)); assertFalse("treino", Regras.velha(v.copy(base = 1), 7 * h, t)); assertFalse("ainda conta", Regras.velha(v.copy(base = t + h, regressiva = true), 7 * h, t))
        assertTrue(Regras.passou(v.copy(base = 5, regressiva = true), 5)); assertFalse(Regras.passou(v.copy(base = 9, regressiva = true), 5)); assertFalse(Regras.passou(v, 5))
    }
    @Test fun vivasGastamPouco() {
        assertEquals(3_600L, Regras.respiro(0)); assertEquals(15_000L, Regras.respiro(30_000)); assertEquals(3_000L, Regras.ritmo(Tipo.PROGRESSO, false)); assertEquals(1_000L, Regras.ritmo(Tipo.VIVO, false))
        assertFalse(Regras.trocaDeApp("com.samsung.android.honeyboard", "a", "eu")); assertFalse(Regras.trocaDeApp("a", "a", "eu")); assertTrue(Regras.trocaDeApp("b", "a", "eu")); assertTrue(Regras.trocaDeApp(null, "a", "eu"))
        val a = Item("n", Tipo.VIVO, "Rota", "10 min"); fun m(x: Item) = mapOf(x.chave to x)
        assertTrue(Regras.mesmaPilula(m(a), m(a.copy(texto = "9 min")))); assertFalse(Regras.mesmaPilula(m(a), m(a.copy(curto = "200 m")))); assertFalse(Regras.mesmaPilula(m(a.copy(tipo = Tipo.RECADO)), m(a.copy(tipo = Tipo.RECADO, texto = "x"))))
    }
    @Test fun formatosReais() {
        assertEquals("5 min", Regras.curto("Chega em 5 min")); assertEquals("25-35 min", Regras.curto("25 – 35 min")); assertEquals("1h25min", Regras.curto("Chega em 1 h 25 min")); assertEquals("19:58", Regras.curto("Chegada às 19:58"))
        assertEquals("2 x 1", Regras.curto("Flamengo 2 x 1 Palmeiras")); assertEquals("", Regras.curto("Preparando o pedido"))
        assertTrue(Regras.andamento("br.com.brainweb.ifood", "Seu pedido saiu para entrega")); assertFalse(Regras.andamento("br.com.brainweb.ifood", "Pedido entregue")); assertFalse(Regras.andamento("com.wireguard.android", "Chega em 5 min"))
        assertEquals(61_000L to -1L, Regras.metrica(90_000, null, true, 1_000, 30_000)); assertEquals(6_000L to 5_000L, Regras.metrica(null, 5_000, true, 1_000, 0)); assertNull(Regras.metrica(null, null, true, 0, 0))
    }
}
