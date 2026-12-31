package com.khauan.ilha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/** Uma mensagem da conversa. [foto] é só o endereço que o app emprestou: a imagem abre quando o cartão abre. */
data class Fala(val quem: String, val texto: String, val minha: Boolean = false, val foto: String = "")

/** O que cabe da conversa no cartão aberto. Só contas, sem nada do Android. */
object Conversa {
    /** Uma mensagem pronta para o desenho: o nome só aparece quando muda quem fala. */
    data class Linha(val fala: Fala, val nome: String, val max: Int)

    /** As últimas quatro, e só a foto mais nova. */
    fun ultimas(l: List<Fala>): List<Fala> { val u = l.filter { it.texto.isNotBlank() || it.foto.isNotEmpty() }.takeLast(4); val f = u.indexOfLast { it.foto.isNotEmpty() }
        return u.mapIndexed { k, x -> x.copy(texto = x.texto.trim().take(300), foto = if (k == f) x.foto else "") } }
    /** Uma mensagem sozinha e sem foto fica como o texto comum do cartão. */
    fun tem(l: List<Fala>) = l.size > 1 || l.any { it.foto.isNotEmpty() }

    /** Altura livre para a conversa, em linhas de texto. Com o teclado aberto ou o celular deitado sobra bem menos. */
    fun espaco(deitado: Boolean, respondendo: Boolean, foto: Boolean, letra: Float) =
        (if (deitado) (if (foto) 3.5f else 6f) else if (respondendo) (if (foto) 5f else 8f) else 15.5f) / letra
    private fun linhas(s: String, letra: Float) = s.split('\n').sumOf { ceil(it.length * letra / 36f).toInt().coerceAtLeast(1) }

    /** Da mais nova para trás, enquanto couber; a mais nova entra sempre e pode ocupar mais linhas. */
    fun cabem(l: List<Fala>, grupo: Boolean, espaco: Float, letra: Float): List<Linha> {
        fun monta(u: List<Fala>) = u.mapIndexed { k, f -> val teto = if (k < u.lastIndex) 2 else if (l.size == 1) 6 else 4
            Linha(f, if (grupo && !f.minha && f.quem != u.getOrNull(k - 1)?.takeIf { !it.minha }?.quem) f.quem else "", linhas(f.texto, letra).coerceAtMost(minOf(teto, espaco.toInt().coerceAtLeast(1)))) }
        fun custo(u: List<Linha>) = u.sumOf { it.max + .35 + if (it.nome.isEmpty()) 0.0 else .9 }
        return (l.size downTo 2).firstNotNullOfOrNull { n -> monta(l.takeLast(n)).takeIf { custo(it) <= espaco } } ?: monta(l.takeLast(1))
    }

    /** Respostas de um toque: as do app, uma do Android e as da pessoa. Só entram as que cabem inteiras em [larg] dp. */
    fun prontas(doApp: List<String>, doSistema: List<String>, minhas: List<String>, larg: Float): List<String> { var sobra = larg
        return (doApp + doSistema.take(if (minhas.isEmpty()) 3 else 1) + minhas).map(String::trim).filter { it.length in 1..40 && '\n' !in it }.distinctBy(String::lowercase)
            .filter { r -> peso(r).let { p -> (p <= sobra).also { cabe -> if (cabe) sobra -= p } } }.take(3) }
    /** Largura de uma resposta com a folga do botão. */
    fun peso(r: String) = Movimento.larguraTexto(r, 13f) + 32f
    /** Dois toques na mesma resposta, ou no enviar, são um envio só. */
    fun repetida(agora: Long, antes: Long) = antes > 0 && agora - antes < 1_200
}

/** Fotos recebidas. Quem entrega a imagem é o outro app, que pode demorar: uma linha só, fora da principal, e nada fica guardado além do formato. */
object Fotos {
    private const val LADO = 720
    private val linha by lazy { linhaUnica().asCoroutineDispatcher() }
    /** Largura sobre altura das que já abriram: ao reabrir o cartão o lugar delas já está reservado. Só a linha principal usa. */
    private val formatos = object : LinkedHashMap<String, Float>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Float>?) = size > 20 }
    fun formato(u: String) = formatos[u]
    fun anotar(u: String, b: Bitmap?) { if (b == null) formatos -= u else formatos[u] = (b.width.toFloat() / b.height).coerceIn(.5f, 2.4f) }
    /** Quantas mensagens trouxeram foto e quantas abriram, para o diagnóstico. */
    var trouxe = 0; var abriu = 0

    /** Quanto dividir a imagem para o lado maior não passar de [LADO]. Acima de 80 milhões de pontos não abre. */
    fun divisor(l: Int, a: Int): Int? = if (l <= 0 || a <= 0 || l.toLong() * a > 80_000_000L) null else (maxOf(l, a) + LADO - 1) / LADO
    suspend fun abrir(c: Context, u: String): Bitmap? = withContext(linha) { runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, Uri.parse(u))) { d, i, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; d.setTargetSampleSize(divisor(i.size.width, i.size.height) ?: error("grande")) }
    }.getOrNull() }
}
