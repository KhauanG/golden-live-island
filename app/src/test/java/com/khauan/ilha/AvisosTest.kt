package com.khauan.ilha

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class AvisosTest {
    private val local = java.util.Locale.getDefault(); private val fuso = java.util.TimeZone.getDefault()
    @Before fun fixa() { java.util.Locale.setDefault(java.util.Locale("pt", "BR")); java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Sao_Paulo")) }
    @After fun solta() { java.util.Locale.setDefault(local); java.util.TimeZone.setDefault(fuso) }
    private fun b(t: String) = Botao(t, null, tom = Leitura.tom(t))

    // ---- trilha ----
    private val verde = 0xFF30D158.toInt(); private val azul = 0xFF0A84FF.toInt()
    @Test fun trilhaComCores() {
        val (t, p) = Trilhos.montar(listOf(Triple(25, verde, 0), Triple(75, 0, 1)), listOf(Triple(0, 0, 0), Triple(50, verde, 0), Triple(100, 0, 0)))
        assertEquals(listOf(Trecho(0f, .25f, verde), Trecho(.25f, 1f, azul)), t); assertEquals("ponto na ponta não existe", listOf(Trecho(.5f, .5f, verde)), p)
        assertEquals(verde, Trilhos.corEm(t, .2f)); assertEquals(azul, Trilhos.corEm(t, .9f)); assertEquals(0, Trilhos.corEm(t, null)); assertEquals(0, Trilhos.corEm(emptyList(), .5f))
    }
    @Test fun trilhaLimites() {
        assertTrue("barra lisa segue o desenho de sempre", Trilhos.montar(listOf(Triple(100, 0, 0)), emptyList()).first.isEmpty())
        assertTrue("mais de dez, de cores diferentes, vira barra lisa", Trilhos.montar(List(11) { Triple(1, if (it == 0) verde else azul, 0) }, emptyList()).first.isEmpty())
        assertEquals(listOf(Trecho(0f, 1f, azul)), Trilhos.montar(List(11) { Triple(1, azul, 0) }, emptyList()).first)
        assertTrue("soma que estoura", Trilhos.montar(listOf(Triple(Int.MAX_VALUE, verde, 0), Triple(9, azul, 0)), emptyList()).first.isEmpty())
        assertTrue(Trilhos.montar(listOf(Triple(-5, verde, 0)), emptyList()).first.isEmpty())
        assertEquals("sem trechos, os pontos valem de 0 a 100", 4, Trilhos.montar(emptyList(), List(9) { Triple(10 + it, 0, 0) }).second.size)
    }
    @Test fun corDaTrilhaSeLeNoPreto() {
        assertEquals(verde, Trilhos.legivel(verde)); assertEquals("transparente usa a da atividade", 0, Trilhos.legivel(0x10FF0000))
        assertNotEquals(0xFF000080.toInt(), Trilhos.legivel(0xFF000080.toInt())); assertEquals(255, Trilhos.legivel(0xFF000000.toInt()) ushr 24); assertTrue(Trilhos.legivel(0xFF000000.toInt()) and 255 > 80)
    }
    @Test fun trilhaDaSamsung() {
        assertEquals(listOf(Trecho(0f, .4f, verde), Trecho(.4f, 1f, azul)), Trilhos.daSamsung(listOf(.4f to azul, .1f to verde)))
        assertTrue(Trilhos.daSamsung(listOf(0f to verde)).isEmpty()); assertTrue(Trilhos.daSamsung(listOf(Float.NaN to verde, 0f to verde)).isEmpty()); assertEquals(2, Trilhos.daSamsung(listOf(0f to verde, .5f to azul, 7f to azul)).size)
    }

    // ---- medidas ----
    private fun m(vararg v: Pair<String, Any?>) = Medidas.uma("R", mapOf(*v), 1_000_000, 400_000, true)
    @Test fun medidasDoAndroid17() {
        assertEquals("5,2 km", m("_type" to 5, "value" to 5.2f, "unit" to "km", "maxDigits" to 1)?.valor); assertEquals("1.234", m("_type" to 4, "value" to 1234)?.valor); assertEquals("80%", m("_type" to 4, "value" to 80, "unit" to "%")?.valor)
        assertEquals("19:42", m("_type" to 3, "value" to 19 * 3600 + 42 * 60)?.valor); assertEquals("5:12 /km", m("_type" to 6, "value" to "5:12", "unit" to "/km")?.valor)
        assertEquals("hora de parede", 1_060_000L, m("_type" to 1, "zeroTime" to 1_060_000L, "countDown" to true)?.base); assertEquals("desde o boot", 1_020_000L, m("_type" to 1, "zeroElapsedRealtime" to 420_000L)?.base)
        assertEquals(5_000L, m("_type" to 1, "pausedDuration" to 5_000L)?.parado); assertNull(m("_type" to 1)); assertNull(m("_type" to 99)); assertNull(m()); assertNull(m("_type" to 4, "value" to "x"))
    }
    @Test fun medidasNoCartaoENaPilula() {
        val km = Medidas.Lida("Distância", "5,2 km"); val corre = Medidas.Lida("Tempo", base = 1_800_000_000_000L); val ritmo = Medidas.Lida("Ritmo", "5:12 /km"); val parado = Medidas.Lida("Volta", parado = 65_000)
        val a = Medidas.montar(listOf(corre, km, ritmo, parado), 0); assertEquals("a que conta anda na ilha, e só três cabem", listOf(Medida("Distância", "5,2 km"), Medida("Ritmo", "5:12 /km")), a.cartao()); assertEquals("", a.curto)
        val c = Medidas.montar(listOf(km, corre, parado), 0); assertEquals("5,2 km", c.curto); assertEquals(listOf("5,2 km", "desde 05:00", "1:05"), c.cartao().map { it.valor })
        assertNull(Medidas.montar(listOf(km), -1).principal); assertEquals("ilegível não desloca a escolhida", ritmo, Medidas.montar(listOf(null, ritmo), 1).principal)
    }
    @Test fun metricaDeParede() { assertEquals(90_000L to -1L, Regras.metrica(null, null, true, 1_000, 30_000, 90_000)); assertEquals("parado vence", 6_000L to 5_000L, Regras.metrica(null, 5_000, true, 1_000, 0, 90_000)) }

    // ---- contagem e vez ----
    @Test fun releituraNaoMexeNaContagem() {
        val t = Item("t", Tipo.TIMER, base = 60_000, regressiva = true); assertEquals(60_000L to -1L, Regras.parada(60_003, -1, t)); assertEquals(90_000L to -1L, Regras.parada(90_000, -1, t))
        val p = t.copy(pausadoEm = 5_000); assertEquals(60_000L to 5_000L, Regras.parada(999_000, 5_001, p)); assertEquals("mais um minuto", 999_000L to 65_000L, Regras.parada(999_000, 65_000, p)); assertEquals("voltou a correr", 60_100L to -1L, Regras.parada(60_100, -1, p))
    }
    @Test fun tempoDaGravacao() {
        assertEquals(1_000L to -1L, Regras.gravada(null, 1_000, null, false, 9_000)); assertEquals(0L to -1L, Regras.gravada(null, null, null, false, 9_000)); assertEquals(0L to -1L, Regras.gravada(null, null, null, true, 9_000))
        val a = Item("g", Tipo.GRAVACAO, base = 100_000); assertEquals("texto que anda não muda a base", 100_000L to -1L, Regras.gravada(a, null, 12_000, false, 112_700))
        assertEquals("pausou", 100_000L to 30_000L, Regras.gravada(a, null, null, true, 130_000)); val p = a.copy(pausadoEm = 30_000)
        assertEquals("reler pausada", 100_000L to 30_000L, Regras.gravada(p, null, null, true, 500_000)); assertEquals("retomou", 470_000L to -1L, Regras.gravada(p, null, null, false, 500_000))
        assertEquals(12_000L, Leitura.tempoDito("Gravando 00:12")); assertEquals(3_723_000L, Leitura.tempoDito("1:02:03")); assertNull(Leitura.tempoDito("Voz 001")); assertEquals("Voz 001", Leitura.semTempo("Voz 001 · 00:12")); assertEquals("", Leitura.semTempo("00:12"))
    }
    @Test fun maisNovaVemAntesENaoMuda() {
        val l = listOf(Item("a", Tipo.VIVO, vez = 1), Item("b", Tipo.VIVO, vez = 9)); assertEquals("b", Regras.emOrdem(l).first().chave)
        assertEquals(70L, Regras.vez(30, 60, 100)); assertEquals("hora do celular mudou", 100L, Regras.vez(90, 60, 100)); assertEquals(1L, Regras.vez(0, 900, 100))
    }
    @Test fun freioDeRajada() {
        val l = ArrayDeque<Long>(); assertEquals(listOf(false, false, false, true, true), listOf(0L, 5_000, 9_000, 12_000, 20_000).map { Regras.rajada(l, it) }); assertFalse("acalmou", Regras.rajada(l, 60_000))
        repeat(50) { Regras.rajada(l, 60_000L + it) }; assertTrue(l.size <= 12)
    }

    // ---- chamada, alarme ----
    @Test fun botoesDeChamada() {
        for (s in listOf("Suspender", "Responder com mensagem", "Enviar mensagem", "Mudo", "Calendário")) assertEquals(s, Tom.NEUTRO, Leitura.tom(s))
        for (s in listOf("Encerrar", "End call", "Hang up", "RECUSAR", "Finalizar chamada", "Leave voice chat", "Colgar")) assertEquals(s, Tom.NAO, Leitura.tom(s)); for (s in listOf("Atender", "Responder", "Answer", "Contestar")) assertEquals(s, Tom.SIM, Leitura.tom(s))
        assertTrue(Leitura.deVoz("Viva-voz", 0)); assertTrue(Leitura.deVoz("Unmute", 0)); assertTrue(Leitura.deVoz("x", 6)); assertFalse(Leitura.deVoz("Adicionar", 0))
        assertEquals("encerrar nunca é cortado", listOf("Mudo", "Viva-voz", "Encerrar"), Leitura.arrumar(listOf("Mudo", "Viva-voz", "Teclado", "Encerrar").map(::b)).map { it.texto })
        assertEquals(listOf("Recusar", "Atender"), Leitura.arrumar(listOf("Atender", "Recusar").map(::b)).map { it.texto })
        assertTrue(Leitura.semNome("Ongoing Telegram call")); assertFalse(Leitura.semNome("Maria"))
    }
    @Test fun relogioTocando() {
        assertTrue(Leitura.tocando(true, null, listOf("Soneca", "Parar"))); assertTrue(Leitura.tocando(false, "alarm", listOf("Snooze", "Dismiss"))); assertTrue("fim do timer", Leitura.tocando(true, null, listOf("Parar", "+1 min")))
        assertFalse("próximo alarme", Leitura.tocando(false, "alarm", listOf("Dispensar"))); assertFalse("timer correndo", Leitura.tocando(true, null, listOf("Pausar", "+1 min"))); assertFalse(Leitura.tocando(false, "alarm", emptyList()))
        assertTrue(Leitura.cala(listOf("Dismiss"))); assertFalse("sem botão não toma a tela", Leitura.cala(listOf("Abrir"))); assertFalse(Leitura.cala(emptyList()))
    }

    // ---- textos ----
    @Test fun pedidosEChegada() {
        fun v(pacote: String, titulo: String, texto: String = "", cat: String? = null, sub: String = "") = Vivos.completar(Item("n", Tipo.VIVO, titulo, texto, pacote), cat, sub, emptyList())
        assertEquals(Assunto.ENTREGA, v("com.taxis99", "Seu pedido saiu para entrega").assunto); assertEquals(Assunto.CORRIDA, v("com.taxis99", "Seu motorista chega em 3 min").assunto); assertEquals(Assunto.ENTREGA, v("com.ubercab.eats", "Your order is on the way").assunto)
        assertEquals("15:52 · 12 min · 5,2 km", v("com.google.android.apps.maps", "200 m · Vire à direita", "", "navigation", "12 min · 5,2 km · 15:52").chegada)
        v("com.google.android.apps.maps", "200 m · Vire à direita", "12 min · 5,2 km · 15:52", "navigation").let { assertEquals("15:52 · 12 min · 5,2 km", it.chegada); assertEquals("200 m", it.curto); assertEquals("Vire à direita", it.titulo); assertEquals("", it.texto) }
        assertEquals("19:58 · 12 min", v("com.google.android.apps.maps", "200 m", "", "navigation", "Chegada às 19:58 · 12 min").chegada); assertEquals("formato desconhecido fica como veio", "Trânsito leve", v("com.google.android.apps.maps", "200 m", "", "navigation", "Trânsito leve").chegada)
        assertTrue(Regras.andamento("com.ubercab.eats", "Your courier is on the way")); assertFalse(Regras.andamento("br.com.brainweb.ifood", "Pedido cancelado, previsão desfeita")); assertTrue(Regras.andamento("br.com.brainweb.ifood", "Entregue o código 1234 ao entregador"))
        assertFalse("entregar o código não é o fim", v("br.com.brainweb.ifood", "Entregue o código 1234 ao entregador").concluido)
    }
    @Test fun telaBloqueadaUsaOTextoDoApp() {
        val i = Item("n", Tipo.VIVO, "Rua das Flores 12", "segredo", nomeApp = "iFood", privado = true, publico = "Pedido a caminho", medidas = listOf(Medida("a", "segredo")))
        assertEquals("Pedido a caminho", i.visto().texto); assertEquals("iFood", i.visto().titulo); assertFalse(i.visto().toString().contains("segredo")); assertEquals("Em andamento", i.copy(publico = "").visto().texto)
    }
    @Test fun pilulaFechadaIgnoraOQueNaoMostra() {
        val a = Item("n", Tipo.VIVO, "Rota"); fun m(x: Item) = mapOf(x.chave to x)
        assertTrue(Regras.mesmaPilula(m(a), m(a.copy(trechos = listOf(Trecho(0f, 1f, verde)), pontos = listOf(Trecho(.5f, .5f)), medidas = listOf(Medida("a", "b")), publico = "x"))))
        assertFalse(Regras.mesmaPilula(m(a), m(a.copy(cor = verde)))); assertFalse(Regras.mesmaPilula(m(a), m(a.copy(vez = 3)))); val g = a.copy(tipo = Tipo.GRAVACAO); assertTrue(Regras.mesmaPilula(m(g), m(g.copy(texto = "00:12"))))
    }
    @Test fun anotadoEscondeEConta() {
        assertEquals("Rua 99, 999", Anotado.mascara("Rua 12, 345", true)); assertEquals("(5)", Anotado.mascara("Maria", false)); assertEquals("", Anotado.mascara(null, true)); assertFalse(Anotado.conhecido("com.whatsapp")); assertTrue(Anotado.conhecido("com.sec.android.app.clockpackage"))
        Anotado.limpar(); repeat(60) { Anotado.guardar("l$it"); Anotado.guardar("l$it") }; assertEquals(40, Anotado.lista().size); assertEquals("l59", Anotado.lista().last()); Anotado.limpar(); assertTrue(Anotado.lista().isEmpty())
    }
}
