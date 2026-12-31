package com.khauan.ilha

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** As contas do movimento e das medidas do desenho. Nada aqui depende da tela: tudo tem teste. */
object Movimento {
    /** Quanto a mola freia. 1 não passa do alvo; [quique] é o quanto ela pode balançar com a elasticidade no padrão, 60. */
    fun freio(quique: Float, elastico: Int, parado: Boolean) = if (parado) 1f else (1f - quique * elastico / 60f).coerceIn(.6f, 1f)
    /**
     * Por quanto a duração de cada movimento é multiplicada. A Velocidade dos ajustes entra aqui, e só aqui: assim vale por igual para molas, desfoques e
     * esmaecidos. [sistema] é a escala do Android: zero, "Remover animações", manda em qualquer ritmo.
     */
    fun escala(sistema: Float, p: Prefs) = if (sistema <= 0f) 0f else when (p.ritmo) { Ritmo.NATURAL -> 1f; Ritmo.AGIL -> .75f; Ritmo.SISTEMA -> sistema } * 100f / p.velocidade
    /** Mola entre os ícones da barra. Eles não esperam: com a Velocidade no mínimo ela ainda corre, e no máximo não vira um salto. */
    fun rigidezBarra(velocidade: Int): Float { val v2 = (velocidade / 100f).let { it * it }; return (1200f * v2).coerceIn(900f, 3600f) / v2 }
    /** Quanto mais longe o dedo, menos anda; nunca passa de [max]. */
    fun borracha(d: Float, max: Float) = sign(d) * max * (1f - 1f / (abs(d) / max + 1f))
    /** Para onde o número anda: 1 sobe, -1 desce. Sem número dos dois lados, sobe. */
    fun sentido(de: String, para: String): Int { val a = PRIMEIRO.find(de); val b = PRIMEIRO.find(para); return if (a != null && b != null && b.value.toLong() < a.value.toLong()) -1 else 1 }
    private val PRIMEIRO = Regex("\\d{1,9}")
    /**
     * Na barra de status a pílula nunca pode passar do alvo, nem quando o alvo muda no meio do caminho: a velocidade herdada é zerada se
     * aponta para o lado errado e limitada ao que uma mola sem balanço absorve antes de chegar.
     */
    fun segura(valor: Float, alvo: Float, vel: Float, rigidez: Float): Float {
        val d = alvo - valor
        return if (d == 0f || vel * d <= 0f) 0f else sign(d) * min(abs(vel), sqrt(rigidez) * abs(d))
    }
    /** Raio do canto em cada altura: pílula redonda até [pilula], depois o do cartão. Segue a altura, sem animação própria. */
    fun canto(alt: Float, pilula: Float, raio: Float) = min(alt / 2, maxOf(raio, pilula - alt / 2))
    /** O gesto vale pela distância ou por ser um peteleco: curto, rápido e ainda indo para o mesmo lado. Em dp e dp por segundo. */
    fun passou(d: Float, vel: Float, lim: Float = 22f) = abs(d) > lim || abs(d) > 6f && abs(vel) > 400f && d * vel > 0

    /** Largura aproximada de um texto seminegrito, em dp. Não mede a fonte de verdade: serve para reservar o lugar, e o texto ainda se ajusta. */
    fun larguraTexto(s: String, tam: Float): Float = tam * s.sumOf { c -> when {
        c.isDigit() -> .59; c == ' ' -> .26; c in "iIlj.,:;'|!" -> .29; c in "mwMW%@" -> .88; c.isUpperCase() -> .68; c in "frt-()" -> .38; else -> .57
    } }.toFloat()

    const val ANTERIOR = -1; const val PROXIMA = -2; const val TOCAR = -3; const val VOLTA = -4; const val AVANCA = -5
    /**
     * Os cinco lugares da linha do player. O que o player não aceita cede o lugar aos botões próprios dele, e os que sobram vão para as pontas.
     * [guarda]: lugar que o player pediu vazio (1 anterior, 2 próxima), para nada trocar embaixo do dedo no fim da fila. [busca]: sem faixa para onde ir, os dois lados voltam e avançam 10 segundos.
     */
    fun linha(anterior: Boolean, proxima: Boolean, proprios: Int, busca: Boolean = false, guarda: Int = 0): List<Int?> {
        var k = 0; fun outro() = if (k < proprios) k++ else null
        val so = busca && !anterior && !proxima; val par = so && (proprios < 2 || guarda == 3) // um botão próprio sozinho vai para a ponta, e o par fica inteiro
        fun lado(tem: Boolean, faixa: Int, bit: Int, dez: Int) = if (tem) faixa else if (par) dez else if (guarda and bit != 0) dez.takeIf { so } else outro() ?: dez.takeIf { busca }
        val e = lado(anterior, ANTERIOR, 1, VOLTA); val d = lado(proxima, PROXIMA, 2, AVANCA)
        return listOf(outro(), e, TOCAR, d, outro())
    }
    /** Entrega ou corrida que o app parou de atualizar. Encomenda passa horas parada e rota atualiza sempre: as duas ficam de fora. */
    fun parada(i: Item, ha: Long): String? = if (i.concluido || i.assunto != Assunto.ENTREGA && i.assunto != Assunto.CORRIDA || ha < 20 * 60_000L) null else tr("Sem novidade há ${Vivos.minutos(ha, false)}", "No update for ${Vivos.minutos(ha, false)}")
}

