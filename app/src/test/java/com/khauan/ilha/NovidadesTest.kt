package com.khauan.ilha

import org.junit.Assert.*
import org.junit.Test

class NovidadesTest {
    private val r = "dono/ilha"
    private fun json(url: String = "https://github.com/dono/ilha/releases/download/v2.3/app.apk", extra: String = "", tag: String = "v2.3", tam: Long = 1000) =
        """{"tag_name":"$tag","body":"oi",$extra"assets":[{"name":"fonte.zip","size":3,"browser_download_url":"https://github.com/dono/ilha/releases/download/v2.3/fonte.zip"},{"name":"app.apk","size":$tam,"digest":"sha256:ABCD","browser_download_url":"$url"}]}"""
    @Test fun compara() {
        assertTrue(Versoes.maisNova("2.10", "2.9")); assertTrue(Versoes.maisNova("v2.2.1", "2.2")); assertTrue(Versoes.maisNova("3", "2.9.9"))
        assertFalse(Versoes.maisNova("2.2", "2.2.0")); assertFalse(Versoes.maisNova("2.1", "2.2")); assertFalse(Versoes.maisNova("nova", "2.2"))
    }
    @Test fun leAVersao() { val v = Versoes.ler(json(), r)!!; assertEquals("2.3", v.nome); assertEquals("abcd", v.sha256); assertEquals(1000, v.tamanho) }
    @Test fun recusaOQueNaoEDaqui() {
        assertNull(Versoes.ler(json("https://github.com/outro/ilha/releases/download/v2.3/app.apk"), r))
        assertNull(Versoes.ler(json("http://github.com/dono/ilha/releases/download/v2.3/app.apk"), r))
        assertNull(Versoes.ler(json("https://github.com/dono/ilha/releases/download/../../x/app.apk"), r))
        assertNull(Versoes.ler(json(extra = "\"prerelease\":true,"), r)); assertNull(Versoes.ler(json(tam = Versoes.MAXIMO + 1), r)); assertNull(Versoes.ler(json(tag = "teste"), r))
        assertNull(Versoes.ler("{}", r)); assertNull(Versoes.ler("<html>", r))
    }
    @Test fun notasNoIdioma() {
        val c = "## English\n- **Fast**\n### Fixes\n- [Link](http://x)\n\n## Português\r\n- Rápida"
        assertEquals("• Rápida", Versoes.notas(c, false)); assertEquals("• Fast\nFixes\n• Link", Versoes.notas(c, true)); assertEquals("• só isto", Versoes.notas("- só isto", true))
    }
    @Test fun umaVezPorDia() { assertFalse(Versoes.naHora(Versoes.DIA, 1)); assertTrue(Versoes.naHora(Versoes.DIA + 1, 1)); assertTrue(Versoes.naHora(5, 10)) }
    @Test fun idioma() {
        assertTrue(Idioma.portugues(java.util.Locale.forLanguageTag("pt-PT"))); assertFalse(Idioma.portugues(java.util.Locale.forLanguageTag("es-MX")))
        try { Idioma.conferir(java.util.Locale.US); assertEquals("Size and position", Tela.FORMATO.nome); assertEquals("Shown on the island", Chegadas.APARECEU) } finally { Idioma.conferir(java.util.Locale.forLanguageTag("pt-BR")) }
        assertEquals("Apareceu na ilha", Chegadas.APARECEU)
    }
    @Test fun cameraNoCanto() { assertTrue(Regras.noMeio(0f, 360f)); assertTrue(Regras.noMeio(-40f, 411f)); assertFalse(Regras.noMeio(-160f, 411f)); assertFalse(Regras.noMeio(160f, 411f)) }
}
