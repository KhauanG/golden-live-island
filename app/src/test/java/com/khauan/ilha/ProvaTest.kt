package com.khauan.ilha
import org.junit.Assert.*
import org.junit.Test
class ProvaTest {
    private fun pronta(): IslandService { Central.esquecerFila(); Central.aviso.value = null; Central.continuos.value = emptyMap(); return IslandService().also { IslandService.ativo = it } }
    private fun msg(k: String, t: String = k) = Item(k, Tipo.NOTIFICACAO, t)
    @Test fun lidaVolta() { val s = pronta(); s.estado.expandida = true; s.estado.aberto = "n:x"
        Central.guardar(msg("n:a")); Central.avisar(msg("n:a")); assertNull(Central.aviso.value)
        s.trocar("n:a"); s.recolher(); assertNull("leu e fechou, mas voltou: ${Central.aviso.value?.chave}", Central.aviso.value) }
    @Test fun corrigidaMostraVelha() { val s = pronta(); s.estado.expandida = true; s.estado.aberto = "n:x"
        Central.avisar(msg("n:a", "texto velho")); Central.refrescar(msg("n:a", "Mensagem apagada")); s.recolher(); assertEquals("Mensagem apagada", Central.aviso.value?.titulo) }
    @Test fun chamadaMenorSegura() { val s = pronta(); Central.por(Item("n:c", Tipo.CHAMADA, chamando = true)); s.estado.chamadaMenor = "n:c"
        Central.avisar(msg("n:a")); assertEquals("n:a", Central.aviso.value?.chave) }
    @Test fun fracaComCarregador() { val s = pronta(); s.estado.expandida = true; s.estado.aberto = "n:x"
        Central.avisar(Item("s:fraca", Tipo.FRACA)); Central.tirar("s:fraca"); Central.avisar(Item("s:carga", Tipo.CARGA)); s.recolher(); assertEquals("s:carga", Central.aviso.value?.chave) }
}
