package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

class AlturasTest {
    private fun m(t: String, f: Forma = Forma.AVISO) = Alturas.modelo(Item("n", Tipo.NOTIFICACAO, "Ana", t), f, false, 1f)
    @Test fun mesmoFeitioMesmaAltura() { Alturas.limpar(); Alturas.guardar(m("Oi"), 86f); assertEquals(86f, Alturas.palpite(m("Tudo bem?"))) }
    @Test fun feitioDiferenteNaoServe() { Alturas.limpar(); Alturas.guardar(m("Oi"), 86f); assertNull(Alturas.palpite(m("Oi, tudo bem? ".repeat(9)))); assertNull(Alturas.palpite(m("Oi", Forma.EXPANDIDA)))
        assertNull("letra maior", Alturas.palpite(Alturas.modelo(Item("n", Tipo.NOTIFICACAO, "Ana", "Oi"), Forma.AVISO, false, 1.3f))) }
    @Test fun naoCresceSemFim() { Alturas.limpar(); Alturas.guardar("velho", 1f); repeat(60) { Alturas.guardar("m$it", 5f) }; assertNull(Alturas.palpite("velho")); assertEquals(5f, Alturas.palpite("m59")); Alturas.guardar("zero", 0f); assertNull(Alturas.palpite("zero")) }
    @Test fun naoGuardaTexto() = assertFalse(m("segredo").contains("segredo"))
}
