package com.khauan.ilha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Bundle

/** A barra oficial do Android 16 (ProgressStyle) e a da Samsung, lidas dos dados da notificação. */
object Trilhos {
    /** Cores de sentido do Android 17: 1 informação, 2 seguro, 3 atenção, 4 perigo. */
    private fun corDe(sentido: Int) = when (sentido) { 1 -> 0xFF0A84FF.toInt(); 2 -> 0xFF30D158.toInt(); 3 -> 0xFFFFD60A.toInt(); 4 -> 0xFFFF453A.toInt(); else -> 0 }
    private fun luz(c: Int): Double { fun f(v: Int) = (v / 255.0).let { if (it <= .04045) it / 12.92 else Math.pow((it + .055) / 1.055, 2.4) }
        return .2126 * f(c shr 16 and 255) + .7152 * f(c shr 8 and 255) + .0722 * f(c and 255) }
    /** Cor que se lê sobre o preto (contraste de pelo menos 3 para 1; para texto, [alvo] de .175 dá 4,5): a escura demais é clareada, a transparente vira 0, "use a da atividade". */
    fun legivel(c: Int, alvo: Double = .1): Int {
        if (c ushr 24 < 0x40) return 0
        var r = c or 0xFF000000.toInt()
        fun s(d: Int) = (r shr d and 255).let { it + (255 - it) / 6 + 1 }.coerceAtMost(255)
        repeat(12) { if (luz(r) >= alvo) return r; r = 0xFF000000.toInt() or (s(16) shl 16) or (s(8) shl 8) or s(0) }
        return r
    }
    private fun cor(c: Int, sentido: Int) = if (c ushr 24 != 0) legivel(c) else corDe(sentido)

    /**
     * Trecho = (comprimento, cor, sentido); ponto = (posição, cor, sentido). Mesmos limites do sistema: até 10 trechos e 4 pontos, nenhum nas pontas.
     * Devolve vazio quando a barra é lisa: aí vale o desenho de sempre.
     */
    fun montar(tr: List<Triple<Int, Int, Int>>, pt: List<Triple<Int, Int, Int>>): Pair<List<Trecho>, List<Trecho>> {
        val bons = tr.filter { it.first > 0 }; val soma = bons.sumOf { it.first.toLong() }; val certa = soma in 1..Int.MAX_VALUE.toLong()
        val total = if (certa) soma else 100L; var a = 0L
        val t = if (!certa) emptyList() else bons.map { (l, c, s) -> val de = a; a += l; Trecho(de.toFloat() / total, a.toFloat() / total, cor(c, s)) }
            .let { l -> if (l.size > 10) listOf(Trecho(0f, 1f, l.map { it.cor }.distinct().singleOrNull() ?: 0)) else l }
        val p = pt.filter { it.first > 0 && it.first < total }.take(4).map { (o, c, s) -> (o.toFloat() / total).let { Trecho(it, it, cor(c, s)) } }.sortedBy { it.ini }
        return (if (t.size == 1 && t[0].cor == 0) emptyList() else t) to p
    }
    /** Na Samsung cada trecho diz onde começa, de 0 a 1. */
    fun daSamsung(l: List<Pair<Float, Int>>): List<Trecho> {
        val o = l.filter { it.first.isFinite() }.map { it.first.coerceIn(0f, 1f) to it.second }.sortedBy { it.first }.distinctBy { it.first }.filter { it.first < 1f }.take(10)
        return if (o.size < 2) emptyList() else o.mapIndexed { k, (de, c) -> Trecho(if (k == 0) 0f else de, o.getOrNull(k + 1)?.first ?: 1f, legivel(c)) }
    }
    /** Cor do trecho em que o andamento está: a do trânsito agora, ou a da etapa atual. */
    fun corEm(trechos: List<Trecho>, onde: Float?): Int = if (onde == null) 0 else trechos.firstOrNull { onde <= it.fim }?.cor ?: 0

    fun ler(x: Bundle): Pair<List<Trecho>, List<Trecho>> = runCatching {
        fun l(k: String, medida: String) = androidx.core.os.BundleCompat.getParcelableArrayList(x, k, Bundle::class.java).orEmpty().map { Triple(it.getInt(medida), it.getInt("colorInt"), it.getInt("semanticStyle")) }
        montar(l("android.progressSegments", "length"), l("android.progressPoints", "position"))
    }.getOrDefault(emptyList<Trecho>() to emptyList())
    /** A Samsung não documenta o formato: aceita vetor ou lista, e qualquer surpresa vira barra comum. */
    @Suppress("DEPRECATION")
    fun lerSamsung(x: Bundle): List<Trecho> = runCatching {
        val k = SAMSUNG + "progressSegments"; val v = x.get(k); val l = (v as? Array<*>)?.toList() ?: v as? List<*> ?: return emptyList()
        daSamsung(l.filterIsInstance<Bundle>().map { it.getFloat("$k.segmentStart") to it.getInt("$k.segmentColor") })
    }.getOrDefault(emptyList())

