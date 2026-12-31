package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

class ChegadaTest {
    /** O que o NotifService faz com cada mensagem nova da mesma notificação: abre ou só atualiza a pílula. */
    private fun abrem(quantas: Int, cada: Long, conversa: Boolean, grupo: Boolean): Int { val l = ArrayDeque<Long>()
        return (1..quantas).count { !(Regras.freia(conversa, grupo) && Regras.rajada(l, it * cada)) } }
    @Test fun umaPessoaAbreSempre() = assertEquals(20, abrem(20, 6_000, conversa = true, grupo = false))
    @Test fun grupoQueNaoParaContinuaAparecendo() { val n = abrem(20, 6_000, conversa = true, grupo = true); assertTrue("abriu $n de 20 em 2 min", n in 9..12) }
    @Test fun appQueMexeNoMesmoAvisoEFreado() = assertEquals(3, abrem(20, 1_000, conversa = false, grupo = false))

    @Test fun etapaDePedidoEsperaComoMensagem() {
        val etapa = Item("p:br.com.brainweb.ifood", Tipo.VIVO)
        assertEquals(Porteiro.Vez.ESPERA, Porteiro.decidir(etapa, null, 0, ocupada = true, toca = false)); assertEquals(Porteiro.Vez.ESPERA, Porteiro.decidir(etapa, null, 0, ocupada = false, toca = true))
        assertEquals(60_000L, Porteiro.validade(etapa)); assertEquals("ao vivo do próprio app segue só na pílula", Porteiro.Vez.FORA, Porteiro.decidir(Item("n:v", Tipo.VIVO), null, 0, ocupada = true, toca = false))
    }
    @Test fun modoSeguroGuardaAUltimaMensagem() {
        val f = Saude::class.java.getDeclaredField("ate").apply { isAccessible = true }
        val r = Saude::class.java.getDeclaredField("repete").apply { isAccessible = true }
        try { f.set(null, Long.MAX_VALUE); r.set(null, true); assertTrue(Saude.seguro)
            Central.avisar(Item("n:a", Tipo.NOTIFICACAO, "Ana")); Central.avisar(Item("n:b", Tipo.NOTIFICACAO, "Bia")); Central.avisar(Item("n:v", Tipo.VIVO)); assertEquals("Bia", Central.retida?.titulo); assertNull(Central.aviso.value)
            Central.tirar("n:b"); assertNull("lida em outro lugar, não volta", Central.retida)
            Central.avisar(Item("n:a", Tipo.NOTIFICACAO, "Ana")); f.set(null, 0L); Central.voltou(); assertNull(Central.retida); assertEquals(Tipo.RECADO, Central.continuos.value["n:a"]?.tipo)
        } finally { f.set(null, 0L); r.set(null, false); Central.tirar("n:a") }
    }
    @Test fun depoisDeUmaQuedaSoAMensagemAindaPassa() {
        val f = Saude::class.java.getDeclaredField("ate").apply { isAccessible = true }
        try { f.set(null, Long.MAX_VALUE); val i = Item("n:a", Tipo.NOTIFICACAO, "Ana", botoes = listOf(Botao("Abrir", null)))
            assertTrue(Saude.deixa(i)); assertTrue("simples, sem botões", Saude.simples(i).botoes.isEmpty()); assertFalse("ao vivo espera", Saude.deixa(Item("n:v", Tipo.VIVO)))
        } finally { f.set(null, 0L) }
    }
    @Test fun registroDizOQueAconteceu() {
        Chegadas.limpar(); Chegadas.por("n:a", "com.whatsapp", Chegadas.PARADA); assertFalse(Chegadas.vista("n:a")); Chegadas.muda("n:a", Chegadas.ESPERA); assertEquals(Chegadas.ESPERA, Chegadas.lista()[0].fim)
        Chegadas.viu("n:a"); assertTrue(Chegadas.vista("n:a")); Chegadas.muda("n:a", Chegadas.CHEIA); assertEquals("já apareceu: não muda mais", Chegadas.APARECEU, Chegadas.lista()[0].fim)
        repeat(40) { Chegadas.por("n:$it", "x", Chegadas.CALADA) }; assertEquals(15, Chegadas.lista().size); assertEquals("n:39", Chegadas.lista()[0].chave); Chegadas.limpar()
        repeat(5) { Chegadas.por("n:r", "x", Chegadas.REPETIDA) }; assertEquals("repetição não enche a lista", 1, Chegadas.lista().size); Chegadas.limpar()
    }
    @Test fun resumoQueSoConta() {
        for (x in listOf("1 nova mensagem", "1 mensagem", "3 mensagens de 2 conversas", "2 new messages", "5 messages from 2 chats", "2 mensajes nuevos")) assertTrue(x, Regras.soConta("WhatsApp", x, "WhatsApp"))
        for (x in listOf("oi", "2 mensagens: Ana: oi", "Você pode ter novas mensagens", "")) assertFalse(x, Regras.soConta("WhatsApp", x, "WhatsApp"))
        assertFalse("tem nome: é uma conversa", Regras.soConta("Ana", "2 mensagens", "WhatsApp"))
    }
}
