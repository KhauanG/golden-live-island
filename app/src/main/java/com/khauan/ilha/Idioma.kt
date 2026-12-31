package com.khauan.ilha

import java.util.Locale

/** O nome do app para quem usa. Muda num lugar só: `nomeDoApp`, em app/build.gradle.kts. */
const val NOME = BuildConfig.NOME

object Idioma {
    /** Português para quem usa o celular em português; inglês para todos os outros. */
    @Volatile var ingles = !portugues(Locale.getDefault()); private set
    fun portugues(l: Locale) = l.language == "pt"
    /** O idioma do celular pode mudar com a ilha viva. */
    fun conferir(l: Locale = Locale.getDefault()) { ingles = !portugues(l) }
}
fun tr(pt: String, en: String) = if (Idioma.ingles) en else pt
