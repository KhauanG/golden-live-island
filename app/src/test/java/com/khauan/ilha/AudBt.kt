package com.khauan.ilha
import org.junit.Assert.*
import org.junit.Test
class AudBtTest {
    private val fone = Lido("AA", "Galaxy Buds FE", Modelo3D.BUDS_FE, true, 80, true); private val rel = Lido("BB", "Galaxy Watch7", Modelo3D.WATCH7, false, -1, true); private val t0 = 1_000_000L
    @Test fun relogioDormindo() { // caiu, o celular dormiu antes de 1,5 s acordado, voltou 30 min depois
        val v = Vinculos(); v.semear(listOf(rel)); v.caiu("BB", t0); v.conectou(rel, t0 + 1_800_000); assertTrue("cartao", v.anunciar("BB", rel.nome, t0 + 1_800_000, 120_000)) }
    @Test fun avisoVelho() { val v = Vinculos(); v.semear(listOf(rel)); v.caiu("BB", t0); assertNull("aviso 30 min depois", v.confirmar("BB", t0 + 1_800_000)) }
    @Test fun bateriaVelha() { val v = Vinculos(); v.semear(listOf(fone)); v.bateria("AA", 18); v.caiu("AA", t0); v.confirmar("AA", t0 + 1500); v.conectou(fone.copy(bateria = -1)); assertNull("fraca velha", v.fraca()) }
    @Test fun umLado() { val v = Vinculos(); v.semear(listOf(fone, fone.copy(id = "AB"))); v.caiu("AB", t0); assertNull("um lado", v.confirmar("AB", t0 + 1500)) }
    @Test fun ladoVolta() { val v = Vinculos(); v.semear(listOf(fone, fone.copy(id = "AB"))); v.caiu("AB", t0); v.confirmar("AB", t0 + 1500); v.conectou(fone.copy(id = "AB")); assertFalse("repetido", v.anunciar("AB", fone.nome, t0 + 60_000, 0)) }
}