/** O que um botão de notificação faz, lido no texto dele. */
enum class Papel { PARAR, SONECA, MUDO, SOM, ALTO, OUTRO;
    companion object {
        private val DESMUTA = Regex("""\bunmute\b|(?<!des)\b(re)?ativar (o )?(som|microfone|audio)|desativar (o )?mudo""")
        private val MUTA = Regex("""\bmudo\b|\bmut(e|ar)\b|silenciar|desativar (o )?(som|microfone|audio)""")
        private val VIVA = Regex("""viva[- ]?voz|alto[- ]?falante|\bspeaker\b""")
        private val ADIA = Regex("""soneca|\badiar\b|snooze|cochilo""")
        private val PARA = Regex("""\bparar\b|dispensar|descartar|encerrar|finalizar|desativar|desligar|\bstop\b|dismiss|turn off""")
        private val ACENTO = Regex("\\p{Mn}+")
        fun de(texto: String): Papel { val t = ACENTO.replace(java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD), "").lowercase()
            return when { DESMUTA.containsMatchIn(t) -> SOM; MUTA.containsMatchIn(t) -> MUDO; VIVA.containsMatchIn(t) -> ALTO; ADIA.containsMatchIn(t) -> SONECA; PARA.containsMatchIn(t) -> PARAR; else -> OUTRO } }
    }
}

/**
 * Atividades que a pessoa tirou da ilha com o dedo. Cada uma guarda como estava: se muda de verdade (etapa nova, mensagem nova, o fim),
 * a marca deixa de conferir e ela volta sozinha. O que toca nunca se esconde.
 */
object Escondidas {
    val marcas = MutableStateFlow<Map<String, String>>(emptyMap())
    fun marca(i: Item) = when {
        i.concluido -> "fim"
        i.tipo == Tipo.RECADO -> i.titulo + "\n" + i.texto
        i.assunto == Assunto.ENTREGA || i.assunto == Assunto.ENCOMENDA || i.assunto == Assunto.CORRIDA -> Vivos.passo(i)
        else -> ""
    }
    fun fora(i: Item, m: Map<String, String>) = !i.chamando && m[i.chave] == marca(i)
    fun esconder(i: Item) { if (!i.chamando) marcas.update { it + (i.chave to marca(i)) } }
    fun mostrar() { marcas.value = emptyMap() }
    fun esquecer(chave: String) { marcas.update { if (chave in it) it - chave else it } }
}

/** Ícones que já fizeram a entrada: fechar um cartão ou terminar um aviso não repete o giro de quem já estava ali. Só na linha principal. */
object Entradas {
    private val v = LinkedHashSet<String>()
    /** Verdadeiro uma vez por [k], que começa pela chave da atividade. */
    fun nova(k: String): Boolean { if (v.size >= 40 && k !in v) v.remove(v.first()); return v.add(k) }
    fun esquecer(chave: String) { v.removeAll { it.startsWith("$chave|") } }
}

/**
 * Altura que cada feitio de cartão teve da última vez. O primeiro quadro de um cartão novo ainda não foi medido: sem o palpite ele parte para a altura
 * do cartão anterior, de outro assunto, e corrige no meio do movimento. A medida de verdade sempre manda; aqui não fica texto nenhum.
 */
object Alturas {
    private const val MAX = 48
    private val m = object : LinkedHashMap<String, Float>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Float>?) = size > MAX }
    fun modelo(i: Item, f: Forma, deitado: Boolean, letra: Float): String = "$f|${i.tipo}|${i.assunto}|${i.botoes.size.coerceAtMost(4)}|${linhas(i.titulo, 28)}${if (f == Forma.EXPANDIDA && Conversa.tem(i.conversa)) conversa(i, deitado, letra) else linhas(i.texto, 38).toString()}|${i.progresso != null}${i.capa != null}${i.chegada.isEmpty()}${i.medidas.size}|$deitado|$letra"
    /** Linhas de cada mensagem, onde há nome, e o formato da foto que já abriu: antes disso ela não ocupa lugar. */
    private fun conversa(i: Item, deitado: Boolean, letra: Float): String { val foto = i.conversa.firstOrNull { it.foto.isNotEmpty() }?.foto
        return Conversa.cabem(i.conversa, i.grupo.isNotEmpty(), Conversa.espaco(deitado, false, foto != null, letra), letra).joinToString("", "c") { "${it.max}" + if (it.nome.isEmpty()) "" else "n" } + (foto?.let(Fotos::formato)?.let { "f" + (it * 10).toInt().coerceAtLeast(14) } ?: "") }
    private fun linhas(s: String, cabe: Int) = (s.length + cabe - 1).div(cabe).coerceAtMost(6)
    fun palpite(modelo: String): Float? = m[modelo]
    fun guardar(modelo: String, v: Float) { if (v > 0f) m[modelo] = v }
    fun limpar() = m.clear()
}

/** O ritmo que a janela da ilha entrega ao Compose, no lugar da escala do Android. Lido a cada quadro: um ajuste novo vale na hora. */
class Compasso(private val c: android.content.Context) : androidx.compose.ui.MotionDurationScale {
    private val sistema = androidx.compose.runtime.mutableFloatStateOf(1f)
    override val scaleFactor get() = Movimento.escala(sistema.floatValue, Ajustes.atual)
    fun ler() { sistema.floatValue = android.provider.Settings.Global.getFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
}
