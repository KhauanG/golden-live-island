package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

class AppsTest {
    private val s = 1_700_000_000_000L
    private fun v(vararg f: Pair<Int, Long>, minha: Boolean = false) = Vista(f.map { it.first }.hashCode(), f.last().second, minha, f.map { it.first * 31 + it.second.hashCode() })
    private fun nova(a: Vista, b: Vista, umaVez: Boolean = false) = Regras.novidade(a, b, umaVez)

    @Test fun mensagemEscondidaPeloAndroidNaoEMinha() {
        assertFalse(Regras.minha(true, "", null, "", null)); assertFalse(Regras.minha(true, null, null, null, null)); assertFalse(Regras.minha(true, "Ana", null, "Ana", "eu"))
        assertTrue(Regras.minha(false, null, null, "Você", null)); assertTrue(Regras.minha(true, "Você", "eu", "Você", "eu")) }
    @Test fun duasNoMesmoSegundo() { assertTrue(nova(v(1 to s), v(1 to s, 1 to s))); assertTrue(nova(v(1 to s), v(1 to s, 2 to s))); assertFalse("reposta", nova(v(1 to s, 1 to s), v(1 to s, 1 to s)))
        assertFalse("o app pediu silêncio", nova(v(1 to s), v(1 to s, 1 to s), true)) }
    @Test fun atrasadaConta() = assertTrue(nova(v(1 to s), v(1 to s, 2 to s - 60_000)))
    @Test fun apagadaNaoConta() { assertFalse(nova(v(1 to s, 1 to s + 1000), v(1 to s))); assertFalse("só a última na lista", nova(v(1 to s + 1000), v(1 to s))) }
    @Test fun antigaQueVoltaAoTopoDaListaNaoConta() { assertFalse(nova(v(2 to s - 1000, 3 to s), v(1 to s - 2000, 3 to s))); assertFalse(nova(v(9 to s, minha = true), v(1 to s - 2000, 9 to s))) }
    @Test fun relogioAdiantadoDeQuemRespondeu() { val eu = v(1 to s, 9 to s + 10_400, minha = true); assertTrue(nova(eu, v(1 to s, 9 to s + 10_400, 1 to s + 10_000))); assertTrue(nova(eu, v(1 to s + 10_000))); assertFalse(nova(eu, v(1 to s))) }
    @Test fun textoRepetido() { val a = Vista(1, em = s); assertTrue(nova(a, Vista(1, em = s + 20_000))); assertFalse("só completou a mesma", nova(a, Vista(1, em = s + 900))); assertFalse(nova(a, Vista(1, em = s + 20_000), true)); assertFalse("calada pelo app", Regras.novidade(a, Vista(1, em = s + 20_000), false, true)) }
    @Test fun voltouComOutroTexto() { val a = Vista(1, em = s, saiu = true); assertTrue(nova(a, Vista(2, em = s + 100), true)); assertFalse(nova(a, Vista(1, em = s + 100), true)); assertFalse(nova(a.copy(saiu = false), Vista(2, em = s + 100), true)) }
    @Test fun mensagemNovaNuncaPassaPorRepetida() {
        val a = Vista(1, 1000, falas = listOf(11, 12)); fun n(hora: Long, vararg f: Int, m: Int = 2) = Regras.novidade(a, Vista(m, hora, falas = f.toList()), avisaUmaVez = true)
        assertTrue("mesma hora, outra mensagem, app pede para tocar uma vez", n(1000, 11, 12, 13)); assertTrue("lista curta que anda", n(1000, 12, 13))
        assertFalse("republicada igual", n(1000, 11, 12, m = 1)); assertFalse("a última foi apagada", n(900, 11))
        assertTrue("conversa sem lista", Regras.novidade(Vista(1), Vista(2), true, conversa = true)); assertFalse("igual", Regras.novidade(Vista(1), Vista(1), true, conversa = true)); assertFalse("contador de outro app", Regras.novidade(Vista(1), Vista(2), true))
    }
    @Test fun conversaRepublicadaOcupaUmaLinha() {
        Chegadas.limpar(); repeat(6) { Chegadas.por("n:a", "w", Chegadas.repetida(1000L + it, 3)); Chegadas.por("n:b", "w", Chegadas.repetida(0, 0)) }
        assertEquals(2, Chegadas.lista().size); Chegadas.limpar()
    }
    @Test fun mapaSemCategoriaAindaEhRota() {
        fun n(t: String, vararg b: String) = Regras.navegando(t, b.toList())
        assertTrue(n("290 m Vire à esquerda na Av. Brasil")); assertTrue(n("Av. Brasil", "Sair da navegação")); assertTrue(n("12 min · 4,5 km · Chegada às 19:58")); assertFalse("só o Sair não diz que há rota", n("Rua A", "Sair")); assertTrue("já era rota", Regras.navegando("Rua A", listOf("Sair"), true))
        assertFalse(n("Compartilhando local com Ana por 15 min")); assertFalse(n("Baixando mapa off-line 15 MB")); assertFalse(n("Como foi? Avalie o Restaurante Saída Sul")); assertFalse(n("Trânsito leve em casa"))
        assertTrue(Regras.deMapa("com.google.android.apps.maps")); assertFalse(Regras.deMapa("com.whatsapp"))
    }
    /** Formato real do Google Maps no S25: distância no título, rua no texto, resumo da viagem no subtexto. */
    @Test fun rotaRealDoMapsAvisaUmaVezPorCurva() {
        var antes: Item? = null; var avisada = false
        fun le(d: String, rua: String): Boolean { val i = Vivos.completar(Item("n", Tipo.VIVO, d, rua, pacote = "com.google.android.apps.maps"), "navigation", "9 min · 2,1 km · Chegada: 19:58", emptyList())
            assertEquals(Assunto.ROTA, i.assunto); assertEquals(d, i.curto); assertEquals(rua, i.titulo); assertTrue(i.chegada, "19:58" in i.chegada); assertTrue("deitado no carro", Regras.importa(i))
            val (p, c) = Vivos.curva(antes?.titulo, i, avisada); antes = i; avisada = p; return c }
        assertFalse(le("1,2 km", "Av. Paranapanema")); assertFalse(le("650 m", "Av. Paranapanema")); assertTrue(le("290 m", "Av. Paranapanema")); assertFalse(le("90 m", "Av. Paranapanema")); assertFalse(le("9 m", "Av. Paranapanema"))
        assertTrue("curva seguinte já perto", le("120 m", "Rua São Paulo")); assertFalse(le("40 m", "Rua São Paulo")); assertFalse(le("999 m", "R. Paranaguá")); assertTrue(le("280 m", "R. Paranaguá"))
        assertFalse(Regras.importa(Item("n", Tipo.VIVO, pacote = "br.com.brainweb.ifood", assunto = Assunto.ENTREGA)))
    }
    /** WhatsApp pedindo para tocar só uma vez: a hora da mensagem nova pode ser menor que a da última lida. */
    @Test fun mensagemNovaComHoraMenor() {
        fun n(antes: Vista, hora: Long, vararg f: Int) = Regras.novidade(antes, Vista(9, hora, falas = f.toList()), avisaUmaVez = true, conversa = true)
        val dela = Vista(1, 1000, falas = listOf(11, 12)); val minha = Vista(1, 1400, minha = true, falas = listOf(11, 12))
        assertTrue("atrasada", n(dela, 940, 11, 12, 13)); assertTrue("celular adiantado", n(minha, 1000, 11, 12, 13)); assertTrue("só veio a última", n(minha, 1000, 13))
        assertFalse("apagada", n(dela, 900, 11)); assertFalse("apagada, sobrou uma que não estava", n(dela, 900, 10)); assertFalse("resposta retirada", n(minha, 900, 11)); assertFalse("reposta igual", n(dela, 1000, 11, 12))
    }
}