    private val vistos by lazy { android.util.LruCache<String, Bitmap>(24) }
    /** Desenho da barra em até [lado] px, sem deformar. O de recurso fica guardado; imagem igual à de [antes] devolve a de antes, para nada redesenhar. */
    fun icone(c: Context, x: Bundle, k: String, lado: Int, antes: Bitmap?): Bitmap? = runCatching {
        val i = androidx.core.os.BundleCompat.getParcelable(x, k, Icon::class.java) ?: return null
        if (i.type == Icon.TYPE_URI || i.type == Icon.TYPE_URI_ADAPTIVE_BITMAP) return null // travaria a ilha enquanto o outro app não respondesse
        val nome = if (i.type == Icon.TYPE_RESOURCE) "${i.resPackage}:${i.resId}:$lado" else null
        nome?.let(vistos::get)?.let { return it }
        val d = i.loadDrawable(c) ?: return null
        val w = d.intrinsicWidth.coerceAtLeast(1); val h = d.intrinsicHeight.coerceAtLeast(1); val f = lado.toFloat() / maxOf(w, h)
        val b = Bitmap.createBitmap((w * f).toInt().coerceAtLeast(1), (h * f).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, b.width, b.height); d.draw(Canvas(b))
        if (nome != null) { vistos.put(nome, b); b } else antes?.takeIf { it.sameAs(b) } ?: b
    }.getOrNull()
}

/** Os números do MetricStyle, do Android 17: ritmo, distância, tempo. */
object Medidas {
    /** Uma medida lida. Contagem usa [base] ou [parado]; o resto já vem escrito em [valor]. */
    data class Lida(val rotulo: String, val valor: String = "", val base: Long = 0, val desce: Boolean = false, val parado: Long = -1) { val conta get() = base > 0 || parado >= 0 }
    /** [principal]: a que o app escolheu para a ficha, ou nulo se ele pediu nenhuma. */
    data class Todas(val lista: List<Lida> = emptyList(), val principal: Lida? = null) {
        /** Até 3 no cartão. Contagem correndo não cabe num texto parado: diz a hora em que acaba ou começou. A principal, quando conta, já anda na ilha. */
        fun cartao(h24: Boolean = true): List<Medida> = lista.take(3).filter { !(it === principal && it.conta) }
            .map { Medida(it.rotulo, if (it.parado >= 0) Regras.tempo(it.parado) else if (it.base > 0) (if (it.desce) tr("até ", "until ") else tr("desde ", "since ")) + hora(it.base, h24) else it.valor) }.filter { it.valor.isNotBlank() }
        val curto get() = principal?.takeIf { !it.conta }?.let { Regras.curto(it.valor) }.orEmpty()
    }
    private fun formato(h24: Boolean) = java.time.format.DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a")
    private fun hora(ms: Long, h24: Boolean) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).format(formato(h24))

    /** [v] é o valor como o Android 17 grava: "_type" 1 tempo, 2 data, 3 hora, 4 inteiro, 5 decimal, 6 texto. */
    fun uma(rotulo: String, v: Map<String, Any?>, agora: Long, ligado: Long, h24: Boolean): Lida? = runCatching {
        fun n(k: String) = v[k] as? Number
        val m = Lida(rotulo.take(40)); val local = java.util.Locale.getDefault()
        fun comUnidade(s: String) = m.copy(valor = (s + (v["unit"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { if (it == "%") it else " $it" } ?: "")).take(40))
        when (n("_type")?.toInt()) {
            1 -> { val desce = v["countDown"] == true; val parado = n("pausedDuration")?.toLong()
                if (parado != null) m.copy(desce = desce, parado = kotlin.math.abs(parado))
                else Regras.metrica(n("zeroElapsedRealtime")?.toLong(), null, desce, agora, ligado, n("zeroTime")?.toLong())?.let { m.copy(base = it.first, desce = desce) } }
            2 -> n("value")?.let { m.copy(valor = java.time.LocalDate.ofEpochDay(it.toLong()).format(java.time.format.DateTimeFormatter.ofPattern("d MMM", local))) }
            3 -> n("value")?.let { m.copy(valor = java.time.LocalTime.ofSecondOfDay(it.toLong()).format(formato(h24))) }
            4 -> n("value")?.let { comUnidade(java.text.NumberFormat.getIntegerInstance(local).format(it.toLong())) }
            5 -> n("value")?.let { q -> comUnidade(java.text.NumberFormat.getNumberInstance(local).apply { minimumFractionDigits = (n("minDigits")?.toInt() ?: 0).coerceIn(0, 6); maximumFractionDigits = (n("maxDigits")?.toInt() ?: 2).coerceIn(minimumFractionDigits, 6) }.format(q.toDouble())) }
            6 -> v["value"]?.toString()?.takeIf { it.isNotBlank() }?.let(::comUnidade)
            else -> null
        }
    }.getOrNull()
    fun montar(l: List<Lida?>, critica: Int) = Todas(l.filterNotNull(), l.getOrNull(critica))

    @Suppress("DEPRECATION")
    fun ler(c: Context, x: Bundle): Todas = if (!x.containsKey("android.metrics")) Todas() else runCatching {
        val agora = System.currentTimeMillis(); val ligado = android.os.SystemClock.elapsedRealtime(); val h24 = android.text.format.DateFormat.is24HourFormat(c)
        montar(androidx.core.os.BundleCompat.getParcelableArrayList(x, "android.metrics", Bundle::class.java).orEmpty().take(10).map { b -> runCatching {
            b.getBundle("value")?.let { v -> uma(b.getCharSequence("label")?.toString().orEmpty(), v.keySet().associateWith { v.get(it) }, agora, ligado, h24) } }.getOrNull() }, x.getInt("android.metrics.criticalIndex", 0))
    }.getOrDefault(Todas())
}
