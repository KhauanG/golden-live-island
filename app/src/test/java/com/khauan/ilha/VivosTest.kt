package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

/** Frases supostas, salvo as do Maps: nenhuma foi copiada de um pedido real. */
class VivosTest {
    private val ifood = "br.com.brainweb.ifood"; private val noventaENove = "com.taxis99"
    private fun vivo(titulo: String, texto: String = "", pacote: String = ifood) = Vivos.completar(Item("n", Tipo.VIVO, titulo, texto, pacote), null, "", emptyList())
    private fun baixa(titulo: String, texto: String = "", progresso: Float? = .1f) = Vivos.completar(Item("n", Tipo.PROGRESSO, titulo, texto, "com.android.chrome", progresso = progresso), "progress", "", emptyList())

    @Test fun nomeDoArquivoNaoDecideNada() {
        for (s in listOf("Trabalho entregue.pdf", "pedido.pdf", "comprovante de entrega.pdf", "Entregando sua história", "motorista.jpg", "Pedido cancelado.pdf")) baixa(s).let { assertEquals(s, Assunto.DOWNLOAD, it.assunto); assertFalse(s, it.concluido) }
        assertFalse("parado, sem barra", baixa("Trabalho entregue.pdf", progresso = null).concluido)
        assertTrue(baixa("foto.jpg", "Download concluído", 1f).concluido); assertTrue(baixa("foto.jpg", "Download concluído", null).concluido)
        assertEquals("app de pedido continua valendo", Assunto.ENTREGA, Vivos.completar(Item("n", Tipo.PROGRESSO, "Saiu para entrega", pacote = ifood), null, "", emptyList()).assunto)
    }
    @Test fun entregaNaoVoltaAoComeco() {
        assertNotEquals(0, Leitura.etapa(Assunto.ENTREGA, "O entregador está aguardando você"))
        for (s in listOf("Aguardando confirmação do restaurante", "Aguardando a confirmação", "Aguardando pagamento", "Aguardando o restaurante")) assertEquals(s, 0, Leitura.etapa(Assunto.ENTREGA, s))
        assertEquals(1, Leitura.etapa(Assunto.ENTREGA, "Aguardando entregador"))
    }
    @Test fun horaEMinutoABrasileira() {
        for ((s, e) in listOf("Chega às 19h40" to "19h40", "Chega em 5 minutos" to "5 min", "Chega em 1 minuto" to "1 min", "Chega em 1h25min" to "1h25min", "Chega em 25-35 minutos" to "25-35 min")) assertEquals(s, e, Regras.curto(s))
    }
    @Test fun corridaDitaDeOutroJeito() {
        assertEquals(1, Leitura.etapa(Assunto.CORRIDA, "Seu motorista está a 2 min de distância")); assertEquals(1, Leitura.etapa(Assunto.CORRIDA, "João está a 3 minutos de distância"))
        assertTrue(Regras.andamento(noventaENove, "Viagem iniciada")); assertTrue(Regras.andamento("com.ubercab", "Trip in progress"))
    }
    @Test fun palavraSoltaNaoEhRota() {
        fun n(t: String, vararg b: String) = Regras.navegando(t, b.toList())
        for ((t, b) in listOf("Em execução" to "Sair", "Toque para voltar à navegação" to "", "Sem destino definido" to "Sair", "Defina um destino" to "Sair", "Tap to continue" to "Exit", "Continue a explorar São Paulo" to "Sair", "Waze está em execução" to "", "Toque para abrir" to "Desligar")) assertFalse(t, n(t, b))
        for (t in listOf("Vire à direita", "Faça o retorno", "Na rotatória, pegue a 2ª saída", "Recalculando", "Turn left")) assertTrue(t, n(t))
        assertTrue(n("Siga na Av. Brasil", "Sair")); assertTrue(n("Av. Brasil", "Encerrar navegação")); assertTrue(n("Chegada às 19:58", "Sair"))
    }
    /** O formato do S25: metros no título, rua no texto, resumo no subtexto, sem palavra de manobra nenhuma. */
    @Test fun rotaRealDoMaps() { for (m in listOf("999 m", "1,2 km", "9 m")) assertTrue(m, Regras.navegando("$m R. Paranaguá 9 min · 999 m · Chegada", emptyList())) }
    @Test fun chegou() {
        for (s in listOf("Seu motorista chegou", "João chegou", "Seu entregador chegou, vá até a porta", "O entregador está aguardando você", "O entregador já está na portaria", "O motorista está no local", "Your driver has arrived", "Your courier is here", "Seu pedido do Mercado Central chegou", "Seu motorista chegou. Ele espera até 5 min")) assertTrue(s, Leitura.naPorta(s))
        for (s in listOf("Entregador chegou ao restaurante", "O entregador chegou na loja", "Entregador chegou para retirar seu pedido", "Você chegou ao destino", "Chegou a hora do almoço", "Chegou seu cupom", "Avisaremos quando o motorista chegar", "O motorista ainda não chegou", "Seu pedido chega em 8 min", "Chegando", "Seu pedido está pronto, aguardando você na loja", "Pedido entregue", "Aguardando você confirmar o pagamento", "Corrida cancelada", "Seu pedido saiu para entrega", "We'll tell you when your order has arrived")) assertFalse(s, Leitura.naPorta(s))
        val vem = vivo("João está a caminho", pacote = noventaENove); val aqui = vivo("João chegou", pacote = noventaENove)
        assertEquals(1, aqui.etapa); assertEquals("Chegou", aqui.curto); assertTrue(Vivos.mudouEtapa(vem, aqui)); assertNotEquals(Vivos.passo(vem), Vivos.passo(aqui)); assertFalse("uma vez só", Vivos.mudouEtapa(aqui, aqui.copy(texto = "Placa ABC")))
        val rua = vivo("Seu pedido saiu para entrega"); val porta = vivo("O entregador chegou"); assertEquals(2, porta.etapa); assertTrue(Vivos.mudouEtapa(rua, porta)); assertEquals("Chegou", vivo("O entregador está aguardando você").curto)
        assertFalse("pacote chega a unidades", vivo("Seu pacote chegou à unidade", pacote = "br.com.correios.preatendimento").naPorta)
        assertEquals("", porta.copy(privado = true).visto().curto)
        Vivos.herdar(porta, vivo("Encontre-o na entrada")).let { assertTrue(it.naPorta); assertEquals("Chegou", it.curto); assertEquals(2, it.etapa) }
        assertFalse("previsão nova desfaz", Vivos.herdar(porta, vivo("Chega em 5 min").copy(base = 9)).naPorta)
    }
    @Test fun previsaoDaFrase() {
        for ((s, e) in listOf("Seu pedido chega em 8 min" to 8, "Chega em 25-35 min" to 35, "Chega entre 5 e 10 minutos" to 10, "Previsão de 1 hora e 10 minutos" to 70, "Chega em 1h30" to 90, "Motorista a 2 min de distância" to 2, "Arriving in 8 mins" to 8, "Driver is 3 minutes away" to 3)) assertEquals(s, Leitura.Previsao(e), Leitura.previsao(s))
        for ((s, e) in listOf("Chega entre 19:40 e 19:55" to "19:55", "Previsão 19h40" to "19:40", "Chegada prevista: 19:40 - 19:55" to "19:55", "Chega às 9:05" to "9:05")) assertEquals(s, Leitura.Previsao(hora = e), Leitura.previsao(s))
        for (s in listOf("Motorista chegou, 5 min grátis", "Seu pedido chega atrasado 10 min", "Saiu há 5 min, a caminho", "Pedido #1234 a caminho", "Pedido feito às 19:10", "Chega às 19:50. Pedido das 19:10", "Preparando em 10 min", "Pedido entregue às 19:42", "Tempo de espera 5 min, motorista chegou", "Seu pedido chega em breve")) assertNull(s, Leitura.previsao(s))
    }
    @Test fun previsaoViraContagemEVence() {
        val t = 1_700_000_000_000L; val m = 60_000L; fun p(s: String, post: Long, antes: Item? = null, agora: Long = post) = Vivos.prever(vivo(s), post, antes, agora)
        val a = p("Seu pedido saiu para entrega, chega em 8 min", t); assertEquals(t + 8 * m, a.base); assertTrue(a.regressiva); assertEquals("8 min", Vivos.minutos(Regras.contagem(a, t), true))
        assertEquals("8 virou 7: nada redesenha", a.base, p("Seu pedido chega em 7 min", t + 70_000, a).base); assertEquals("atrasou de verdade", t + 13 * m, p("Seu pedido chega em 12 min", t + m, a).base)
        assertFalse(Vivos.venceu(a, t + 10 * m)); assertTrue(Vivos.venceu(a, t + 11 * m)); assertEquals("releitura tardia não ressuscita", 0L, p("Seu pedido chega em 8 min", t, null, t + 20 * m).base)
        assertEquals("19:55", p("Chega às 19:55", t).curto); assertEquals("o texto do app manda", 0L, Vivos.prever(vivo("Chega em 8 min").copy(curto = "Já vai"), t, null, t).base); assertEquals("encomenda não", 0L, Vivos.prever(vivo("Seu pacote chega em 8 min", pacote = "com.shopee.br"), t, null, t).base)
        a.copy(privado = true).visto().let { assertEquals(0L, it.base); assertEquals("", it.curto) }; assertEquals("a contagem dos dados fica", 5L, a.copy(privado = true, dito = false, base = 5).visto().base)
    }
    @Test fun corridaNaoAndaParaTras() {
        val c = vivo("Viagem iniciada", pacote = noventaENove); val chega = vivo("Chega em 12 min", pacote = noventaENove); assertEquals(1, chega.etapa); assertEquals(2, Vivos.herdar(c, chega).etapa); assertFalse(Vivos.mudouEtapa(c, Vivos.herdar(c, chega)))
        assertEquals("procurar recomeça", 0, Vivos.herdar(c, vivo("Procurando motorista", pacote = noventaENove)).etapa); assertEquals(1, Vivos.herdar(c.copy(etapa = 0), chega).etapa); assertEquals("corrida seguinte", 1, Vivos.herdar(c.copy(concluido = true), chega).etapa)
        assertEquals("frase sem etapa guarda a que havia", 2, Vivos.herdar(vivo("Seu pedido saiu para entrega"), vivo("Chega em 8 min")).etapa)
    }
    @Test fun frasesSoltasEntramNoPedido() {
        for (s in listOf("O entregador está próximo", "O pedido saiu! Chega entre 19:40 e 19:55", "Seu pedido foi retirado pelo entregador", "O entregador já está com o seu pedido")) { assertEquals(s, 2, Leitura.etapa(Assunto.ENTREGA, s)); assertTrue(s, Leitura.avisoDePedido(ifood, s)) }
        assertEquals(1, Leitura.etapa(Assunto.ENTREGA, "Entregador próximo do restaurante")); assertEquals(-1, Leitura.etapa(Assunto.ENTREGA, "Ganhe no próximo pedido")); assertEquals(1, Leitura.etapa(Assunto.ENTREGA, "O restaurante está com seu pedido pronto"))
        fun c(s: String, p: String = ifood, a: Assunto = Assunto.ENTREGA) = Leitura.continua(p, s, a)
        assertTrue(c("O entregador está aguardando você")); assertTrue(c("Seu pedido chega em 8 min")); assertFalse(c("Cupom de R$ 20 no seu pedido")); assertFalse(c("Vai pedir de novo? Seu pedido está aqui")); assertFalse(c("Pedido entregue")); assertFalse(c("Pedido cancelado")); assertFalse(c("Novidades da semana"))
        assertFalse("comida não entra na corrida", c("Seu pedido chega em 8 min", noventaENove, Assunto.CORRIDA)); assertFalse(c("Seu pedido", "com.whatsapp"))
    }
    @Test fun andamentoEscrito() {
        for ((s, e) in listOf("Enviando… 45%" to .45f, "Baixando 3 de 10" to .3f, "Exportando vídeo 12,5 %" to .12f, "Uploading 2 of 4 files" to .5f)) assertEquals(s, e, Leitura.fracaoDita(s)!!, .001f)
        for (s in listOf("Carregando: 80%", "Bateria em 45%", "Enviando", "Enviando 3,5 de 10 MB", "Baixando 12 de 5", "Processando 30 de 12/2026", "Enviando 450%")) assertNull(s, Leitura.fracaoDita(s))
        assertNull(Item("n", Tipo.PROGRESSO, progresso = .4f, dito = true, privado = true).visto().progresso)
    }
    @Test fun mercadoLivreAnotado() = assertTrue(Anotado.conhecido("com.mercadolibre"))
}
