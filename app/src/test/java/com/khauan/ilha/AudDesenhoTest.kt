package com.khauan.ilha
import org.junit.Test
import org.junit.Assert.*
class AudDesenhoTest {
    @Test fun curta() { val p = Prefs(); val s = StringBuilder()
        for ((t, x) in listOf("Ana" to "Oi", "Mãe" to "Chegou?", "Pai" to "Ok", "Mariana" to "Oi", "João" to "Você vem hoje?")) for (cam in listOf(24f, 27f, 33f)) {
            val i = Item("n", Tipo.NOTIFICACAO, t, x); val l = lado(i, p); val n = (p.largura * .62f + 2 * l).coerceAtLeast(p.largura.toFloat())
            val (j, _) = Regras.encaixe(100f, 100f, n, cam / 2 + 3 + 32 * .32f + 32, 0f); val esq = j / 2 - cam / 2 - 2
            s.append("$t/$x cam=$cam lado=$l pilula=$j esq=$esq justo=${esq < 74f} novo=${esq < minOf(74f, l + 8f)}\n") }
        println(s) }
    @Test fun passo() { fun i(t: String) = mapOf("e" to Item("e", Tipo.VIVO, "Rappi", t, nomeApp = "Rappi", assunto = Assunto.ENTREGA))
        val a = i("Recebemos tudo"); val b = i("Separando itens"); assertNotEquals(Vivos.passo(a["e"]!!), Vivos.passo(b["e"]!!)); assertFalse(Regras.mesmaPilula(a, b)); assertTrue(Regras.mesmaPilula(a, a)) }
}
