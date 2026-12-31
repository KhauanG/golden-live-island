package com.khauan.ilha

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Os botões do Experimentar: o que a pessoa aperta aparece na hora, com qualquer coisa na ilha. */
class TestesTest {
    private lateinit var s: IslandService
    private val msg = Item("t:n", Tipo.NOTIFICACAO, "Ilha"); private val carga = Item("t:c", Tipo.CARGA); private val relogio = Item(Aparelhos.CHAVE, Tipo.APARELHO, modelo = "WATCH7"); private val fones = relogio.copy(modelo = "BUDS_FE")
    private val visto get() = Central.aviso.value ?: Regras.arranjar(Central.continuos.value.values, Central.preferida.value).principal
    @Before fun liga() { s = IslandService(); IslandService.ativo = s; limpa() }
    @After fun solta() { limpa(); IslandService.ativo = null }
    private fun limpa() { Central.esquecerFila(); s.estado.expandida = false; s.estado.chamadaMenor = null; Central.continuos.value = emptyMap(); Central.aviso.value = null; Central.preferida.value = null; Escondidas.mostrar() }

    @Test fun qualquerTesteDepoisDeQualquerOutro() { val l = listOf(msg, carga, relogio, fones, Item("s:som", Tipo.SOM), Item("t:p", Tipo.VIVO))
        for (a in l) for (b in l) for (c in l) { limpa(); Central.avisar(a); Central.testar(b); assertEquals(b, visto); Central.testar(c); assertEquals("$a $b $c", c, visto); Central.fecharAviso(); assertNull("nada volta depois", visto) } }
    @Test fun cartaoAbertoDaLugar() { Central.testar(msg); s.estado.aberto = msg.chave; s.estado.expandida = true; Central.testar(carga); assertFalse(s.estado.expandida); assertEquals(carga, visto) }
    @Test fun atividadePedidaVemParaAFrente() {
        val timer = Item(Relogio.TIMER, Tipo.TIMER); val crono = Item(Relogio.CRONO, Tipo.CRONOMETRO); val luz = Item("lanterna", Tipo.LANTERNA)
        Central.por(timer); Central.testar(msg); Central.trazer(crono.chave); Central.por(crono); assertEquals(crono, visto)
        Central.trazer(luz.chave); assertNotNull("enquanto ela não acende, fica o que havia", visto); Central.por(luz); assertEquals(luz, visto)
        Escondidas.esconder(timer); Central.trazer(timer.chave); assertEquals(timer, visto); assertTrue(Escondidas.marcas.value.isEmpty())
    }
    @Test fun chamadaTocandoContinuaNaFrente() { val lig = Item("n:lig", Tipo.CHAMADA, chamando = true); Central.por(lig); Central.testar(carga); assertEquals(lig, visto) }
    @Test fun chamadaPequenaSoltaAMensagem() { val mae = Item("n:a", Tipo.NOTIFICACAO, "Mãe"); Central.avisar(mae); Central.por(Item("n:lig", Tipo.CHAMADA, chamando = true)); assertNull("o telefone cobriu", Central.aviso.value)
        s.estado.chamadaMenor = "n:lig"; s.recolher(); assertEquals(mae, Central.aviso.value) }
}
