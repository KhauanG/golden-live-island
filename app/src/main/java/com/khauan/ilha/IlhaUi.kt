package com.khauan.ilha

import android.graphics.Bitmap
import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class Forma { OCULTA, REPOUSO, COMPACTA, AVISO, EXPANDIDA, BARRA }

private val VERDE = Color(0xFF30D158); private val VERMELHO = Color(0xFFFF453A); private val LARANJA = Color(0xFFFF9F0A)
/** Texto secundário: acompanha a cor do texto, para ler também sobre fundo claro. */
private val CINZA: Color @Composable get() = LocalTinta.current.copy(.62f)

/** Canto contínuo, como o do iOS; em pílulas vira o arredondado comum. */
class CantoContinuo(private val raio: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { raio.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2)
        val e = 1.528665f * r; val w = size.width; val h = size.height
        if (e * 2 > h || e * 2 > w) return Outline.Rounded(RoundRect(Rect(Offset.Zero, size), CornerRadius(r)))
        val a = 1.088493f * r; val b = .868407f * r; val c = .631494f * r; val d = .074911f * r; val f = .372824f * r; val g = .16906f * r
        return Outline.Generic(Path().apply {
            moveTo(e, 0f); lineTo(w - e, 0f)
            cubicTo(w - a, 0f, w - b, 0f, w - c, d); cubicTo(w - f, g, w - g, f, w - d, c); cubicTo(w, b, w, a, w, e)
            lineTo(w, h - e)
            cubicTo(w, h - a, w, h - b, w - d, h - c); cubicTo(w - g, h - f, w - f, h - g, w - c, h - d); cubicTo(w - b, h, w - a, h, w - e, h)
            lineTo(e, h)
            cubicTo(a, h, b, h, c, h - d); cubicTo(f, h - g, g, h - f, d, h - c); cubicTo(0f, h - b, 0f, h - a, 0f, h - e)
            lineTo(0f, e)
            cubicTo(0f, a, 0f, b, d, c); cubicTo(g, f, f, g, c, d); cubicTo(b, 0f, a, 0f, e, 0f); close()
        })
    }
}

/** [fio]: traço cinza em volta do preto, que sem ele some em cima de um app escuro. */
fun Modifier.fundoIlha(p: Prefs, cor: Int, forma: Shape, fio: Boolean = false): Modifier {
    val c = Color(cor); val o = p.opacidade / 100f
    val base = when (p.visual) {
        Visual.PRETO -> SolidColor(Color.Black)
        Visual.VIDRO -> Brush.verticalGradient(listOf(Color(0xFF3A3A42).copy(o), Color(0xFF0C0C10).copy(o)))
        Visual.VIDRO_ROXO -> Brush.verticalGradient(listOf(Color(0xFF6B45D9).copy(o.coerceAtLeast(.8f)), Color(0xFF1C0D45).copy(o.coerceAtLeast(.8f))))
        Visual.CAPA -> Brush.verticalGradient(listOf(lerpCor(Color.Black, c, .16f), lerpCor(Color.Black, c, .42f)))
        Visual.PROPRIA -> SolidColor(Color(p.cor).copy(o))
    }
    val vidro = p.visual == Visual.VIDRO || p.visual == Visual.VIDRO_ROXO
    return this.then(if (p.brilho) Modifier.shadow(10.dp, forma, ambientColor = c, spotColor = c) else Modifier).clip(forma).background(base)
        .then(if (vidro) Modifier.contorno(Brush.verticalGradient(listOf(Color.White.copy(.5f), Color.White.copy(.06f), Color.White.copy(.22f))), forma)
        else if (p.borda) Modifier.contorno(SolidColor(if (c == Color.White) Color.White.copy(.28f) else c.copy(.55f)), forma)
        else if (fio && p.visual == Visual.PRETO) Modifier.contorno(SolidColor(Color.White.copy(FIO)), forma, 1.5.dp) else Modifier)
}
private const val FIO = .16f
/** Borda de 1 dp por dentro: o corte da forma esconde a outra metade do traço. A borda pronta do Compose refaz uma imagem a cada quadro em forma curva. */
private fun Modifier.contorno(b: Brush, forma: Shape, traco: Dp = 2.dp) = drawWithCache { val o = forma.createOutline(size, layoutDirection, this); val s = Stroke(traco.toPx()); onDrawWithContent { drawContent(); drawOutline(o, b, style = s) } }
private val DIGITO = Regex("[0-9]")
private fun lerpCor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
/** Texto escuro só quando a pessoa escolhe uma cor própria clara. */
private val LocalTinta = compositionLocalOf { Color.White }
private val LocalPoupa = compositionLocalOf { false }
/** Ajusta a cor de cada atividade ao fundo escolhido: escurece sobre claro e clareia sobre o vidro roxo. */
private val LocalCor = compositionLocalOf<(Color) -> Color> { { it } }
/** "Remover animações" do Android. A mola do Compose já obedece; o que conta o tempo por conta própria pergunta aqui. */
@Composable private fun semMovimento(): Boolean { val c = rememberCoroutineScope().coroutineContext; return c[MotionDurationScale]?.scaleFactor == 0f }
/** Bloqueado e com o texto escondido, os números e os desenhos do app também ficam de fora. */
private fun Item.naTrava() = if (!privado) this else visto().copy(medidas = emptyList(), rastreador = null, icInicio = null, icFim = null)
/** A faixa que está tocando. O título não serve: em rádio e em player com letra ele muda no meio da música. */
private val Item.musica get() = faixa.ifEmpty { titulo }
@Composable private fun cor(i: Item) = LocalCor.current(Color(i.cor))
private fun tintaDe(p: Prefs) = if (p.visual == Visual.PROPRIA && p.opacidade > 50 && Color(p.cor).luminance() > .2f) Color.Black else Color.White
private fun ajusteDe(p: Prefs): (Color) -> Color = when {
    tintaDe(p) == Color.Black -> { c -> if (c == Color.White) Color.Black else if (c.luminance() > .18f) lerpCor(c, Color.Black, .5f) else c }
    p.visual == Visual.VIDRO_ROXO -> { c -> lerpCor(c, Color.White, .45f) }
    p.visual == Visual.PROPRIA || p.visual == Visual.CAPA -> { c -> lerpCor(c, Color.White, .2f) }
    else -> { c -> c }
}

@Composable
fun T(s: String, tam: Int, m: Modifier = Modifier, peso: FontWeight = FontWeight.Normal, cor: Color = LocalTinta.current, linhas: Int = 1, alinhar: TextAlign = TextAlign.Start, algarismos: Boolean = false) =
    BasicText(s, m, TextStyle(color = cor, fontSize = tam.sp, fontWeight = peso, textAlign = alinhar, lineHeight = (tam * 1.25f).sp,
        fontFeatureSettings = if (algarismos) "tnum" else null), maxLines = linhas, overflow = TextOverflow.Ellipsis)

@Composable
fun Foto(b: Bitmap?, lado: Dp, raio: Dp, m: Modifier = Modifier, largura: Dp = lado, falta: androidx.compose.ui.graphics.vector.ImageVector = Ic.nota) {
    if (b != null) { val img = remember(b) { b.asImageBitmap() }; Image(img, null, m.size(largura, lado).clip(RoundedCornerShape(raio)), contentScale = ContentScale.Crop) }
    else Box(m.size(lado).clip(RoundedCornerShape(raio)).background(Color(0xFF2C2C2E)), Alignment.Center) { Icone(falta, CINZA, lado * .5f) }
}

@Composable
fun Toque(onClick: () -> Unit, m: Modifier = Modifier, alinhar: Alignment = Alignment.Center, descricao: String? = null, dentro: @Composable BoxScope.() -> Unit) {
    val s = remember { MutableInteractionSource() }; val ap by s.collectIsPressedAsState()
    val e = animateFloatAsState(if (ap) .88f else 1f, spring(.6f, 700f), label = "toque")
    Box(m.graphicsLayer { val v = e.value; scaleX = v; scaleY = v; alpha = (1f - (1f - v) * 2.5f).coerceIn(0f, 1f) }.clickable(s, null, role = Role.Button, onClick = onClick)
        .then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier), alinhar, content = dentro)
}

/** Relógio da ilha: uma atualização por segundo, no segundo cheio, e nenhuma com a tela apagada. Quem lê decide se redesenha ou recompõe. */
@Composable
private fun relogio(ativo: Boolean, passo: Long = 1000): LongState {
    val t = remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (ativo) LaunchedEffect(passo) { while (true) { withFrameMillis { t.longValue = System.currentTimeMillis() }; delay(passo - System.currentTimeMillis() % passo) } }
    return t
}
@Composable fun segundos(ativo: Boolean): Long = relogio(ativo).longValue

/** Tempo correndo. O texto muda só na etapa de desenho: um segundo novo não recalcula nada em volta. */
@Composable
private fun Tempo(i: Item, tam: Int, cor: Color, m: Modifier = Modifier, peso: FontWeight = FontWeight.Normal, curto: Boolean = false, cabe: Dp = Dp.Infinity) {
    val t = relogio(i.pausadoEm < 0 && !Regras.passou(i, System.currentTimeMillis())); val atual by rememberUpdatedState(i); val regua = rememberTextMeasurer(4)
    val texto = { if (Regras.passou(atual, t.longValue)) tr("agora", "now") else Regras.contagem(atual, t.longValue).let { if (curto) Regras.tempoCurto(it) else Regras.tempo(it) } }
    val molde by remember { derivedStateOf { texto().replace(DIGITO, "0") } } // só muda quando muda o número de casas
    val visto by remember(curto) { derivedStateOf { texto() } } // de uma hora em diante o texto muda por minuto, e o desenho também
    val d = LocalDensity.current; val cheio = TextStyle(color = cor, fontSize = tam.sp, fontWeight = peso, fontFeatureSettings = "tnum")
    val larg = regua.measure(molde, cheio, maxLines = 1).size.width; val max = if (cabe == Dp.Infinity) Float.MAX_VALUE else with(d) { cabe.toPx() }
    val est = if (larg <= max) cheio else cheio.copy(fontSize = (tam * max / larg - .2f).coerceAtLeast(8f).sp)
    val sz = regua.measure(molde, est, maxLines = 1).size
    Canvas(m.size(with(d) { sz.width.toDp() }, with(d) { sz.height.toDp() }).graphicsLayer()) { drawText(regua.measure(visto, est, maxLines = 1, softWrap = false)) }
}

/** Onda da música. Econômica: cerca de 10 desenhos por segundo, e 6 depois de um tempo. Fluida: cerca de 30. Parada: um desenho só. Ao pausar, as barras baixam e nada mais se redesenha. */
@Composable
fun Onda(tocando: Boolean, cor: Color, modo: Onda, m: Modifier = Modifier, chave: Any? = null) {
    val real = if (LocalPoupa.current) Onda.PARADA else modo; val fase = remember { mutableFloatStateOf(0f) }
    // De uma faixa para outra a cor passa aos poucos; as barras de fora ficam num tom vizinho.
    val tinta = LocalTinta.current; val meio = animateColorAsState(cor, tween(500), label = "cor"); val beira = animateColorAsState(remember(cor, tinta) { vizinha(cor, tinta) }, tween(500), label = "beira")
    val forca = animateFloatAsState(if (tocando) 1f else 0f, tween(if (real == Onda.PARADA) 0 else 320), label = "onda")
    if (tocando && real != Onda.PARADA) LaunchedEffect(real, chave) {
        var antes = 0L; var ini = 0L
        // Solta por 20 segundos a cada faixa, retomada ou tela que acende; depois a econômica acalma e desenha metade das vezes.
        while (true) {
            var calma = false
            withFrameMillis { if (antes == 0L || it - antes > 1500) ini = it; calma = real != Onda.FLUIDA && it - ini > 20_000
                if (antes != 0L) fase.floatValue += (it - antes).coerceAtMost(200) / 1000f * (if (calma) .7f else 1f); antes = it }
            delay(if (real == Onda.FLUIDA) 24L else if (calma) 150L else 72L)
        }
    }
    Canvas(m.size(20.dp, 16.dp).graphicsLayer()) {
        val n = 5; val l = size.width / (n * 1.75f); val f = fase.floatValue; val v = forca.value
        for (i in 0 until n) {
            // Duas batidas de ritmos diferentes por barra: o desenho não se repete a olho nu.
            val bate = .6f * abs(sin(f * (2.7f + i * .61f) + i * 1.9f)) + .4f * abs(sin(f * (4.3f - i * .37f) + i * .8f))
            val alt = .16f + v * (.08f + .76f * bate) * (if (i == 0 || i == n - 1) .66f else 1f); val hh = (size.height * alt).coerceAtLeast(l)
            drawRoundRect(if (i == 0 || i == n - 1) beira.value else meio.value, Offset(i * l * 1.75f + l * .375f, (size.height - hh) / 2), Size(l, hh), CornerRadius(l / 2))
        }
    }
}

private fun vizinha(c: Color, tinta: Color): Color { val h = FloatArray(3); android.graphics.Color.colorToHSV(c.toArgb(), h); if (h[1] < .08f) return c
    h[0] = (h[0] + 18f) % 360f; return lerpCor(Color(android.graphics.Color.HSVToColor(h)), tinta, .15f) }

/** Um pulso curto a cada poucos segundos, de 0 a 1. Dá vida ao que está acontecendo e deixa a tela parada a maior parte do tempo. */
@Composable
private fun pulso(chave: Any?): FloatState {
    val v = remember { mutableFloatStateOf(1f) }
    if (!LocalPoupa.current) LaunchedEffect(chave) {
        val desde = SystemClock.uptimeMillis()
        while (true) { val ini = withFrameMillis { it }; do { delay(40); withFrameMillis { v.floatValue = ((it - ini) / 900f).coerceAtMost(1f) } } while (v.floatValue < 1f); delay(Regras.respiro(SystemClock.uptimeMillis() - desde)) }
    } else SideEffect { v.floatValue = 1f }
    return v
}
/** O ícone cresce um pouco a cada pulso. */
@Composable
private fun Modifier.respira(chave: Any?): Modifier { val t = pulso(chave); return graphicsLayer { val e = 1f + .16f * sin(t.floatValue * PI.toFloat()); scaleX = e; scaleY = e } }
/** Ponto de "ao vivo", com um anel que se abre em volta. */
@Composable
private fun Vivo(cor: Color, chave: Any?, t: FloatState = pulso(chave)) {
    Canvas(Modifier.size(18.dp).graphicsLayer()) { val f = t.floatValue; drawCircle(cor, 3.5.dp.toPx()); if (f < 1f) drawCircle(cor.copy(.7f * (1f - f)), (3.5f + 5.5f * f).dp.toPx()) }
}
/** Relógio de ponteiro: anda junto com os números, no mesmo desenho por segundo. Com total, o contorno é o que falta. */
@Composable
private fun Ponteiro(i: Item, cor: Color, lado: Dp) {
    val t = relogio(i.pausadoEm < 0); val atual by rememberUpdatedState(i)
    Canvas(Modifier.size(lado).graphicsLayer()) {
        val ms = Regras.contagem(atual, t.longValue); val c = if (atual.regressiva && ms in 1..10_999 && atual.pausadoEm < 0) VERMELHO else cor
        val l = 2.5.dp.toPx(); val o = Offset(l / 2, l / 2); val s = Size(size.width - l, size.height - l); val fr = if (atual.total > 0) (ms.toFloat() / atual.total).coerceIn(0f, 1f) else 1f
        if (fr < 1f) drawArc(c.copy(.25f), 0f, 360f, false, o, s, style = Stroke(l)); drawArc(c, -90f, 360 * fr, false, o, s, style = Stroke(l, cap = StrokeCap.Round))
        val g = (ms / 1000 % 60) * 6f * PI.toFloat() / 180f; val r = size.width * .27f
        drawLine(c, center, center + Offset(sin(g) * r, -cos(g) * r), 2.dp.toPx(), StrokeCap.Round); drawCircle(c, 1.5.dp.toPx())
    }
}

@Composable
private fun Anel(fr: () -> Float, cor: Color, lado: Dp, traco: Dp = 3.dp, luz: FloatState? = null, dentro: @Composable BoxScope.() -> Unit = {}) {
    Box(Modifier.size(lado).graphicsLayer().drawBehind {
        val t = traco.toPx(); val s = Size(size.width - t, size.height - t); val o = Offset(t / 2, t / 2)
        drawArc(cor.copy(.25f), 0f, 360f, false, o, s, style = Stroke(t)); drawArc(cor, -90f, 360 * fr(), false, o, s, style = Stroke(t, cap = StrokeCap.Round))
        val f = luz?.floatValue ?: 1f; if (f < 1f) drawArc(Color.White.copy(.75f * sin(f * PI.toFloat())), -90f + 360 * fr() * f, 1f, false, o, s, style = Stroke(t, cap = StrokeCap.Round)) // uma luz corre pelo que já andou
    }, Alignment.Center, content = dentro)
}
@Composable
private fun Pilha(valor: Int, cor: Color) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(25.dp, 13.dp).clip(RoundedCornerShape(4.dp)).background(cor.copy(.35f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(valor / 100f).background(cor)) }
    Box(Modifier.padding(start = 1.dp).size(1.5.dp, 5.dp).background(cor.copy(.5f), CircleShape))
}

// ---------- entradas: cada uma roda uma vez e para ----------

private enum class Entra { SALTA, GIRA, BALANCA, TREME }
/** Animação de chegada do ícone. [chave] nova repete a entrada, a não ser que [unica] já tenha entrado; no modo economia não acontece nada. */
@Composable
private fun Modifier.entra(tipo: Entra, chave: Any?, repete: Boolean = false, unica: String? = null): Modifier {
    val poupa = LocalPoupa.current; val pista = LocalPista.current
    val ja = remember(chave) { unica != null && !Entradas.nova(unica) || pista?.voo?.chave.let { it != null && it == chave } } // quem veio voando da pílula já chegou
    val t = remember(chave) { Animatable(if (poupa || ja) 1f else 0f) }
    if (!poupa && !ja) LaunchedEffect(chave, repete) {
        do { t.snapTo(0f); t.animateTo(1f, if (tipo == Entra.SALTA || tipo == Entra.GIRA) spring(.42f, 190f) else tween(760, easing = LinearEasing)); if (repete) delay(900) } while (repete)
    }
    return graphicsLayer {
        val v = t.value; val some = (1f - v).coerceAtLeast(0f)
        when (tipo) {
            Entra.SALTA -> { scaleX = .3f + .7f * v; scaleY = scaleX }
            Entra.GIRA -> { rotationZ = -150f * (1f - v); scaleX = .4f + .6f * v; scaleY = scaleX }
            Entra.BALANCA -> { transformOrigin = TransformOrigin(.5f, .1f); rotationZ = 24f * some * sin(v * 22f) }
            Entra.TREME -> rotationZ = 16f * some * sin(v * 40f)
        }
    }
}
/** A capa da música. Faixa nova, ela vira como um disco; pular várias seguidas parte do ângulo em que está e termina sempre na última. [larga]: até quanto uma miniatura de vídeo mantém a proporção. */
@Composable
private fun Capa(i: Item, lado: Dp, raio: Dp, m: Modifier = Modifier, larga: Float = 1f) {
    var foto by remember(i.chave) { mutableStateOf(i.capa) }; var de by remember(i.chave) { mutableStateOf(i.musica) }; val g = remember { Animatable(0f) }; val poupa = LocalPoupa.current
    LaunchedEffect(i.capa, i.musica) {
        val vira = de != i.musica && !poupa; de = i.musica
        if (vira && foto !== i.capa) { g.animateTo(90f, tween(130, easing = FastOutLinearInEasing)); foto = i.capa; g.snapTo(-86f); g.animateTo(0f, spring(.75f, 380f), 900f) } else { foto = i.capa; g.animateTo(0f, spring(.75f, 380f)) }
    }
    val prop = foto?.let { it.width.toFloat() / it.height }?.coerceIn(1f, larga) ?: 1f
    Foto(foto, lado, raio, m.graphicsLayer { rotationY = g.value; cameraDistance = 14f }, lado * prop)
}

// ---------- a capa ou o ícone que viaja entre a pílula e o cartão ----------

private class Pouso(val chave: String, val lugar: Rect, val raio: Float, val foto: Bitmap, val recuo: Float)
/** Um voo por vez. A pílula e o cartão dizem onde a figura fica em cada um; durante o voo ela é desenhada uma vez só, por cima dos dois, que escondem a sua. */
private class Voo(private val onde: () -> Float) {
    var chave by mutableStateOf<String?>(null); var alvo by mutableFloatStateOf(0f)
    var pilula by mutableStateOf<Pouso?>(null); var cartao by mutableStateOf<Pouso?>(null)
    private val corte = Path()
    fun voando(ch: String) = ch == chave && onde() != alvo && pilula?.chave == ch && cartao?.chave == ch
    fun desenhar(d: androidx.compose.ui.graphics.drawscope.DrawScope, largCartao: Float) {
        if (!voando(chave ?: return)) return
        val a = pilula ?: return; val b = cartao ?: return; val t = onde(); val dono = if (alvo == 1f) b else a
        val r = androidx.compose.ui.geometry.lerp(a.lugar, b.lugar.translate((d.size.width - largCartao) / 2, 0f), t).let { it.translate(maxOf(0f, a.lugar.left - it.left), 0f) }.let { it.inflate(it.height * (dono.recuo - 1f) / 2) }
        // No meio do caminho o cartão ainda é estreito: a figura não passa da beirada dele, para não ser cortada.
        val raio = with(d) { (a.raio + (b.raio - a.raio) * t).coerceAtLeast(0f).dp.toPx() }; val f = dono.foto; if (r.width <= 0f || r.height <= 0f || f.isRecycled) return
        corte.rewind(); corte.addRoundRect(RoundRect(r, CornerRadius(raio)))
        val e = maxOf(r.width / f.width, r.height / f.height)
        d.drawContext.canvas.run { save(); clipPath(corte); translate(r.center.x - f.width * e / 2, r.center.y - f.height * e / 2); scale(e, e); drawImage(f.asImageBitmap(), Offset.Zero, FILTRO); restore() }
    }
}
private val FILTRO = Paint().apply { isAntiAlias = true; filterQuality = FilterQuality.Low }
/** O chão de onde se mede: a pílula ou o cartão, por dentro das camadas que esmaecem e escalam. */
private class Pista(val voo: Voo, val cartao: Boolean) { var chao: LayoutCoordinates? = null }
private val LocalPista = compositionLocalOf<Pista?> { null }
/** Marca a figura que viaja. Vem antes de qualquer outra camada dela. Nas fichas, na prévia dos ajustes e na barra da tela de bloqueio não há voo. */
@Composable
private fun Modifier.pousa(chave: String, foto: Bitmap?, raio: Float, cheia: Boolean = true): Modifier {
    val p = LocalPista.current; if (p == null || foto == null) return this; val v = p.voo
    return onPlaced { c -> val chao = p.chao?.takeIf { it.isAttached } ?: return@onPlaced; val r = chao.localBoundingBoxOf(c, false); val era = if (p.cartao) v.cartao else v.pilula
        val recuo = if (cheia) 1f else .86f
        if (era?.chave != chave || era.lugar != r || era.foto !== foto || era.recuo != recuo) Pouso(chave, r, raio, foto, recuo).let { if (p.cartao) v.cartao = it else v.pilula = it }
    }.graphicsLayer { alpha = if (v.voando(chave)) 0f else 1f }
}

/** Pausada, a capa recua um pouco. */
@Composable
private fun Modifier.toca(sim: Boolean): Modifier { val e = animateFloatAsState(if (sim) 1f else .86f, spring(.6f, 320f), label = "capa"); return graphicsLayer { scaleX = e.value; scaleY = e.value } }
/** Bateria que enche até a carga atual. */
@Composable
private fun PilhaViva(i: Item, justo: Boolean) {
    val poupa = LocalPoupa.current; val a = remember(i.chave) { Animatable(if (poupa) i.valor.toFloat() else 0f) }
    LaunchedEffect(i.valor) { if (!poupa) a.animateTo(i.valor.toFloat(), tween(950, 120, FastOutSlowInEasing)) }
    val n by remember(a) { derivedStateOf { a.value.toInt() } }
    val c = cor(i); Justo("$n%", 13, FontWeight.SemiBold, c); if (!justo) { Spacer(Modifier.width(5.dp)); Pilha(n, c) }
}

// ---------- pílula ----------

private fun temTempo(i: Item) = i.tipo == Tipo.TIMER || i.tipo == Tipo.CRONOMETRO || (i.base > 0 && (i.tipo == Tipo.CHAMADA || i.tipo == Tipo.VIVO || i.tipo == Tipo.GRAVACAO))
/** Aparelho que saiu: só um aviso compacto, sem animação nem cartão. */
private fun saiu(i: Item) = i.tipo == Tipo.APARELHO && (i.modelo.isEmpty() || i.texto.startsWith("desconect", true))
/** Largura de cada lado da câmera, conforme o que aparece nele. Quem decide se cabe é a medida da barra. */
fun lado(i: Item, p: Prefs, fonte: Float = 1f): Float { val t = { s: String -> Movimento.larguraTexto(s.take(40), 13f * fonte) + 4f }
    return when (i.tipo) {
        Tipo.CARGA, Tipo.FRACA -> 62f
        Tipo.NOTIFICACAO -> maxOf(25f + t(i.titulo), t(i.texto)).coerceIn(44f, 96f)
        Tipo.APARELHO -> if (saiu(i)) t(tr("Desconectado", "Disconnected")).coerceAtMost(96f) else 62f
        Tipo.FONE, Tipo.SOM, Tipo.FOCO, Tipo.REDE -> t(i.curto.ifEmpty { i.titulo }).coerceIn(30f, 96f)
        Tipo.DESBLOQUEIO -> 24f
        // O relógio fica fixo para a pílula não respirar a cada segundo.
        else -> if (i.curto.isNotEmpty()) t(i.curto).coerceIn(28f, 72f) else if (temTempo(i)) 46f else if (i.tipo == Tipo.ALARME) t(tr("Alarme", "Alarm")) else 28f
    } * (p.altura / 32f).coerceIn(.85f, 1.3f) }

/** Os textos de rede vêm prontos: "Modo avião", "Roteador". */
private fun icRede(i: Item) = if ("avi" in (i.modelo + i.titulo + i.texto).lowercase()) Ic.aviao else Ic.roteador

@Composable
private fun Esquerda(i: Item, alt: Dp, justo: Boolean = false) {
    val ic = alt * .56f
    when (i.tipo) {
        Tipo.MUSICA -> Capa(i, alt * .7f, 6.dp, Modifier.pousa(i.chave, i.capa, 6f, i.tocando).entra(Entra.GIRA, i.chave, unica = "${i.chave}|${i.musica}").toca(i.tocando))
        Tipo.CHAMADA -> Icone(Ic.telefone, LocalCor.current(VERDE), ic, if (i.chamando) Modifier.entra(Entra.TREME, i.chave, true) else Modifier.respira(i.chave))
        Tipo.TIMER, Tipo.CRONOMETRO -> Box(Modifier.entra(Entra.GIRA, i.chave, unica = "${i.chave}|")) { Ponteiro(i, LocalCor.current(LARANJA), alt * .6f) }
        Tipo.LANTERNA -> Icone(Ic.lanterna, cor(i), ic, Modifier.entra(Entra.SALTA, i.chave, unica = "${i.chave}|").respira(i.chave))
        Tipo.DESBLOQUEIO -> {
            var abriu by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { delay(260); abriu = true }
            Icone(if (abriu) Ic.aberto else Ic.cadeado, LocalTinta.current, ic * .9f, Modifier.entra(Entra.SALTA, abriu))
        }
        Tipo.CARGA -> Icone(Ic.raio, cor(i), ic, Modifier.entra(Entra.SALTA, i.chave).respira(i.chave))
        Tipo.FRACA -> if (i.modelo.isNotEmpty()) Pose(i.modelo, alt * .86f) else if (justo) Icone(Ic.raio, cor(i), ic, Modifier.entra(Entra.TREME, i.chave)) else T(tr("Fraca", "Low"), 13, Modifier.entra(Entra.TREME, i.chave), FontWeight.SemiBold, cor(i))
        Tipo.APARELHO -> if (i.modelo.isEmpty()) Icone(Ic.fone, CINZA, ic) else Pose(i.modelo, alt * .86f, if (saiu(i)) Modifier.alpha(.6f) else Modifier)
        Tipo.ALARME -> Icone(Ic.alarme, cor(i), ic, if (i.chamando) Modifier.entra(Entra.TREME, i.chave, true) else Modifier)
        Tipo.GRAVACAO -> Gravando(alt * .34f)
        Tipo.FOCO -> Icone(Ic.lua, cor(i), ic, Modifier.entra(Entra.SALTA, i.titulo))
        Tipo.REDE -> Icone(icRede(i), cor(i), ic, Modifier.entra(Entra.SALTA, i.titulo))
        Tipo.FONE -> Icone(Ic.fone, LocalTinta.current, ic, Modifier.entra(Entra.BALANCA, i.titulo))
        Tipo.SOM -> Icone(if (i.valor == 0) Ic.mudo else if (i.valor == 1) Ic.vibra else Ic.sino, cor(i), ic, Modifier.entra(if (i.valor == 1) Entra.TREME else Entra.BALANCA, i.valor))
        Tipo.NOTIFICACAO -> Row(verticalAlignment = Alignment.CenterVertically) { Foto(i.icone, alt * .62f, 6.dp, falta = Ic.sino); if (!justo) { Spacer(Modifier.width(5.dp)); T(i.titulo, 12, peso = FontWeight.SemiBold) } }
        else -> { val passo = remember(i.titulo, i.texto, i.etapa, i.concluido) { if (i.assunto == Assunto.NENHUM || i.assunto == Assunto.DOWNLOAD) "" else Vivos.passo(i) }
            if (i.assunto == Assunto.ROTA && i.capa != null && !i.concluido) Seta(i.capa, alt * .7f, Modifier.entra(Entra.SALTA, passo, unica = "${i.chave}|$passo"))
            else Foto(i.icone, alt * .62f, 6.dp, Modifier.pousa(i.chave, i.icone, 6f).entra(Entra.SALTA, i.chave + passo, unica = "${i.chave}|$passo"), falta = Ic.sino) }
    }
}
/** O ponto da gravação fica parado de propósito: ele dura horas. */
@Composable private fun Gravando(lado: Dp) = Box(Modifier.entra(Entra.SALTA, null).size(lado).background(VERMELHO, CircleShape))
/** Troca de conteúdo como no iPhone: o que sai e o que entra passam por um desfoque curto. Em repouso não há camada nem quadro. */
@Composable
private fun AnimatedVisibilityScope.desfoque(max: Dp): Modifier {
    if (LocalPoupa.current) return Modifier
    val b = transition.animateFloat({ if (targetState == EnterExitState.Visible) tween(170, 20) else tween(100) }, "desfoque") { if (it == EnterExitState.Visible) 0f else 1f }
    return Modifier.graphicsLayer { val r = b.value * max.toPx(); renderEffect = if (r < .5f) null else BlurEffect(r, r, TileMode.Decal) }
}
/** O texto novo empurra o antigo para cima, ou para baixo quando o número diminui. */
private fun AnimatedContentTransitionScope<*>.rola(s: Int) = (fadeIn(tween(170, 30)) + slideInVertically(tween(190)) { s * it / 3 }) togetherWith (fadeOut(tween(100)) + slideOutVertically(tween(130)) { -s * it / 3 }) using null
/** "8 min" vira "7 min" à vista. Rota e download mudam toda hora: esses trocam no lugar, sem gastar quadros. */
@Composable
private fun Vira(i: Item, c: Color) = if (LocalPoupa.current || i.tipo != Tipo.VIVO || i.assunto !in Vivos.COM_ETAPA) Justo(i.curto, 13, FontWeight.SemiBold, c)
    else AnimatedContent(i.curto, transitionSpec = { rola(Movimento.sentido(initialState, targetState)) }, contentAlignment = Alignment.CenterEnd, label = "curto") { t ->
        Box(desfoque(3.dp)) { Justo(t, 13, FontWeight.SemiBold, c) } }
/** Texto curto da pílula: diminui um pouco antes de ser cortado. */
@Composable
private fun Justo(s: String, tam: Int, peso: FontWeight, cor: Color) = BasicText(s, style = TextStyle(color = cor, fontWeight = peso, fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(10.sp, tam.sp, .5.sp))
@Composable
private fun Direita(i: Item, p: Prefs, alt: Dp, justo: Boolean = false, cabe: Dp = Dp.Infinity) {
    val c = cor(i)
    when {
        i.concluido -> Certo(i.chave, alt * .56f)
        i.tipo == Tipo.MUSICA -> Onda(i.soa, c, p.onda, chave = i.musica)
        saiu(i) -> Justo(if (cabe < 62.dp) tr("Saiu", "Gone") else tr("Desconectado", "Disconnected"), 13, FontWeight.Medium, CINZA)
        i.curto.isNotEmpty() -> Vira(i, c)
        i.assunto != Assunto.NENHUM && temTempo(i) -> Justo(minutos(i), 13, FontWeight.SemiBold, c)
        temTempo(i) -> Tempo(i, 13, c, peso = FontWeight.SemiBold, curto = true, cabe = cabe)
        i.tipo == Tipo.CHAMADA -> Onda(true, LocalCor.current(VERDE), p.onda)
        i.tipo == Tipo.CARGA || i.tipo == Tipo.FRACA -> Row(verticalAlignment = Alignment.CenterVertically) { PilhaViva(i, justo) }
        i.tipo == Tipo.ALARME -> Justo(tr("Alarme", "Alarm"), 13, FontWeight.SemiBold, c)
        i.tipo == Tipo.GRAVACAO -> Justo("REC", 13, FontWeight.SemiBold, LocalCor.current(VERMELHO))
        i.tipo == Tipo.APARELHO -> Justo(if (i.valor >= 0) "${i.valor}%" else tr("Pronto", "Done"), 13, FontWeight.SemiBold, LocalCor.current(VERDE))
        i.tipo == Tipo.FONE || i.tipo == Tipo.SOM || i.tipo == Tipo.FOCO || i.tipo == Tipo.REDE -> Justo(if (i.tipo == Tipo.REDE) i.curto.ifEmpty { i.titulo } else i.titulo, 13, FontWeight.Medium, c)
        i.tipo == Tipo.NOTIFICACAO -> if (justo) T(i.titulo, 12, peso = FontWeight.SemiBold) else T(i.texto, 12, cor = CINZA)
        Vivos.posicao(i) != null -> { val a = deslize(Vivos.posicao(i) ?: 0f, null, .03f); Anel({ a.value.coerceIn(0f, 1f) }, if (i.cor == -1) LocalCor.current(VERDE) else c, alt * .56f) }
        i.tipo == Tipo.LANTERNA -> Vivo(c, i.chave)
        i.tipo == Tipo.RECADO -> Box(Modifier.entra(Entra.SALTA, i.texto, unica = "${i.chave}|.${i.texto.hashCode()}").size(8.dp).background(if (c == Color.White) Color(0xFF0A84FF) else c, CircleShape))
        i.tipo == Tipo.VIVO -> Vivo(LocalCor.current(VERDE), i.chave, umaVez(i.chave + remember(i.titulo, i.texto) { Vivos.frase(i) }))
        i.tipo == Tipo.PROGRESSO -> Vivo(LocalCor.current(VERDE), i.chave)
    }
}
/** O que sobra de cada lado da câmera dentro da pílula, em dp. */
data class Espaco(val esq: Float = 200f, val dir: Float = 200f)
@Composable
private fun Pilula(i: Item?, p: Prefs, h: Dp, espaco: Espaco) {
    if (i == null) return
    val l = lado(i, p, LocalDensity.current.fontScale).dp
    val aperta = espaco.esq < minOf(74f, l.value + 8f)
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        if (espaco.esq >= 24f) Box(Modifier.width(minOf(l + 14.dp, espaco.esq.dp)).fillMaxHeight().padding(start = h * .24f), Alignment.CenterStart) { Esquerda(i, minOf(h, (espaco.esq.dp - h * .24f) / .7f), aperta) } // com pouco lugar a capa diminui por igual, sem achatar
        Spacer(Modifier.weight(1f))
        if (espaco.dir >= 26f) Box(Modifier.width(minOf(l + 14.dp, espaco.dir.dp)).fillMaxHeight().padding(end = h * .32f), Alignment.CenterEnd) { if (i.tipo == Tipo.DESBLOQUEIO && espaco.esq < 24f) Esquerda(i, h) else Direita(i, p, h, if (i.tipo == Tipo.NOTIFICACAO) aperta else espaco.dir < 76f, minOf(l + 14.dp, espaco.dir.dp) - h * .32f) }
    }
}

// ---------- cartões ----------

@Composable
private fun BotaoRedondo(i: androidx.compose.ui.graphics.vector.ImageVector, d: String, lado: Dp = 48.dp, icone: Dp = 28.dp, fundo: Color = Color.Transparent, cor: Color = LocalTinta.current, giro: Float = 0f, m: Modifier = Modifier, f: () -> Unit) =
    Toque(f, m.size(lado).background(fundo, CircleShape), descricao = d) {
        AnimatedContent(i, transitionSpec = { (scaleIn(spring(.55f, 500f), .5f) + fadeIn(tween(110))) togetherWith (scaleOut(tween(110), .5f) + fadeOut(tween(110))) using null }, label = "botao") { Icone(it, cor, icone, Modifier.rotate(giro)) } }

/** Barra que se arrasta. [solta] recebe o lugar final; [anda], quando existe, cada lugar do caminho. */
@Composable
private fun Correr(chave: Any?, fr: Float, nome: String, pode: Boolean, m: Modifier = Modifier, arrastou: (Float?) -> Unit = {}, solta: (Float) -> Unit) {
    var dedo by remember(chave) { mutableStateOf<Float?>(null) }; var larg by remember { mutableIntStateOf(1) }
    val vai by rememberUpdatedState(solta); val passa by rememberUpdatedState(arrastou); val por = { v: Float? -> dedo = v; passa(v) }; val fim = { dedo?.let { vai(it) }; por(null) }
    Box(m.height(28.dp).onSizeChanged { larg = it.width.coerceAtLeast(1) }.semantics { contentDescription = nome; progressBarRangeInfo = ProgressBarRangeInfo(fr.coerceIn(0f, 1f), 0f..1f); if (pode) setProgress { vai(it.coerceIn(0f, 1f)); true } }
        .then(if (!pode) Modifier else Modifier
            .pointerInput(chave) { detectTapGestures { por((it.x / larg).coerceIn(0f, 1f)); fim() } }
            .pointerInput(chave) { detectHorizontalDragGestures({ por((it.x / larg).coerceIn(0f, 1f)) }, { fim() }, { por(null) }) { c, _ -> por((c.position.x / larg).coerceIn(0f, 1f)) } }), Alignment.CenterStart) {
        val alt by animateDpAsState(if (dedo != null) 11.dp else 6.dp, label = "barra")
        Box(Modifier.fillMaxWidth().height(alt).clip(CircleShape).background(LocalTinta.current.copy(.24f))) { Box(Modifier.fillMaxHeight().fillMaxWidth((dedo ?: fr).coerceIn(0f, 1f)).background(LocalTinta.current.copy(.85f))) }
    }
}
/** Só esta linha acompanha os segundos; o resto do cartão fica parado. */
@Composable
private fun Progresso(i: Item, m: Musica, t: android.media.session.MediaController.TransportControls?) {
    segundos(m.tocando)
    val faixa = i.chave + i.musica + m.duracao; var dedo by remember(faixa) { mutableStateOf<Float?>(null) }
    // Ao soltar, a barra espera o player chegar lá em vez de voltar ao lugar antigo e pular.
    var alvo by remember(faixa) { mutableStateOf<Pair<Long, Long>?>(null) }
    LaunchedEffect(m.em, m.posicao) { alvo?.let { (onde, _) -> if (abs(m.agora(SystemClock.elapsedRealtime()) - onde) < 2500) alvo = null } }
    LaunchedEffect(alvo) { if (alvo != null) { delay(2000); alvo = null } }
    val pos = dedo?.let { (it * m.duracao).toLong() } ?: alvo?.let { (onde, em) -> (onde + if (m.tocando) SystemClock.elapsedRealtime() - em else 0L).coerceAtMost(m.duracao) } ?: m.agora(SystemClock.elapsedRealtime())
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        T(Regras.tempo(pos), 12, Modifier.widthIn(min = 42.dp), cor = CINZA, algarismos = true)
        Correr(faixa, pos.toFloat() / m.duracao, tr("Posição da música", "Track position"), m.podeBuscar, Modifier.weight(1f), { dedo = it }) { v -> val onde = (v * m.duracao).toLong(); alvo = onde to SystemClock.elapsedRealtime(); runCatching { t?.seekTo(onde) } }
        T("-" + Regras.tempo(m.duracao - pos), 12, Modifier.widthIn(min = 42.dp), cor = CINZA, alinhar = TextAlign.End, algarismos = true)
    }
}
/** Volume da TV ou da caixa que está tocando. O do próprio celular já tem as teclas. */
@Composable
private fun VolumeDeLonge(chave: String, v: Float) {
    var fica by remember(chave) { mutableStateOf<Float?>(null) }; val ultimo = remember(chave) { longArrayOf(0) }
    LaunchedEffect(v) { fica = null }; LaunchedEffect(fica) { if (fica != null) { delay(1500); fica = null } }
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icone(Ic.alto, CINZA, 18.dp); Spacer(Modifier.width(10.dp))
        Correr(chave, fica ?: v, tr("Volume do aparelho", "Device volume"), true, Modifier.weight(1f), { x -> val t = SystemClock.elapsedRealtime(); if (x != null && t - ultimo[0] > 100) { ultimo[0] = t; Som.volume(chave, x) } }) { fica = it; Som.volume(chave, it) }
    }
}
@Composable
private fun CartaoMusica(i: Item, p: Prefs, s: IslandService?, e: Estado) {
    val todas by Central.musicas.collectAsState(); val m = todas[i.chave] ?: Musica(); val t = Central.controles[i.chave]?.transportControls
    if (s != null) LifecycleStartEffect(i.chave) { Som.cartao(i.chave, true); onStopOrDispose { Som.cartao(i.chave, false) } } // com a tela apagada também conta como fechado
    val proprios by Som.acoes.collectAsState(); val meus = proprios[i.chave].orEmpty()
    Column(Modifier.padding(20.dp, 18.dp, 20.dp, 14.dp)) {
        Row(Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = tr("Abrir ${i.nomeApp}", "Open ${i.nomeApp}")) { s?.abrir(i) }, verticalAlignment = Alignment.CenterVertically) {
            Capa(i, 60.dp, 13.dp, Modifier.pousa(i.chave, i.capa, 13f, i.tocando).entra(Entra.SALTA, i.chave).toca(i.tocando), 1.6f); Spacer(Modifier.width(14.dp))
            val poupa = LocalPoupa.current
            AnimatedContent(i, Modifier.weight(1f), { if (poupa) EnterTransition.None togetherWith ExitTransition.None using null else rola(1) }, Alignment.CenterStart, "faixa", { it.musica }) { q ->
                Column(desfoque(4.dp)) { T(q.titulo, 16, if (poupa) Modifier else Modifier.fillMaxWidth().letreiro(), FontWeight.SemiBold); T(q.texto.ifEmpty { q.nomeApp }, 15, cor = CINZA) } }
            Spacer(Modifier.width(10.dp)); Onda(i.soa, cor(i), p.onda, Modifier.size(26.dp, 22.dp), i.musica)
        }
        if (m.duracao > 0) Progresso(i, m, t)
        else Spacer(Modifier.height(10.dp))
        // Zero quer dizer que o player não disse o que aceita: aí os dois ficam.
        val busca = m.podeBuscar && m.duracao > 60_000
        val lugares = remember(m.acoes, meus.size, busca, m.guarda) { Movimento.linha(m.acoes == 0L || m.acoes and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L, m.acoes == 0L || m.acoes and PlaybackState.ACTION_SKIP_TO_NEXT != 0L, meus.size, busca, m.guarda) }
        val pontas = lugares.first() != null
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), if (pontas) Arrangement.SpaceBetween else Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            (if (pontas) lugares else lugares.drop(1).dropLast(1)).forEach { k -> when (k) {
                null -> Spacer(Modifier.size(if (pontas) 44.dp else 52.dp))
                Movimento.ANTERIOR -> BotaoRedondo(Ic.anterior, tr("Anterior", "Previous"), 52.dp, 32.dp) { s?.vibrar(); runCatching { t?.skipToPrevious() } }
                Movimento.PROXIMA -> BotaoRedondo(Ic.proxima, tr("Próxima", "Next"), 52.dp, 32.dp) { s?.vibrar(); runCatching { t?.skipToNext() } }
                Movimento.VOLTA -> BotaoRedondo(Ic.volta10, tr("Voltar 10 segundos", "Back 10 seconds"), 52.dp, 32.dp) { s?.vibrar(); Som.pular(i.chave, -10_000) }
                Movimento.AVANCA -> BotaoRedondo(Ic.avanca10, tr("Avançar 10 segundos", "Forward 10 seconds"), 52.dp, 32.dp) { s?.vibrar(); Som.pular(i.chave, 10_000) }
                Movimento.TOCAR -> BotaoRedondo(if (i.tocando) Ic.pausar else Ic.tocar, if (i.tocando) tr("Pausar", "Pause") else tr("Tocar", "Play"), 56.dp, 40.dp) { s?.vibrar(); Som.alternar(i.chave) }
                else -> meus.getOrNull(k)?.let { a -> Toque({ s?.vibrar(); Som.acionar(i.chave, a.id) }, Modifier.size(44.dp), descricao = a.nome) {
                    if (a.icone != null) Seta(a.icone, 24.dp) else T(a.nome, 11, peso = FontWeight.Medium, linhas = 2, alinhar = TextAlign.Center) } }
            } }
        }
        if (m.volume >= 0f) VolumeDeLonge(i.chave, m.volume)
        SaidaDoSom(i, s, e)
    }
}
/** Título que não cabe passa uma vez só e para; a ponta esmaece em vez de ser cortada. O que cabe não anda. */
private fun Modifier.letreiro() = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - 14.dp.toPx(), size.width), blendMode = BlendMode.DstIn) }
    .basicMarquee(iterations = 1, initialDelayMillis = 1500, velocity = 28.dp)
/** Onde o som está saindo. Toca e a lista abre ali mesmo; sem lista, vai para o seletor do Android. */
@Composable
private fun SaidaDoSom(i: Item, s: IslandService?, e: Estado) {
    val nome by Som.saida.collectAsState(); if (nome.isEmpty()) return
    val carga by Som.carga.collectAsState(); val dito = if (carga >= 0) "$nome · $carga%" else nome
    val saidas by Som.saidas.collectAsState(); var aberta by remember(i.chave) { mutableStateOf(false) }
    val fora = { aberta = false; s?.recolher(); Som.abrirSaida(i.chave) }
    LaunchedEffect(aberta) { if (aberta) { delay(900); if (Som.saidas.value.size < 2) fora() } }
    val lista = if (aberta && saidas.size > 1) saidas else emptyList()
    Box(Modifier.fillMaxWidth().padding(top = 4.dp), Alignment.Center) {
        Toque({ s?.vibrar(); aberta = lista.isEmpty(); if (aberta) Som.listarSaidas() }, Modifier.height(36.dp).background(LocalTinta.current.copy(.14f), CircleShape), descricao = tr("Som saindo em $dito. Trocar", "Sound playing on $dito. Change")) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Icone(icSaida(nome, saidas.any { it.atual && it.fone }), LocalTinta.current, 16.dp); Spacer(Modifier.width(7.dp)); T(dito, 13, Modifier.widthIn(max = 210.dp), FontWeight.Medium) } }
    }
    if (lista.isNotEmpty()) Column(Modifier.padding(top = 6.dp).heightIn(max = if (e.deitado) 96.dp else 200.dp).verticalScroll(rememberScrollState())) {
        lista.take(12).forEach { o -> Toque({ s?.vibrar(); if (!o.atual) Som.mudarSaida(o.id); aberta = false }, Modifier.fillMaxWidth().height(44.dp).semantics { selected = o.atual }, Alignment.CenterStart, o.nome) {
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icone(icSaida(o.nome, o.fone), CINZA, 20.dp); Spacer(Modifier.width(12.dp)); T(o.nome, 15, Modifier.weight(1f), if (o.atual) FontWeight.SemiBold else FontWeight.Normal)
                if (o.atual) Icone(Ic.certo, LocalCor.current(VERDE), 20.dp) } } }
        Toque(fora, Modifier.fillMaxWidth().height(40.dp), descricao = tr("Mais opções de saída", "More output options")) { T(tr("Mais opções", "More options"), 13, peso = FontWeight.Medium, cor = CINZA) }
    }
}
private fun icSaida(nome: String, fone: Boolean) = if (fone) Ic.fone else if ("celular" in nome.lowercase()) Ic.celular else Ic.caixaDeSom

@Composable
private fun CartaoChamada(i: Item, s: IslandService?) = Column(Modifier.padding(18.dp, 16.dp)) {
    val fixos = i.botoes.filter { it.tom != Tom.NEUTRO }.take(2); val extras = i.botoes.filter { it.tom == Tom.NEUTRO }.take(3)
    // O app leva um instante para obedecer: o cartão responde já, e em 3 segundos devolve os botões se nada mudou.
    var foi by remember(i.chave, i.chamando) { mutableStateOf<Tom?>(null) }; LaunchedEffect(foi) { if (foi != null) { delay(3000); foi = null } }
    val claro = animateFloatAsState(if (foi != null) .4f else 1f, tween(140), label = "foi"); val aperta = { b: Botao -> if (foi == null) { foi = b.tom; s?.acionar(b) } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (i.capa != null) Foto(i.capa, 48.dp, 24.dp) else Foto(i.icone, 48.dp, 12.dp, falta = Ic.sino)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AnimatedContent(foi, transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) using null }, label = "foi") { f ->
                if (f != null) T(if (f == Tom.SIM) tr("Atendendo…", "Answering…") else if (i.chamando) tr("Recusando…", "Declining…") else tr("Encerrando…", "Ending…"), 13, cor = CINZA)
                else if (i.base > 0) Tempo(i, 13, LocalCor.current(VERDE)) else T(i.texto.ifEmpty { i.nomeApp }, 13, cor = CINZA) }
            T(i.titulo, 17, peso = FontWeight.SemiBold)
        }
        fixos.forEach { b -> Spacer(Modifier.width(12.dp))
            if (b.tom == Tom.SIM) BotaoRedondo(Ic.telefone, b.texto, 48.dp, 24.dp, VERDE, Color.White, m = Modifier.graphicsLayer { alpha = claro.value }.then(if (foi == null) Modifier.entra(Entra.TREME, i.chave, true) else Modifier)) { aperta(b) }
            else BotaoRedondo(Ic.telefone, b.texto, 48.dp, 24.dp, VERMELHO, Color.White, 135f, Modifier.graphicsLayer { alpha = claro.value }) { aperta(b) } }
    }
    // Mudo, viva-voz e o que mais o app oferecer: numa linha só deles, para o nome não ser espremido.
    if (extras.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
        extras.forEach { b -> val ic = remember(b.texto) { when (Papel.de(b.texto)) { Papel.MUDO -> Ic.micMudo; Papel.SOM -> Ic.mic; Papel.ALTO -> Ic.alto; else -> null } }
            Pastilha(b.texto, LocalTinta.current.copy(.16f), LocalTinta.current, Modifier.weight(1f), ic) { s?.acionar(b) } }
    }
}
/** Botão largo de texto, com ícone quando o sentido é conhecido. O texto diminui antes de ser cortado. */
@Composable
private fun Pastilha(texto: String, fundo: Color, cor: Color, m: Modifier = Modifier, icone: androidx.compose.ui.graphics.vector.ImageVector? = null, alt: Dp = 42.dp, f: () -> Unit) =
    Toque(f, m.height(alt).background(fundo, CircleShape), descricao = texto) { Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icone != null) { Icone(icone, cor, 18.dp); Spacer(Modifier.width(6.dp)) }
        Box(Modifier.weight(1f, false)) { Justo(texto, if (alt > 48.dp) 17 else 14, FontWeight.SemiBold, cor) } } }

@Composable
private fun CartaoTempo(i: Item, s: IslandService?) {
    val ctx = LocalContext.current; val c = LocalCor.current(LARANJA); val meu = i.chave.startsWith("ilha.")
    Column { Row(Modifier.padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (meu) {
            val t = relogio(i.pausadoEm < 0 && i.total > 0); val pausa = @Composable { BotaoRedondo(if (i.pausadoEm >= 0) Ic.tocar else Ic.pausar, if (i.pausadoEm >= 0) tr("Continuar", "Resume") else tr("Pausar", "Pause"), 50.dp, 26.dp, c.copy(.28f), c) { s?.vibrar(); Relogio.alternar(ctx, i) } }
            if (i.total > 0) Anel({ (Regras.contagem(i, t.longValue).toFloat() / i.total).coerceIn(0f, 1f) }, c, 58.dp) { pausa() } else pausa()
            Spacer(Modifier.width(10.dp))
            BotaoRedondo(Ic.fechar, tr("Encerrar", "End"), 50.dp, 26.dp, LocalTinta.current.copy(.18f)) { s?.recolher(); if (i.chave == Relogio.TIMER) Relogio.cancelar(ctx) else Relogio.zerarCrono(ctx) }
        } else Foto(i.icone, 46.dp, 12.dp, falta = Ic.sino)
        Spacer(Modifier.width(12.dp).weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            T(if (i.titulo.isNotEmpty()) i.titulo else if (i.tipo == Tipo.TIMER) "Timer" else tr("Cronômetro", "Stopwatch"), 13, cor = c)
            Tempo(i, 36, c, peso = FontWeight.Light)
        }
    }
    if (!meu && i.botoes.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(18.dp, 0.dp, 18.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
        i.botoes.take(3).forEach { b -> Pastilha(b.texto, c.copy(.24f), c, Modifier.weight(1f)) { s?.acionar(b) } } } }
}

/** Alarme tocando: dois botões grandes, fáceis de acertar com sono. Parar fica à direita e cheio. */
@Composable
private fun CartaoAlarme(i: Item, s: IslandService?) = Column(Modifier.padding(18.dp, 14.dp, 18.dp, 18.dp)) {
    val c = LocalCor.current(LARANJA)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icone(Ic.alarme, c, 34.dp, Modifier.entra(Entra.TREME, i.chave, i.chamando)); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { T(i.titulo.ifEmpty { tr("Alarme", "Alarm") }, 19, peso = FontWeight.SemiBold); if (i.texto.isNotEmpty()) T(i.texto, 15, cor = CINZA) }
        if (temTempo(i)) Tempo(i, 22, c) else if (i.curto.isNotEmpty()) Grande(i.curto, c, Modifier.widthIn(max = 128.dp), 28)
    }
    val botoes = remember(i.botoes) { i.botoes.take(3).map { it to (it.tom == Tom.NAO || Papel.de(it.texto) == Papel.PARAR) }.sortedBy { it.second } }
    if (botoes.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
        botoes.forEach { (b, para) -> Pastilha(b.texto, if (para) c else c.copy(.24f), if (!para) c else if (c.luminance() > .3f) Color.Black else Color.White, Modifier.weight(1f), alt = 58.dp) { s?.acionar(b) } }
    }
}
@Composable
private fun CartaoGravacao(i: Item, s: IslandService?) = Column(Modifier.padding(20.dp, 16.dp)) {
    val (para, outros) = remember(i.botoes) { i.botoes.partition { it.tom == Tom.NAO || Papel.de(it.texto) == Papel.PARAR } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Gravando(14.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(i.titulo.ifEmpty { tr("Gravando", "Recording") }, 14, cor = CINZA)
            if (temTempo(i)) Tempo(i, 30, LocalTinta.current, peso = FontWeight.Light) else T(i.texto.ifEmpty { i.nomeApp }, 16, peso = FontWeight.SemiBold)
        }
        para.firstOrNull()?.let { b -> Spacer(Modifier.width(10.dp)); BotaoRedondo(Ic.parar, b.texto, 50.dp, 26.dp, VERMELHO, Color.White) { s?.acionar(b) } }
    }
    if (outros.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
        outros.take(3).forEach { b -> Pastilha(b.texto, LocalTinta.current.copy(.16f), LocalTinta.current, Modifier.weight(1f)) { s?.acionar(b) } } }
}
/** Até três números que o app quer mostrar: ritmo, distância, batimento. */
@Composable
private fun Medidas(i: Item) { if (i.medidas.isNotEmpty()) Row(Modifier.padding(top = 14.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    i.medidas.take(3).forEach { m -> Column(Modifier.weight(1f)) {
        BasicText(m.valor, style = TextStyle(color = LocalTinta.current, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(12.sp, 21.sp, 1.sp))
        if (m.rotulo.isNotEmpty()) T(m.rotulo, 12, cor = CINZA) } }
} }

/** Chega aparecendo, uma vez. */
@Composable
private fun Modifier.surge(): Modifier { val poupa = LocalPoupa.current; val a = remember { Animatable(if (poupa) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(200)) }; return graphicsLayer { alpha = a.value } }
/** A foto que veio na mensagem. Enquanto não abre, e se não abrir, o cartão fica como se ela não existisse. */
@Composable
private fun FotoRecebida(u: String, alt: Dp) {
    val c = LocalContext.current; var b by remember(u) { mutableStateOf<Bitmap?>(null) }; var formato by remember(u) { mutableStateOf(Fotos.formato(u)) }
    LaunchedEffect(u) { val nova = Fotos.abrir(c, u); if (nova != null) Fotos.abriu++; Fotos.anotar(u, nova); formato = Fotos.formato(u); b = nova }
    formato?.let { f -> Box(Modifier.padding(top = 6.dp, bottom = 2.dp).heightIn(max = alt).aspectRatio(f)) {
        b?.let { x -> Image(remember(x) { x.asImageBitmap() }, tr("Foto recebida", "Photo received"), Modifier.fillMaxSize().surge().clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) } } }
}
@Composable
private fun Falas(i: Item, e: Estado) {
    val letra = LocalDensity.current.fontScale; val temFoto = i.conversa.any { it.foto.isNotEmpty() }
    val l = remember(i.conversa, i.grupo, e.deitado, e.respondendo, letra) { Conversa.cabem(i.conversa, i.grupo.isNotEmpty(), Conversa.espaco(e.deitado, e.respondendo, temFoto, letra), letra) }
    l.forEachIndexed { k, x -> key(x.fala) { Column(Modifier.padding(top = if (k == 0) 0.dp else if (x.nome.isEmpty()) 4.dp else 7.dp).surge()) {
        if (x.nome.isNotEmpty()) T(x.nome, 12, cor = CINZA)
        if (x.fala.texto.isNotEmpty()) T(if (x.fala.minha) tr("Você: ", "You: ") + x.fala.texto else x.fala.texto, 14, cor = if (x.fala.minha) CINZA else LocalTinta.current.copy(.78f), linhas = x.max)
        if (x.fala.foto.isNotEmpty()) FotoRecebida(x.fala.foto, if (e.deitado || e.respondendo) 84.dp else 160.dp)
    } } }
}

@Composable
private fun CartaoTexto(i: Item, s: IslandService?, e: Estado, completo: Boolean) {
    var respondendo by remember(i.chave) { mutableStateOf<Botao?>(null) }
    val falas = completo && i.assunto == Assunto.NENHUM && Conversa.tem(i.conversa) && !(e.respondendo && e.deitado)
    val limpa = completo && i.limpavel && !e.respondendo && (i.tipo == Tipo.NOTIFICACAO || i.tipo == Tipo.RECADO)
    Box { Column(Modifier.padding(16.dp, 14.dp)) {
        val toque = if (completo) Modifier.clickable(remember { MutableInteractionSource() }, null) { s?.abrir(i) } else Modifier
        if (i.assunto != Assunto.NENHUM) TopoVivo(i, e.deitado, toque)
        else {
            Row(toque, verticalAlignment = if (falas) Alignment.Top else Alignment.CenterVertically) {
                Box { if (i.capa != null) { Foto(i.capa, 44.dp, 22.dp); Foto(i.icone, 18.dp, 5.dp, Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp).pousa(i.chave, i.icone, 5f)) } else Foto(i.icone, 44.dp, 11.dp, Modifier.pousa(i.chave, i.icone, 11f), falta = Ic.sino) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).heightIn(min = 44.dp), Arrangement.Center) {
                    T(if (falas) i.grupo.ifEmpty { i.titulo } else i.titulo, 15, Modifier.padding(end = if (limpa) 28.dp else 0.dp), FontWeight.SemiBold)
                    if (falas) Falas(i, e)
                    else T(i.texto.ifEmpty { i.nomeApp }, 14, cor = LocalTinta.current.copy(.78f), linhas = if (!completo) 2 else if (e.respondendo && e.deitado) 1 else 6)
                }
                if (i.curto.isNotEmpty()) { Spacer(Modifier.width(8.dp)); T(i.curto, 15, peso = FontWeight.SemiBold, cor = cor(i)) }
                else if (temTempo(i)) { Spacer(Modifier.width(8.dp)); Tempo(i, 15, cor(i)) }
            }
            Trilha(i)
        }
        Medidas(i)
        if (i.chave == Relogio.FIM) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { val c = LocalCor.current(LARANJA)
            i.botoes.forEach { b -> Pastilha(b.texto, c.copy(.24f), c, Modifier.weight(1f)) { s?.acionar(b); s?.recolher() } } }
        else if (completo && i.botoes.isNotEmpty()) {
            val r = respondendo
            if (r == null) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { i.botoes.forEach { b ->
                Toque({ if (b.resposta != null) { s?.vibrar(); respondendo = b; e.respondendo = true } else { s?.acionar(b); s?.recolher() } },
                    Modifier.weight(1f).height(42.dp).background(LocalTinta.current.copy(.16f), CircleShape).padding(horizontal = 8.dp)) { Justo(b.texto, 14, FontWeight.Medium, LocalTinta.current) } // com três botões, "Marcar como lida" não cabe em 14
            } } else {
                var txt by remember { mutableStateOf(e.rascunhos[i.chave].orEmpty()) }; val foco = remember { FocusRequester() }; val mandar = { if (txt.isNotBlank()) s?.responder(i.chave, i.botoes.firstOrNull { it.resposta != null && it.resposta.resultKey == r.resposta?.resultKey } ?: r, txt.trim()) }
                LaunchedEffect(Unit) { delay(120); runCatching { foco.requestFocus() } }
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().background(LocalTinta.current.copy(.14f), RoundedCornerShape(22.dp)).padding(start = 16.dp, end = 5.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (txt.isEmpty()) T(r.resposta?.label?.toString()?.ifBlank { null } ?: tr("Mensagem", "Message"), 15, cor = CINZA)
                        BasicTextField(txt, { txt = it; if (it.isEmpty()) e.rascunhos.remove(i.chave) else e.rascunhos[i.chave] = it }, Modifier.fillMaxWidth().focusRequester(foco), textStyle = TextStyle(LocalTinta.current, 15.sp), cursorBrush = SolidColor(VERDE), singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { mandar() }))
                    }
                    BotaoRedondo(Ic.enviar, tr("Enviar", "Send"), 34.dp, 20.dp, if (txt.isBlank()) Color(0xFF48484A) else Color(0xFF0A84FF), Color.White) { mandar() }
                }
                // Embaixo do campo: ao começar a escrever elas somem sem tirar o campo do lugar.
                val prontas = remember(r, i.sugestoes) { Conversa.prontas(r.resposta?.choices.orEmpty().map { it.toString() }, i.sugestoes, Ajustes.atual.respostas, (e.telaLargura - 20f).coerceAtMost(420f) - 32f) }
                AnimatedVisibility(txt.isEmpty() && !e.deitado && prontas.isNotEmpty(), enter = fadeIn(tween(180)), exit = fadeOut(tween(100))) { Row(Modifier.padding(top = 8.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    prontas.forEach { p -> Toque({ s?.vibrar(); s?.responder(i.chave, i.botoes.firstOrNull { it.resposta != null && it.resposta.resultKey == r.resposta?.resultKey } ?: r, p) },
                        Modifier.weight(Conversa.peso(p)).height(38.dp).background(LocalTinta.current.copy(.16f), CircleShape).padding(horizontal = 8.dp), descricao = tr("Enviar $p", "Send $p")) { Justo(p, 14, FontWeight.Medium, LocalTinta.current) } } } }
            }
        }
    }
        // Longe dos outros botões, porque apaga de verdade.
        if (limpa) Toque({ s?.limpar(i) }, Modifier.align(Alignment.TopEnd).size(46.dp), descricao = tr("Limpar", "Clear")) { Box(Modifier.size(26.dp).background(LocalTinta.current.copy(.16f), CircleShape), Alignment.Center) { Icone(Ic.fechar, CINZA, 15.dp) } }
    }
}

// ---------- atividades ao vivo: tudo dispara por mudança e termina em menos de 1,5 s ----------

/** De 0 a 1 uma vez só, a cada [chave] nova. */
@Composable
private fun umaVez(chave: Any?): FloatState {
    val poupa = LocalPoupa.current; val v = remember { mutableFloatStateOf(1f) }
    LaunchedEffect(chave, poupa) {
        if (poupa) { v.floatValue = 1f; return@LaunchedEffect }
        val ini = withFrameMillis { it }
        do { withFrameMillis { v.floatValue = ((it - ini) / 900f).coerceAtMost(1f) } } while (v.floatValue < 1f)
    }
    return v
}

/**
 * Leva um valor até [alvo] com mola. Passos menores que [minimo] só mudam de lugar: um download que anda 1% por segundo não pode manter a tela
 * desenhando. Com [chave], parte de onde a pessoa viu pela última vez, para o marcador andar também quando o cartão estava fechado.
 */
@Composable
private fun deslize(alvo: Float, chave: String?, minimo: Float): Animatable<Float, AnimationVector1D> {
    val poupa = LocalPoupa.current
    val a = remember(chave) { Animatable(if (poupa || chave == null) alvo else Central.vistoAte[chave] ?: 0f, .001f) }
    var chegou by remember(chave) { mutableStateOf(false) }
    LaunchedEffect(alvo, poupa, chave) {
        if (!poupa && !chegou && a.value != alvo) delay(260) // deixa o cartão abrir antes de andar
        chegou = true; if (chave != null) Central.vistoAte[chave] = alvo
        if (poupa || abs(alvo - a.value) < minimo) a.snapTo(alvo) else a.animateTo(alvo, spring(.74f, 170f))
    }
    return a
}

/** Minutos de uma atividade. Quem chama só se refaz quando o texto muda, uma vez por minuto. */
@Composable
private fun minutos(i: Item): String {
    val t = relogio(i.pausadoEm < 0, 15_000); val atual by rememberUpdatedState(i)
    val s by remember { derivedStateOf { Vivos.minutos(Regras.contagem(atual, t.longValue), atual.regressiva) } }
    return s
}

/** Seta da próxima curva, como o app de mapas mandou. Quando é um desenho de uma cor só, acompanha a cor do texto. */
@Composable
private fun Seta(b: Bitmap, lado: Dp, m: Modifier = Modifier) {
    val img = remember(b) { b.asImageBitmap() }
    val tinge = remember(b) { runCatching { val px = IntArray(256); Bitmap.createScaledBitmap(b, 16, 16, true).getPixels(px, 0, 16, 0, 0, 16, 16); Vivos.silhueta(px) }.getOrDefault(false) }
    Image(img, null, m.size(lado).then(if (tinge) Modifier else Modifier.clip(RoundedCornerShape(lado * .22f))), contentScale = ContentScale.Fit, colorFilter = if (tinge) ColorFilter.tint(LocalTinta.current) else null)
}

/** O certo do fim: o disco salta e o traço se desenha. */
@Composable
private fun Certo(chave: String, lado: Dp, m: Modifier = Modifier) {
    val poupa = LocalPoupa.current; val t = remember(chave) { Animatable(if (poupa) 1f else 0f) }
    LaunchedEffect(chave, poupa) { if (poupa) t.snapTo(1f) else t.animateTo(1f, tween(640, 140, LinearEasing)) }
    Canvas(m.size(lado).graphicsLayer()) {
        val v = t.value; val k = (v / .5f).coerceAtMost(1f) - 1f; val salto = (1f + 2.7f * k * k * k + 1.7f * k * k).coerceAtLeast(0f)
        drawCircle(VERDE, size.minDimension * .45f * salto)
        val f = ((v - .4f) / .6f).coerceIn(0f, 1f); if (f <= 0f) return@Canvas
        val a = Offset(size.width * .31f, size.height * .52f); val b = Offset(size.width * .445f, size.height * .655f); val c = Offset(size.width * .69f, size.height * .37f)
        val l = size.minDimension * .095f; val dobra = .34f
        drawLine(Color.White, a, a + (b - a) * (f / dobra).coerceAtMost(1f), l, StrokeCap.Round)
        if (f > dobra) drawLine(Color.White, b, b + (c - b) * ((f - dobra) / (1f - dobra)), l, StrokeCap.Round)
    }
}

private val NUMERO = Regex("^(\\d+(?:[.,:h]\\d+)*)\\s*(\\D{0,9})$")
/** Número grande com a unidade menor ao lado: 8 min, 200 m, 62%. Texto sem número fica num tamanho normal. */
@Composable
private fun Grande(s: String, cor: Color, m: Modifier = Modifier, maior: Int = 30) {
    val n = remember(s) { NUMERO.find(s) }; val tam = if (n == null) 16 else if (s.length <= 6) maior else if (s.length <= 8) maior * 4 / 5 else maior * 2 / 3
    val escrito = remember(s, tam) { buildAnnotatedString {
        if (n == null) append(s) else { append(n.groupValues[1]); val u = n.groupValues[2].trim(); if (u.isNotEmpty()) { append("\u2009"); withStyle(SpanStyle(fontSize = (tam * .56f).sp)) { append(u) } } }
    } }
    BasicText(escrito, m, TextStyle(color = cor, fontSize = tam.sp, fontWeight = FontWeight.SemiBold, lineHeight = (tam * 1.15f).sp, fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}

private data class Linhas(val frase: String, val titulo: String, val texto: String)
/** Título e detalhe. Só uma frase nova desliza; número que muda dentro da mesma frase troca no lugar, sem animação. */
@Composable
private fun Frases(i: Item, tam: Int, menor: Int, linhasT: Int, linhasD: Int, m: Modifier = Modifier) {
    val poupa = LocalPoupa.current; val tinta = LocalTinta.current; val detalhe = i.texto.ifEmpty { if (i.assunto == Assunto.ROTA) "" else i.chegada }
    val agora = remember(i.titulo, detalhe, i.nomeApp) { Linhas(Vivos.frase(i), i.titulo.ifEmpty { i.nomeApp }, detalhe) }
    // Aberto pela mudança, o cartão começa com o texto de antes e troca à vista da pessoa.
    val antes = remember(i.chave) { Central.trocas[i.chave]?.takeIf { it.para == i.titulo + "\n" + i.texto && SystemClock.elapsedRealtime() - it.em < 1500 }?.de }
    var virou by remember(i.chave) { mutableStateOf(poupa || antes == null) }
    if (!virou) LaunchedEffect(i.chave) { delay(420); virou = true }
    val alvo = if (virou || antes == null) agora else Linhas(Vivos.frase(antes), antes.titulo.ifEmpty { antes.nomeApp }, antes.texto)
    AnimatedContent(alvo, m, {
        if (poupa) EnterTransition.None togetherWith ExitTransition.None using null
        else (slideInVertically(tween(320, 70)) { it / 2 } + fadeIn(tween(260, 90))) togetherWith (slideOutVertically(tween(200)) { -it / 2 } + fadeOut(tween(140))) using null
    }, Alignment.CenterStart, "frase", { it.frase }) { q ->
        Column(desfoque(4.dp)) {
            T(q.titulo, tam, peso = FontWeight.SemiBold, linhas = linhasT)
            if (q.texto.isNotEmpty()) T(q.texto, menor, cor = tinta.copy(.72f), linhas = linhasD)
        }
    }
}

/** O que anda na trilha. */
private fun marcador(i: Item) = when {
    i.concluido -> Ic.certo
    i.assunto == Assunto.ENCOMENDA -> Ic.caixa
    i.assunto == Assunto.CORRIDA -> if ("moto" in i.texto.lowercase().replace("motorista", "")) Ic.moto else Ic.carro
    i.assunto == Assunto.ENTREGA -> Ic.moto
    i.assunto == Assunto.ROTA -> Ic.rota
    else -> null
}

/** Trilha com trechos e o marcador que desliza. Posição e enchimento são lidos só no desenho: andar não refaz nem mede nada. */
@Composable
private fun Trilha(i: Item, fina: Boolean = false) {
    val alvo = Vivos.posicao(i) ?: return
    val c = if (i.concluido || i.cor == -1) LocalCor.current(VERDE) else cor(i); val fundo = LocalTinta.current.copy(.2f); val ajuste = LocalCor.current
    val marca = if (fina) null else marcador(i); val anda = i.rastreador.takeIf { !fina && !i.concluido }; val pos = deslize(alvo, i.chave, if (fina) .02f else .008f)
    // Começo, fim e cor de cada trecho. Nulo é a cor da atividade; com cor própria, o que falta fica da mesma cor, mais fraco, como o trânsito na rota.
    val partes = remember(i.trechos, i.marcos, i.etapas, ajuste) {
        if (i.trechos.isNotEmpty()) i.trechos.map { Triple(it.ini.coerceIn(0f, 1f), it.fim.coerceIn(0f, 1f), if (it.cor == 0) null else ajuste(Color(it.cor))) }
        else (listOf(0f) + i.marcos.ifEmpty { if (i.etapas > 1) List(i.etapas - 1) { (it + 1f) / i.etapas } else emptyList() } + 1f).zipWithNext { a, b -> Triple(a, b, null) }
    }
    val paradas = if (fina) emptyList() else i.pontos; val vazio = if (LocalTinta.current == Color.Black) Color.White else Color.Black
    // O desenho do app pode ser deitado (até 40 por 20): guarda a proporção.
    val largo = if (anda != null) 24.dp * (anda.width.toFloat() / anda.height.coerceAtLeast(1)).coerceIn(.6f, 1.7f) else 28.dp
    val temMarca = marca != null || anda != null; val alto = if (temMarca) 28.dp else if (fina) 4.dp else if (paradas.isNotEmpty()) 12.dp else 6.dp
    val dito = if (i.concluido) tr("Concluído", "Completed") else if (i.progresso == null && i.etapa >= 0) tr("Etapa ${i.etapa + 1} de ${i.etapas}", "Step ${i.etapa + 1} of ${i.etapas}") else tr("${(alvo * 100).toInt()}% concluído", "${(alvo * 100).toInt()}% complete")
    Row(Modifier.padding(top = if (fina) 5.dp else if (temMarca) 8.dp else 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!fina && i.icInicio != null) { Seta(i.icInicio, 18.dp); Spacer(Modifier.width(8.dp)) }
        Box(Modifier.weight(1f).height(alto).semantics { contentDescription = dito }.graphicsLayer().drawBehind {
            val h = if (fina) 4.dp.toPx() else 6.dp.toPx(); val y = (size.height - h) / 2; val vao = 3.dp.toPx(); val canto = CornerRadius(h / 2)
            val v = pos.value.coerceIn(0f, 1f); val beira = if (temMarca) largo.toPx() / 2 else 0f
            val cheio = if (v >= .999f) size.width else beira + v * (size.width - 2 * beira)
            partes.forEach { (ini, fim, propria) ->
                val a = ini * size.width + if (ini > .001f) vao / 2 else 0f; val b = fim * size.width - if (fim < .999f) vao / 2 else 0f
                if (b > a) { drawRoundRect(propria?.copy(.3f) ?: fundo, Offset(a, y), Size(b - a, h), canto); if (cheio > a) drawRoundRect(propria ?: c, Offset(a, y), Size(minOf(b, cheio) - a, h), canto) }
            }
            paradas.forEach { q -> val r = 6.dp.toPx(); val o = Offset((q.ini.coerceIn(0f, 1f) * size.width).coerceIn(r, maxOf(r, size.width - r)), size.height / 2); val cp = if (q.cor == 0) c else ajuste(Color(q.cor))
                drawCircle(vazio, r, o); drawCircle(if (o.x <= cheio) cp else cp.copy(.5f), 4.dp.toPx(), o) }
        }) {
            if (temMarca) Box(Modifier.fillMaxSize().graphicsLayer { translationX = pos.value.coerceIn(0f, 1f) * (size.width - largo.toPx()) }, Alignment.CenterStart) {
                if (anda != null) Image(remember(anda) { anda.asImageBitmap() }, null, Modifier.size(largo, 24.dp), contentScale = ContentScale.Fit)
                // Empina um pouco enquanto acelera e assenta ao chegar.
                else if (marca != null) Box(Modifier.size(28.dp).graphicsLayer { pos.value; rotationZ = (-pos.velocity * 7f).coerceIn(-14f, 14f) }.background(c, CircleShape), Alignment.Center) {
                    Icone(marca, if (c.luminance() > .35f) Color.Black else Color.White, 18.dp, Modifier.entra(Entra.SALTA, i.concluido).rotate(if (i.assunto == Assunto.ROTA && !i.concluido) 90f else 0f))
                }
            }
        }
        if (!fina && i.icFim != null) { Spacer(Modifier.width(8.dp)); Seta(i.icFim, 18.dp) }
    }
}

/** A parte de cima do cartão de uma atividade ao vivo. Os botões continuam por conta do cartão. */
@Composable
private fun TopoVivo(i: Item, deitado: Boolean, m: Modifier) {
    val c = if (i.cor == -1) LocalCor.current(VERDE) else cor(i)
    Column(m) {
        if (i.assunto == Assunto.ROTA && !i.concluido) TopoRota(i, deitado, c) else TopoEtapa(i, deitado, c)
        if (i.assunto != Assunto.DOWNLOAD || i.trechos.isNotEmpty()) Trilha(i)
        // Lido uma vez por atualização e ao abrir: não precisa de relógio.
        val velho = remember(i) { Movimento.parada(i, NotifService.ativo?.paradaHa(i.chave) ?: 0L) }
        if (velho != null) T(velho, 12, Modifier.padding(top = 8.dp), cor = CINZA)
    }
}
@Composable
private fun TopoRota(i: Item, deitado: Boolean, c: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val passo = remember(i.titulo, i.texto) { Vivos.frase(i) }
        if (i.capa != null) Seta(i.capa, 54.dp, Modifier.entra(Entra.SALTA, passo)) else Foto(i.icone, 46.dp, 12.dp, falta = Ic.rota)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (i.curto.isNotEmpty()) Grande(i.curto, LocalTinta.current, maior = 32)
            Frases(i, if (i.curto.isNotEmpty()) 16 else 18, 14, if (deitado) 1 else 2, 1)
        }
    }
    val chega = if (i.chegada.isNotEmpty()) i.chegada else if (temTempo(i)) minutos(i) else ""
    if (chega.isNotEmpty()) T(chega, 14, Modifier.padding(top = 10.dp).fillMaxWidth(), FontWeight.Medium, c)
}
@Composable
private fun TopoEtapa(i: Item, deitado: Boolean, c: Color) = Row(verticalAlignment = Alignment.CenterVertically) {
    when {
        i.concluido -> Certo(i.chave, 46.dp)
        i.assunto == Assunto.DOWNLOAD && i.progresso != null -> { val a = deslize(i.progresso, i.chave, .03f); Anel({ a.value.coerceIn(0f, 1f) }, c, 46.dp, 4.dp) { Foto(i.icone, 25.dp, 7.dp, falta = Ic.progresso) } }
        i.capa != null -> Box { Foto(i.capa, 46.dp, 23.dp); Foto(i.icone, 19.dp, 5.dp, Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp).pousa(i.chave, i.icone, 5f)) }
        else -> Foto(i.icone, 46.dp, 12.dp, Modifier.pousa(i.chave, i.icone, 12f), falta = Ic.sino)
    }
    Spacer(Modifier.width(12.dp))
    Frases(i, 17, 14, if (deitado) 1 else 2, if (deitado) 1 else 2, Modifier.weight(1f))
    val n = when {
        i.concluido -> ""
        i.curto.isNotEmpty() -> i.curto
        temTempo(i) -> minutos(i)
        i.assunto == Assunto.DOWNLOAD && i.progresso != null -> "${(i.progresso * 100).toInt()}%"
        else -> ""
    }
    val lugar = Modifier.padding(start = 10.dp).widthIn(max = 128.dp)
    if (n.isNotEmpty()) { if (LocalPoupa.current || i.assunto !in Vivos.COM_ETAPA) Grande(n, c, lugar)
        else AnimatedContent(n, lugar, { rola(Movimento.sentido(initialState, targetState)) }, Alignment.CenterEnd, "numero") { Box(desfoque(4.dp)) { Grande(it, c) } } }
}

/** O que aparece ao tocar na ilha em repouso. */
@Composable
private fun CartaoCentral(p: Prefs, s: IslandService?, e: Estado) {
    val ctx = LocalContext.current
    val bat = remember { ctx.getSystemService(android.os.BatteryManager::class.java) }
    val v = remember { bat.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) }; val carga = remember { bat.isCharging }
    val data = remember { java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern(tr("EEEE, d 'de' MMMM", "EEEE, MMMM d"), java.util.Locale.forLanguageTag(tr("pt-BR", "en-US")))).replaceFirstChar { it.uppercase() } }
    val todos by Central.continuos.collectAsState(); val correndo = Relogio.TIMER in todos; val lado = if (e.telaLargura < 350f) 40.dp else 46.dp; val lar = LocalCor.current(LARANJA)
    Column(Modifier.padding(18.dp, 14.dp, 18.dp, 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T(data, 15, Modifier.weight(1f), peso = FontWeight.SemiBold)
            if (carga) Icone(Ic.raio, LocalCor.current(VERDE), 14.dp)
            Spacer(Modifier.width(3.dp)); T("$v%", 14, peso = FontWeight.SemiBold, cor = LocalCor.current(if (v <= 20) VERMELHO else VERDE)); Spacer(Modifier.width(6.dp)); Pilha(v, LocalCor.current(if (v <= 20) VERMELHO else VERDE))
        }
        Row(Modifier.padding(top = 14.dp).fillMaxWidth(), Arrangement.SpaceBetween) {
            val f = LocalTinta.current.copy(.16f)
            BotaoRedondo(Ic.lanterna, tr("Lanterna", "Flashlight"), lado, 22.dp, if (e.lanterna) Color(0xFFFFD60A) else f, if (e.lanterna) Color.Black else LocalTinta.current) { s?.vibrar(); s?.lanterna() }
            listOf(1, 5, 10).forEach { m -> Toque({ s?.vibrar(); s?.recolher(); Relogio.somar(ctx, m * 60_000L) }, Modifier.size(lado).background(lar.copy(.24f), CircleShape), descricao = if (correndo) tr("Somar $m minutos ao timer", "Add $m minutes to the timer") else tr("Timer de $m minutos", "$m-minute timer")) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { T(if (correndo) "+$m" else "$m", 15, peso = FontWeight.SemiBold, cor = lar); T("min", 9, cor = lar) } } }
            BotaoRedondo(Ic.timer, tr("Cronômetro", "Stopwatch"), lado, 22.dp, f) { s?.vibrar(); if (Relogio.CRONO in todos) s?.trocar(Relogio.CRONO) else { s?.recolher(); Relogio.cronometro(ctx) } }
            BotaoRedondo(Ic.celular, tr("Capturar a tela", "Take a screenshot"), lado, 20.dp, f) { s?.captura() }
        }
        if (p.favoritos.isNotEmpty()) Row(Modifier.padding(top = 16.dp).fillMaxWidth(), Arrangement.SpaceAround) {
            p.favoritos.forEach { k -> val ic = remember(k) { Imagem.app(ctx, k) }; if (ic != null) Toque({ s?.abrirApp(k) }, descricao = Imagem.nome(ctx, k)) { Foto(ic, 52.dp, 13.dp) } }
        }
    }
}

@Composable
private fun Cartao(i: Item?, p: Prefs, s: IslandService?, e: Estado, completo: Boolean) {
    when (i?.tipo) {
        null -> CartaoCentral(p, s, e)
        Tipo.MUSICA -> CartaoMusica(i, p, s, e)
        Tipo.CHAMADA -> CartaoChamada(i, s)
        Tipo.ALARME -> CartaoAlarme(i, s)
        Tipo.GRAVACAO -> CartaoGravacao(i, s)
        Tipo.APARELHO -> CartaoAparelho(i, e)
        Tipo.TIMER, Tipo.CRONOMETRO -> CartaoTempo(i, s)
        Tipo.LANTERNA -> Row(Modifier.padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icone(Ic.lanterna, cor(i), 30.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { T(tr("Lanterna", "Flashlight"), 16, peso = FontWeight.SemiBold); T(tr("Ligada", "On"), 14, cor = CINZA)
                val f by Sistema.forca.collectAsState()
                if (f >= 0f) Correr("lanterna", f, tr("Força da lanterna", "Flashlight brightness"), true, arrastou = { it?.let(Sistema::mudarForca) }) { Sistema.mudarForca(it) }
            }
            Toque({ s?.lanterna(); s?.recolher() }, Modifier.background(LocalTinta.current.copy(.18f), CircleShape).padding(18.dp, 11.dp)) { T(tr("Apagar", "Turn off"), 14, peso = FontWeight.SemiBold) }
        }
        else -> CartaoTexto(i, s, e, completo)
    }
}

@Composable
fun Pose(modelo: String, lado: Dp, m: Modifier = Modifier) {
    val c = LocalContext.current; val k = remember(modelo) { Modelo3D.entries.firstOrNull { it.name == modelo } } ?: return
    val b by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, k) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Aparelhos.pose(c, k)?.asImageBitmap() } }
    Box(m.size(lado)) { b?.let { Image(it, null, Modifier.fillMaxSize()) } }
}
/** O aparelho que acabou de conectar: a animação toca uma vez e para na pose final. */
@Composable
private fun CartaoAparelho(i: Item, e: Estado) {
    val c = LocalContext.current; val poupa = LocalPoupa.current; val lado = if (e.deitado) 120.dp else 196.dp
    val m = remember(i.modelo) { Modelo3D.entries.firstOrNull { it.name == i.modelo } } ?: return
    val filme by produceState<android.graphics.drawable.Drawable?>(null, m, poupa) { value = if (poupa) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Aparelhos.filme(c, m) } }
    DisposableEffect(filme) { val f = filme as? android.graphics.drawable.AnimatedImageDrawable; onDispose { f?.stop() } }
    val entra = remember { Animatable(.7f) }; LaunchedEffect(filme != null || poupa) { if (filme != null || poupa) entra.animateTo(1f, spring(.62f, 260f)) }
    val figura: @Composable () -> Unit = { Box(Modifier.size(lado).graphicsLayer { scaleX = entra.value; scaleY = entra.value; alpha = ((entra.value - .7f) / .2f).coerceIn(0f, 1f) }) {
        if (poupa) Pose(i.modelo, lado) else filme?.let { f -> androidx.compose.ui.viewinterop.AndroidView({ android.widget.ImageView(it) }, Modifier.fillMaxSize()) { v -> if (v.drawable !== f) { v.setImageDrawable(f); (f as? android.graphics.drawable.AnimatedImageDrawable)?.start() } } } } }
    val texto: @Composable () -> Unit = {
        T(i.titulo, 19, peso = FontWeight.SemiBold, alinhar = TextAlign.Center); Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(i.texto, 14, cor = CINZA)
            if (i.valor >= 0) { val n = LocalCor.current(if (i.valor <= 20) VERMELHO else VERDE); Spacer(Modifier.width(10.dp)); Pilha(i.valor, n); Spacer(Modifier.width(6.dp)); T("${i.valor}%", 14, peso = FontWeight.SemiBold, cor = n, algarismos = true) }
        }
    }
    if (e.deitado) Row(Modifier.fillMaxWidth().padding(18.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { figura(); Spacer(Modifier.width(18.dp)); Column { texto() } }
    else Column(Modifier.fillMaxWidth().padding(20.dp, 12.dp, 20.dp, 20.dp), horizontalAlignment = Alignment.CenterHorizontally) { figura(); Spacer(Modifier.height(4.dp)); texto() }
}

/** Barra larga da tela de bloqueio, no lugar em que fica a Now Bar da Samsung. */
@Composable
private fun Barra(i: Item, p: Prefs, s: IslandService?, e: Estado) = Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    if (i.tipo == Tipo.MUSICA) Foto(i.capa, 40.dp, 10.dp)
    else if (i.assunto == Assunto.ROTA && i.capa != null && !i.concluido) Seta(i.capa, 38.dp)
    else Box(Modifier.size(40.dp), Alignment.Center) { if (i.icone != null) Foto(i.icone, 36.dp, 10.dp, falta = Ic.sino) else Esquerda(i, 44.dp) }
    Spacer(Modifier.width(10.dp))
    if (i.assunto != Assunto.NENHUM) Column(Modifier.weight(1f)) {
        Frases(i, 14, 12, 1, 1)
        if (i.assunto != Assunto.DOWNLOAD && i.assunto != Assunto.ROTA) Trilha(i, fina = true)
    } else Column(Modifier.weight(1f)) {
        T(i.titulo.ifEmpty { tr("Desbloqueado", "Unlocked") }, 14, peso = FontWeight.SemiBold)
        if (i.texto.isNotEmpty()) T(i.texto, 12, cor = CINZA)
    }
    if (i.tipo == Tipo.MUSICA) BotaoRedondo(if (i.tocando) Ic.pausar else Ic.tocar, if (i.tocando) tr("Pausar", "Pause") else tr("Tocar", "Play"), 40.dp, 26.dp) { s?.vibrar(); Som.alternar(i.chave) }
    else if (i.tipo !in setOf(Tipo.NOTIFICACAO, Tipo.FONE, Tipo.SOM, Tipo.DESBLOQUEIO, Tipo.FOCO, Tipo.REDE) && !saiu(i)) Direita(i, p, 40.dp)
}

/** Desenho de uma forma pronta, usado pela ilha real e pela prévia dos ajustes. */
@Composable
fun Miolo(forma: Forma, i: Item?, p: Prefs, s: IslandService?, e: Estado, espaco: Espaco = Espaco()) {
    CompositionLocalProvider(LocalTinta provides tintaDe(p), LocalCor provides remember(p) { ajusteDe(p) }, LocalPoupa provides (e.economia && p.pararNaEconomia || semMovimento())) {
        // Aviso e aberta passam pelo mesmo lugar: quando um vira o outro, o cartão só cresce, não é refeito.
        if (ehCartao(forma, i, p)) Cartao(i, p, s, e, forma == Forma.EXPANDIDA)
        else if (forma == Forma.COMPACTA || forma == Forma.AVISO) Pilula(i, p, p.altura.dp, espaco)
        else if (forma == Forma.BARRA && i != null) Barra(i, p, s, e)
    }
}

/** Aviso que abre em cartão em vez de caber na pílula. */
private fun emCartao(i: Item?, p: Prefs) = i?.tipo == Tipo.APARELHO && !saiu(i) || i?.tipo == Tipo.VIVO || i?.tipo == Tipo.PROGRESSO || i?.tipo == Tipo.NOTIFICACAO && p.aviso == Aviso.CARTAO
private val CLARAO = setOf(Tipo.APARELHO, Tipo.CARGA, Tipo.FRACA, Tipo.FONE, Tipo.CHAMADA, Tipo.ALARME, Tipo.NOTIFICACAO)
private data class Quadro(val forma: Forma, val item: Item?)
private fun ehCartao(f: Forma, i: Item?, p: Prefs) = f == Forma.EXPANDIDA || f == Forma.AVISO && emCartao(i, p)
/** O que conta como outra cena. Na pílula o tipo entra: a notificação com texto vira só o ícone do recado. */
private fun cena(q: Quadro, p: Prefs) = when { ehCartao(q.forma, q.item, p) -> "C"; q.forma == Forma.COMPACTA || q.forma == Forma.AVISO -> "P" + q.item?.tipo; else -> q.forma.name } + "|" + q.item?.chave

/**
 * Leva um valor até [alvo] sem recompor ninguém: quem desenha lê o valor na etapa de medida. Um alvo novo no meio do caminho herda a velocidade;
 * com [firme], só a parte dela que não faz passar do alvo.
 */
@Composable
private fun anda(alvo: Float, mola: SpringSpec<Float>, firme: Boolean, perto: Float = .4f): Animatable<Float, AnimationVector1D> {
    val a = remember { Animatable(alvo, perto) }; val canal = remember { Channel<Float>(Channel.CONFLATED) }; val m by rememberUpdatedState(mola); val f by rememberUpdatedState(firme)
    SideEffect { canal.trySend(alvo) }
    LaunchedEffect(canal) { for (n in canal) launch { if (n != a.targetValue) a.animateTo(n, spring(m.dampingRatio, m.stiffness, perto), if (f) Movimento.segura(a.value, n, a.velocity, m.stiffness) else a.velocity) } }
    return a
}
/** Tamanho lido na medida: a animação da pílula não refaz o que está dentro dela. */
private fun Modifier.medida(l: () -> Float, a: () -> Float) = layout { m, _ ->
    val w = (l() * density).roundToInt().coerceAtLeast(0); val h = (a() * density).roundToInt().coerceAtLeast(0)
    val c = m.measure(Constraints.fixed(w, h)); layout(w, h) { c.place(0, 0) }
}
/** Pílula e cartão numa forma só; o canto acompanha a altura. */
private class CantoIlha(private val pilula: Float, private val raio: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        CantoContinuo(Movimento.canto(size.height / density.density, pilula, raio).dp).createOutline(size, layoutDirection, density)
}

@Composable
fun Ilha(e: Estado, s: IslandService) {
    // Letra muito grande ou muito pequena do sistema não pode estourar a pílula; o zoom da tela já vem na densidade.
    val d = LocalDensity.current; val p by Ajustes.fluxo.collectAsState()
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceIn(.9f, if (e.expandida) 1.3f else 1.12f)), LocalTinta provides tintaDe(p), LocalCor provides remember(p) { ajusteDe(p) }, LocalPoupa provides (e.economia && p.pararNaEconomia || semMovimento())) { IlhaViva(e, s) }
}

/** Resumo de uma atividade: ícone, nome e o número que interessa. Usado nas prévias da pilha. */
@Composable
private fun Resumo(i: Item, larg: Dp) = Row(Modifier.padding(start = 7.dp, end = 11.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
    if (i.tipo == Tipo.MUSICA) Foto(i.capa, 22.dp, 6.dp) else Esquerda(i, 32.dp)
    Spacer(Modifier.width(6.dp)); if (larg >= 62.dp || !temTempo(i) && i.curto.isEmpty()) T(i.titulo.ifEmpty { i.nomeApp }, 12, Modifier.weight(1f, false).widthIn(max = larg), FontWeight.SemiBold)
    val c = cor(i)
    if (temTempo(i)) { Spacer(Modifier.width(6.dp)); Tempo(i, 12, c, curto = true) }
    else if (i.curto.isNotEmpty()) { Spacer(Modifier.width(6.dp)); T(i.curto, 12, cor = c) }
}

@Composable
private fun IlhaViva(e: Estado, s: IslandService) {
    val bruto by Ajustes.fluxo.collectAsState(); val p = remember(bruto, e.cameraTam) { bruto.copy(altura = maxOf(bruto.altura, (e.cameraTam + 5f).toInt().coerceAtMost(48))) }
    val inteiro = e.expandida || e.bloqueado && p.bloqueio == Bloqueio.EMBAIXO // aqui o detalhe aparece
    val brutos by remember(inteiro) { if (inteiro) Central.continuos else Central.continuos.distinctUntilChanged { a, b -> Regras.mesmaPilula(a, b) } }.collectAsState(Central.continuos.value); val pref by Central.preferida.collectAsState(); val avBruto by Central.aviso.collectAsState()
    // Com a tela bloqueada, o que é privado perde o conteúdo aqui, uma vez só, antes de chegar a qualquer desenho ou leitor de tela.
    val oculta = e.bloqueado && p.esconderTexto
    val todos = remember(brutos, oculta, e.bloqueado) { brutos.let { m -> if (e.bloqueado) m.filterValues { !it.secreto } else m }.let { m -> if (oculta) m.mapValues { it.value.naTrava() } else m } }
    // O que a pessoa tirou da frente com o dedo. Compara com o conteúdo de verdade, e não com o da tela de bloqueio.
    val marcas by Escondidas.marcas.collectAsState(); val fora = remember(brutos, marcas) { if (marcas.isEmpty()) emptySet() else brutos.values.filter { Escondidas.fora(it, marcas) }.mapTo(HashSet<String>()) { it.chave } }
    val etapa by Central.etapa.collectAsState()
    LaunchedEffect(avBruto) { avBruto?.let { Escondidas.esquecer(it.chave) } }; LaunchedEffect(etapa?.n) { etapa?.let { if (SystemClock.elapsedRealtime() - it.em < 1500) Escondidas.esquecer(it.chave) } }
    LaunchedEffect(e.expandida, e.aberto) { if (e.expandida) Escondidas.esquecer(e.aberto) }
    val av = remember(avBruto, oculta, e.bloqueado) { avBruto?.takeIf { !(e.bloqueado && it.secreto) }?.let { if (oculta) it.naTrava() else it } }
    val itens = remember(todos, e.deitado, p.deitado) { if (e.deitado && p.deitado == Deitado.IMPORTANTE) todos.filterValues { Regras.importa(it) } else todos }
    val naIlha = remember(itens, fora) { if (fora.isEmpty()) itens else itens.filterKeys { it !in fora } }
    val arr = remember(naIlha, pref) { Regras.arranjar(naIlha.values, pref) }; val chamando = arr.principal?.chamando == true && e.chamadaMenor != arr.principal.chave && !e.naChamada
    val embaixo = e.bloqueado && p.bloqueio == Bloqueio.EMBAIXO && !e.respondendo // para escrever, sobe: o teclado ocupa a parte de baixo
    val urgente = chamando || av?.chave == Relogio.FIM // o alarme está tocando: a pessoa precisa de onde calar
    val some = !p.ligada || (!urgente && (e.deitado && p.deitado == Deitado.NADA || e.cheia || e.appOculto && !e.bloqueado)) || (e.bloqueado && p.bloqueio == Bloqueio.OCULTA)
    // Aberta, a ilha mostra só o que a pessoa abriu; um aviso novo espera a vez.
    val item = if (chamando) arr.principal else if (e.expandida) (if (av?.chave == e.aberto) av else itens[e.aberto]) else av ?: arr.principal
    val forma = when {
        some -> Forma.OCULTA
        e.expandida || chamando -> Forma.EXPANDIDA
        embaixo -> if (item != null) Forma.BARRA else Forma.OCULTA
        av != null -> Forma.AVISO
        item != null -> Forma.COMPACTA
        (p.repouso || e.ajustando || fora.any { it in itens }) && !e.deitado -> Forma.REPOUSO // com algo escondido, o contorno fica: é nele que se desliza para trazer de volta
        else -> Forma.OCULTA
    }
    LaunchedEffect(some, e.expandida) { if (some && e.expandida) s.recolher() }
    LaunchedEffect(av?.chave, arr.principal?.chave) { s.conferirTrava() } // desbloqueio que o sistema não avisou não pode deixar o texto escondido
    // Telefone tocando passa na frente de qualquer cartão; o que estava escrito fica guardado.
    val toca = arr.principal?.chamando == true
    LaunchedEffect(chamando) { if (chamando) s.recolher() }
    LaunchedEffect(toca) { if (!toca) e.chamadaMenor = null; s.conferirCheia() }
    // Se o que estava aberto terminou, a ilha fecha em vez de trocar de assunto na mão da pessoa.
    LaunchedEffect(e.expandida, item == null) { if (e.expandida && e.aberto.isNotEmpty() && item == null) s.recolher() }

    val dens = LocalDensity.current
    val cartao = ehCartao(forma, item, p)
    val largCartao = (e.telaLargura - 20f).coerceAtMost(420f)
    val medidas = remember { mutableStateMapOf<String, Float>() }; val chaveCartao = item?.chave.orEmpty(); var ultimaMedida by remember { mutableFloatStateOf(120f) }; val medida = medidas[chaveCartao] ?: item?.let { Alturas.palpite(Alturas.modelo(it, forma, e.deitado, dens.fontScale)) } ?: ultimaMedida
    // Espaço que sobra entre o relógio e os ícones; com o zoom da tela maior, a barra de status encolhe em dp.
    // Bloqueada e ainda sem nenhuma medida (logo depois de ligar o aparelho), só o contorno da câmera: o nome da operadora pode ser longo.
    val fixo = if (e.bloqueado && p.medirBarra && e.barraDir == 0f) e.cameraTam + 8f else (if (e.deitado) p.limite.toFloat() else p.limite * (e.telaLargura / 360f).coerceAtMost(1f)).coerceAtLeast(110f)
    val meio = e.telaLargura / 2 + e.cameraX + p.deslocX; val mediu = p.medirBarra && e.barraDir > 0f
    val livreE = if (mediu) (meio - e.barraEsq - FOLGA).coerceIn(maxOf(e.cameraTam / 2 + 3f, 14f), 100f) else minOf(fixo / 2, meio - 2f).coerceAtLeast(e.cameraTam / 2 + 3f); val livreD = if (mediu) (e.barraDir - meio - FOLGA).coerceIn(maxOf(e.cameraTam / 2 + 3f, 14f), 100f) else minOf(fixo / 2, e.telaLargura - meio - 2f).coerceAtLeast(e.cameraTam / 2 + 3f)
    // Durante o arrasto, "para" diz o sentido: 1 é a próxima, -1 é a anterior.
    val arrasto = remember { Animatable(0f) }; val puxa = remember { Animatable(0f) } // puxa: o cartão aberto cede para cima antes de fechar
    var dedo by remember { mutableStateOf(false) } // só com o dedo na tela: na volta da mola não há para onde ir
    LaunchedEffect(forma == Forma.OCULTA) { arrasto.snapTo(0f); dedo = false }
    val para by remember { derivedStateOf { if (!dedo) 0 else if (arrasto.value < -5f) 1 else if (arrasto.value > 5f) -1 else 0 } }
    val bolas = forma == Forma.COMPACTA && (p.previas == Previas.SEMPRE || (p.previas == Previas.DESLIZANDO && para != 0))
    val minimo = metadeMinima(p, e.cameraTam)
    val lados = remember(arr, bolas, item, livreD, livreE, minimo) { if (bolas && item != null) {
        // Um risco aperta os dois lados da pílula: só entra se a capa continuar inteira.
        val dv = Regras.desvio(livreE, livreD, minimo); val k = e.cameraTam / 2 + 2f; val capa = p.altura * .94f
        var sobraR = livreD - maxOf(dv, 0f) - direitaMinima(item, p, e.cameraTam); if (livreE - k >= capa) sobraR = minOf(sobraR, livreD - 2 * dv - k - capa)
        Regras.riscos(arr.ordem, item.chave, (sobraR / PASSO).toInt().coerceAtLeast(0))
    } else emptyList() }
    val natural = if (item == null) (if (p.repouso || e.ajustando) p.largura.toFloat() else e.cameraTam + 30f) else (p.largura * .62f + 2 * lado(item, p, dens.fontScale)).coerceAtLeast(p.largura.toFloat())
    // A pílula fica presa à câmera; os riscos pendem à direita e nada passa por cima dos ícones da barra.
    val (justa, sai) = Regras.encaixe(livreE, livreD, natural, minimo, lados.size * PASSO)
    val espaco = remember(justa, sai, e.cameraTam, p.deslocX) { val c = e.cameraTam / 2 + 2f; val s2 = sai + p.deslocX; Espaco((justa / 2 - s2 - c).coerceAtLeast(0f), (justa / 2 + s2 - c).coerceAtLeast(0f)) }
    val vista = remember { arrayOf(espaco) }; if (item != null) vista[0] = espaco // ao sumir, o conteúdo se apaga no lugar em que estava
    val foge = if (cartao || forma == Forma.BARRA || embaixo) 0f else sai
    val larg = when {
        cartao -> largCartao
        forma == Forma.BARRA -> 232f
        forma == Forma.COMPACTA || forma == Forma.AVISO || forma == Forma.REPOUSO -> justa
        else -> 0f
    }
    val alt = when { cartao -> medida; forma == Forma.BARRA -> 58f; forma == Forma.OCULTA -> 0f; else -> p.altura.toFloat() }
    // A pilha: riscos à direita, prévia com nome enquanto o dedo desliza e fichas embaixo do cartão aberto.
    val escopo = rememberCoroutineScope(); var sentido by remember { mutableIntStateOf(0) }
    val alvo = if (item == null || forma == Forma.AVISO) null else if (para > 0) arr.proxima else if (para < 0) arr.anterior ?: arr.proxima else null; val ordem = remember(arr, itens, fora) { if (fora.isEmpty()) arr.ordem else Regras.emOrdem(itens.values) } // aberta, as escondidas também aparecem embaixo
    LaunchedEffect(sentido, item?.chave) { if (sentido != 0) { delay(400); sentido = 0 } }
    val fichas = if (forma != Forma.EXPANDIDA || chamando || e.respondendo && e.deitado) emptyList() else if (item == null) ordem.take(3) else Regras.riscos(ordem, item.chave, 3).ifEmpty { ordem.filter { it.chave != item.chave }.take(3) }
    val painel = forma == Forma.EXPANDIDA && item != null && !chamando && !(e.respondendo && e.deitado) // a ficha que leva ao painel com timer, lanterna e captura
    val dica = if (forma == Forma.COMPACTA && p.previas != Previas.NUNCA) alvo else null
    val poupa = e.economia && p.pararNaEconomia || semMovimento()
    // Abrir pode balançar um pouco e fechar quase nada. Entre os ícones da barra a mola não passa do alvo e nunca é lenta, qualquer que seja o ajuste.
    // Ao abrir, a largura chega na frente e quase não balança; a altura assenta com um respiro. A Velocidade já está no [Compasso].
    val abrir = remember(p.elastico, poupa) { spring(Movimento.freio(.08f, p.elastico, poupa), 700f, .4f) }; val abrirAlt = remember(p.elastico, poupa) { spring(Movimento.freio(.24f, p.elastico, poupa), 480f, .4f) }
    val fechar = remember(p.elastico, poupa) { spring(Movimento.freio(.05f, p.elastico, poupa), 720f, .4f) }
    val ajustar = remember(p.velocidade) { spring(1f, Movimento.rigidezBarra(p.velocidade), .4f) }; val nascer = remember { spring(1f, 520f, .4f) }
    val antesDe = remember { arrayOf(Quadro(Forma.OCULTA, null)) }; val eraCartao = ehCartao(antesDe[0].forma, antesDe[0].item, p)
    val mola = if (cartao) abrir else if (eraCartao) fechar else if (antesDe[0].forma == Forma.OCULTA && forma != Forma.OCULTA) nascer else ajustar
    // Quem anda junto usa a mesma mola: assim a beirada direita, soma de três valores, também nunca passa do lugar.
    val w = anda(larg, mola, !cartao); val h = anda(alt, if (cartao) abrirAlt else mola, !cartao); val riscoD = anda(lados.size.toFloat(), mola, true, .02f)
    val cru = remember { booleanArrayOf(cartao) } // a tela acendeu com o cartão já aberto e sem medida: a primeira vale na hora, sem encolher à vista
    val centro = anda(foge, mola, true); val eixo = anda(if (cartao || embaixo) 0f else e.cameraX + p.deslocX, mola, true)

    // A capa vai da pílula ao cartão, e volta, quando a mesma atividade muda de forma. Anda com a mola da largura.
    val via = anda(if (cartao) 1f else 0f, mola, !cartao, .002f); val voo = remember { Voo { via.value } }
    val viajante = remember(cartao, item?.chave, embaixo || poupa || forma == Forma.OCULTA) { val era = antesDe[0]
        item?.chave?.takeIf { !embaixo && !poupa && forma != Forma.OCULTA && era.forma != Forma.OCULTA && era.forma != Forma.BARRA && eraCartao != cartao && era.item?.chave == it } }
    voo.chave = viajante; voo.alvo = if (cartao) 1f else 0f; SideEffect { antesDe[0] = Quadro(forma, item) }

    val topo = if (embaixo) p.alturaBloqueio.toFloat() else if (p.autoY && e.cameraY != null) (e.cameraY!! - p.altura / 2f + p.deslocY).coerceAtLeast(0f) else (8f + p.deslocY).coerceAtLeast(0f)
    val extra = if (lados.isNotEmpty()) lados.size * PASSO + 4f else 0f
    val sobra = if (fichas.isNotEmpty() || painel || dica != null) 44f else 0f; val folgaLado = if (para != 0) 120f else 0f
    val antes = remember { floatArrayOf(0f, 0f) } // o que está saindo de cena ainda precisa do espaço dele
    // A janela cresce antes do movimento e encolhe depois dele; parada, tem o tamanho exato da ilha.
    val eixoFim = if (cartao || embaixo) 0f else e.cameraX + p.deslocX
    LaunchedEffect(larg, alt, topo, eixoFim, foge, extra, sobra, folgaLado, embaixo, e.respondendo, e.expandida, e.telaLargura, p.brilho) {
        val sobraJ = maxOf(sobra, antes[0]); val ladoJ = maxOf(folgaLado, antes[1])
        val folga = maxOf(26f, alt * .1f); val x = eixoFim; val lento = (coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f).coerceAtLeast(1f)
        val m = (maxOf(w.value, larg) + folga + ladoJ) / 2; val c = centro.value
        s.janela(m - minOf(c, foge, 0f), m + maxOf(c, foge, 0f) + maxOf(extra, riscoD.value * PASSO), maxOf(h.value, alt) + sobraJ + (if (embaixo) 0f else topo) + folga, x, embaixo, if (embaixo) topo else 0f, forma != Forma.OCULTA)
        snapshotFlow { abs(w.value - larg) < .6f && abs(h.value - alt) < .6f && abs(riscoD.value - lados.size) < .03f && abs(centro.value - foge) < .5f && arrasto.value == 0f }.first { it }; delay(((if (sobraJ > sobra || ladoJ > folgaLado) 170 else 90) * lento).toLong()); antes[0] = sobra; antes[1] = folgaLado
        if (forma == Forma.OCULTA) s.janela(0f, 0f, 0f, 0f, embaixo, 0f)
        else { val n = larg / 2 + (if (p.brilho) 8f else 1f); s.janela(n - foge, n + foge + extra, alt + sobra + (if (embaixo) 0f else topo) + (if (p.brilho) 14f else 2f), x, embaixo, if (embaixo) topo else 0f) }
    }

    // Um clarão no contorno quando algo chega; na bateria fraca são três, com um tremor.
    val clarao = remember { Animatable(0f) }; val tremor = remember { Animatable(0f) }; var corClarao by remember { mutableStateOf(Color.White) }
    val acende = item?.takeIf { forma != Forma.OCULTA && (it.tipo == Tipo.MUSICA && it.tocando || it.tipo in CLARAO && !saiu(it)) }
    LaunchedEffect(acende?.chave, acende?.musica.takeIf { acende?.tipo == Tipo.MUSICA }) {
        if (acende == null || poupa) { clarao.snapTo(0f); tremor.snapTo(0f); return@LaunchedEffect }
        if (acende.tipo == Tipo.MUSICA) { if (e.faixa == acende.musica) { clarao.animateTo(0f, tween(200)); return@LaunchedEffect }; e.faixa = acende.musica } // voltar de um aviso não acende de novo
        corClarao = Color(acende.cor); val vezes = if (acende.tipo == Tipo.FRACA) 3 else 1
        if (vezes == 3) launch { tremor.snapTo(1f); tremor.animateTo(0f, tween(620, easing = LinearEasing)) }
        repeat(vezes) { clarao.animateTo(1f, tween(190)); clarao.animateTo(0f, tween(if (vezes == 3) 260 else 900)) }
    }
    // Etapa nova: um clarão só. O número da etapa impede que ele se repita ao trocar de forma ou acender a tela.
    val lume = remember { Animatable(0f) }; var corLume by remember { mutableStateOf(Color.White) }; val ajuste = LocalCor.current
    LaunchedEffect(etapa?.n, item != null && item.chave == etapa?.chave, forma == Forma.OCULTA) {
        val f = etapa; val dono = item
        if (f == null || dono == null || poupa || dono.chave != f.chave || forma == Forma.OCULTA || f.n <= Central.acendeu || SystemClock.elapsedRealtime() - f.em > 1500) { if (lume.value > 0f) lume.animateTo(0f, tween(160)); return@LaunchedEffect }
        Central.acendeu = f.n; corLume = if (f.fim || dono.cor == -1) VERDE else ajuste(Color(dono.cor))
        lume.animateTo(1f, tween(190)); lume.animateTo(0f, tween(800))
    }

    val visivel by remember { derivedStateOf { w.value >= 1f && h.value >= 1f } }
    // O aviso inteiro, e não só a chave: a segunda mensagem da mesma conversa atualiza o cartão no lugar e também conta como vista. Com a tela apagada o desenho ainda se refaz, mas ninguém vê.
    LaunchedEffect(av, visivel, forma) { if (visivel && s.telaLigada && av != null && item?.chave == av.chave && forma != Forma.OCULTA) Chegadas.viu(av.chave) }
    if (!visivel) return
    val atual by rememberUpdatedState(item); val formaAgora by rememberUpdatedState(forma)
    val itensAgora by rememberUpdatedState(naIlha.values); val pAgora by rememberUpdatedState(p); val temFora by rememberUpdatedState(fora.any { it in itens }); val baixoAgora by rememberUpdatedState(embaixo)
    // Esconde o de verdade: o item da tela de bloqueio pode estar sem o texto.
    val esconder = { i: Item -> s.vibrar(); Escondidas.esconder(Central.continuos.value[i.chave] ?: i) }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { if (formaAgora == Forma.EXPANDIDA && atual?.chamando != true) s.recolher() } }.pointerInput(Unit) {
        var dx = 0f; var dy = 0f; var abriu = false; val lim = 22.dp.toPx(); val vt = VelocityTracker()
        val solto = { Central.aviso.value == null || e.expandida }
        val podeTrocar = { solto() && itensAgora.size > 1 && atual != null && atual?.chamando != true }
        // Só onde dá para trazer de volta: deitada ou embaixo não sobra contorno para deslizar.
        val podeSumir = { formaAgora == Forma.COMPACTA && !e.deitado && itensAgora.size == 1 && atual != null && atual?.chamando != true }
        val podeVoltar = { formaAgora == Forma.REPOUSO && temFora }
        fun solta(vel: Float) { dedo = false; escopo.launch { puxa.animateTo(0f, spring(.7f, 500f, .1f)) }; escopo.launch { arrasto.animateTo(0f, spring(.8f, 500f, .1f), (vel * .5f).coerceIn(-300f, 300f)) } }
        detectDragGestures({ dx = 0f; dy = 0f; abriu = false; vt.resetTracking(); dedo = true }, {
            val i = atual; val v = vt.calculateVelocity(); val vx = v.x / density; val vy = v.y / density; val x = dx / density; val y = dy / density
            if (abriu) {} // a cortina já desceu no meio do gesto
            else if (abs(dx) > abs(dy)) { if (Movimento.passou(x, vx)) {
                if (Central.aviso.value != null && !e.expandida) Central.fecharAviso()
                else if (podeTrocar() && i != null) {
                    val passo = if (dx < 0) 1 else -1; val outra = Regras.vizinha(itensAgora, i.chave, passo)
                    s.vibrar(); sentido = passo; if (e.expandida && outra != null) s.trocar(outra) else Central.preferida.value = outra
                } else if (podeSumir() && i != null) esconder(i) else if (podeVoltar()) { s.vibrar(); Escondidas.mostrar() }
            } } else if (Movimento.passou(y, vy)) {
                if (dy < 0) { if (i?.chamando == true && formaAgora == Forma.EXPANDIDA) { e.chamadaMenor = i.chave; s.recolher() } else if (e.expandida) s.recolher() else if (Central.aviso.value != null) Central.fecharAviso() }
                else if (formaAgora == Forma.AVISO) { if (i?.tipo == Tipo.NOTIFICACAO || i != null && i.assunto != Assunto.NENHUM) s.expandir(i) else Central.fecharAviso() } else if (formaAgora != Forma.EXPANDIDA) s.gesto(pAgora.baixo, i)
            }
            solta(vx)
        }, { solta(0f) }) { c, d ->
            vt.addPointerInputChange(c); c.consume(); dx += d.x; dy += d.y
            // A cortina desce ao passar do limite, sem esperar o dedo soltar.
            if (!abriu && dy > lim && dy > abs(dx) * 1.5f && formaAgora != Forma.EXPANDIDA && formaAgora != Forma.AVISO && (pAgora.baixo == Gesto.NOTIFICACOES || pAgora.baixo == Gesto.PAINEL)) { abriu = true; s.gesto(pAgora.baixo, atual) }
            if (!abriu && abs(dx) > abs(dy) && (podeTrocar() || podeSumir() || podeVoltar())) { val x = Movimento.borracha(dx / density * .7f, ARRASTO); escopo.launch { arrasto.snapTo(x) } }
            else if (!abriu && abs(dy) > abs(dx) && formaAgora == Forma.EXPANDIDA && !baixoAgora) { val y = Movimento.borracha(dy.coerceAtMost(0f) / density * .6f, 40f); escopo.launch { puxa.snapTo(y) } }
        }
    }, if (embaixo) Alignment.BottomCenter else Alignment.TopCenter) {
        val fio = p.fio && LocalConfiguration.current.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val pilula = if (forma == Forma.BARRA) 58f else p.altura.toFloat(); val shape = remember(pilula, p.raio) { CantoIlha(pilula, p.raio.toFloat()) }
        // Afunda ao encostar. Encolhe em vez de crescer: a janela tem o tamanho exato da ilha e ao lado há ícones.
        var preme by remember { mutableStateOf(false) }; val fundo = animateFloatAsState(if (preme && forma != Forma.EXPANDIDA) .96f else 1f, spring(1f, 1200f), label = "preme")
        val segurou = { if (formaAgora != Forma.EXPANDIDA) { val i = atual; if (Central.aviso.value != null) { if (i?.tipo == Tipo.NOTIFICACAO || i != null && i.assunto != Assunto.NENHUM) s.expandir(i) else Central.fecharAviso() } else { s.vibrar(); s.gesto(pAgora.segurar, i) } } }
        val tocou = { val i = atual; if (formaAgora != Forma.EXPANDIDA) { if (i?.tipo == Tipo.NOTIFICACAO) s.abrir(i) else if (i != null && i.tipo.prioridade == 0 && Central.aviso.value?.chave == i.chave) Central.fecharAviso() else s.gesto(pAgora.toque, i) } }
        val dito = tr("Ilha. ", "Island. ") + (item?.let { listOf(it.titulo, it.texto, it.curto).filter(String::isNotEmpty).distinct().joinToString(", ") } ?: if (temFora) tr("Atividade escondida", "Hidden activity") else tr("Sem atividade", "No activity"))
        val leitor: SemanticsPropertyReceiver.() -> Unit = {
            contentDescription = dito
            if (forma == Forma.EXPANDIDA) customActions = listOf(CustomAccessibilityAction(tr("Fechar", "Close")) { if (atual?.chamando == true) e.chamadaMenor = atual?.chave; s.recolher(); true })
            else {
                role = Role.Button; onClick(if (item == null || item.tipo.prioridade > 0 || av?.chave != item.chave) p.toque.nome else if (item.tipo == Tipo.NOTIFICACAO) tr("Abrir", "Open") else tr("Fechar", "Close")) { tocou(); true }; onLongClick(if (forma == Forma.AVISO) tr("Ver mais", "See more") else p.segurar.nome) { segurou(); true }
                customActions = buildList {
                    if (forma != Forma.AVISO) add(CustomAccessibilityAction(tr("Expandir", "Expand")) { s.expandir(atual); true })
                    if (naIlha.size > 1 && forma == Forma.COMPACTA) add(CustomAccessibilityAction(tr("Próxima atividade", "Next activity")) { Central.preferida.value = Regras.vizinha(itensAgora, atual?.chave, 1); true })
                    if (item != null && !item.chamando && (forma == Forma.AVISO || forma == Forma.COMPACTA && !e.deitado)) add(CustomAccessibilityAction(if (forma == Forma.AVISO) tr("Dispensar", "Dismiss") else tr("Esconder", "Hide")) { if (Central.aviso.value != null) Central.fecharAviso() else atual?.let(esconder); true })
                    if (forma == Forma.AVISO && item?.chave == Relogio.FIM) item.botoes.forEach { b -> add(CustomAccessibilityAction(b.texto) { s.acionar(b); true }) }
                    if (temFora) add(CustomAccessibilityAction(tr("Mostrar as escondidas", "Show hidden ones")) { Escondidas.mostrar(); true })
                }
            }
        }
        // Mais baixa que a pílula, ela fica centrada na câmera: nasce e some no furo, e não na borda de cima.
        Box(Modifier.offset { val sobe = (p.altura - h.value).coerceAtLeast(0f) / 2; IntOffset(((eixo.value + centro.value) * density).roundToInt(), if (embaixo) 0 else ((topo + sobe) * density).roundToInt()) }
            .graphicsLayer { translationX = (arrasto.value.coerceIn(-ARRASTO, ARRASTO) + 5f * tremor.value * sin(tremor.value * 34f)) * density; scaleX = fundo.value * (1f + puxa.value / 400f); scaleY = fundo.value * (1f + puxa.value / ENCOLHE); if (puxa.value != 0f) transformOrigin = TransformOrigin(.5f, 0f) }
            .medida({ w.value }, { h.value }).fundoIlha(p, item?.cor ?: -1, shape, fio && (item != null || cartao))
            .drawWithCache { var o: Outline? = null; val tr = Stroke(3.5.dp.toPx()); fun beira() = o ?: shape.createOutline(size, layoutDirection, this).also { o = it }
                onDrawWithContent { drawContent(); val a = clarao.value; if (a > .01f) drawOutline(beira(), corClarao.copy(a), style = tr); val b = lume.value; if (b > .01f) drawOutline(beira(), corLume.copy(b), style = tr) } }
            .pointerInput(p.toqueDuplo) {
                detectTapGestures(
                    onPress = { preme = true; Central.segurarAviso(); try { tryAwaitRelease() } finally { preme = false; Central.largarAviso() } }, // o aviso não fecha com o dedo em cima dele
                    onDoubleTap = if (p.toqueDuplo == Gesto.NADA) null else { _ -> if (formaAgora != Forma.EXPANDIDA) s.gesto(pAgora.toqueDuplo, atual) },
                    onLongPress = { segurou() }, onTap = { tocou() })
            }.then(if (forma == Forma.EXPANDIDA || forma == Forma.BARRA) Modifier.semantics(properties = leitor) else Modifier.clearAndSetSemantics(leitor))) {
            val origem = TransformOrigin(.5f, if (embaixo) 1f else 0f)
            AnimatedContent(Quadro(forma, item), Modifier.fillMaxSize().drawWithContent { drawContent(); voo.desenhar(this, largCartao * density) }, {
                if (initialState.forma == targetState.forma && sentido != 0 && initialState.item != null && targetState.item != null)
                    (slideInHorizontally(spring(.78f, 420f)) { sentido * it / 2 } + fadeIn(tween(180))) togetherWith (slideOutHorizontally(tween(170)) { -sentido * it / 2 } + fadeOut(tween(120))) using null
                else (fadeIn(tween(150, 20)) + scaleIn(tween(180), .88f, origem)) togetherWith (fadeOut(tween(90)) + scaleOut(tween(110), .94f, origem)) using null
            }, if (embaixo) Alignment.BottomCenter else Alignment.TopCenter, "miolo", { cena(it, p) }) { q ->
                val c = ehCartao(q.forma, q.item, p); val pista = remember(c) { Pista(voo, c) }
                CompositionLocalProvider(LocalPista provides pista) { if (c) Box(desfoque(9.dp).wrapContentSize(Alignment.TopCenter, true).requiredWidth(largCartao.dp).onSizeChanged { val v = with(dens) { it.height.toDp().value }; if (medidas.size > 40) medidas.clear(); medidas[q.item?.chave.orEmpty()] = v; q.item?.takeIf { !e.respondendo }?.let { Alturas.guardar(Alturas.modelo(it, q.forma, e.deitado, dens.fontScale), v) }; if (q.item?.chave == atual?.chave) { ultimaMedida = v; if (cru[0]) { cru[0] = false; escopo.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { h.snapTo(v) } } } }.onPlaced { pista.chao = it }) {
                    // Empurra o conteúdo para baixo da câmera.
                    Box(Modifier.padding(top = if (embaixo || (e.deitado && e.cameraY == null)) 0.dp else (p.altura - 12).coerceAtLeast(0).dp)) { Miolo(q.forma, q.item, p, s, e) }
                } else Box((if (embaixo) Modifier.fillMaxSize() else Modifier.fillMaxWidth().requiredHeight(p.altura.dp)).then(desfoque(5.dp)).onPlaced { pista.chao = it }) { Miolo(q.forma, q.item, p, s, e, vista[0]) } } // a pílula tem a altura dela mesmo dentro de um cartão que ainda encolhe
            }
        }
        Riscos(lados, { riscoD.value }, { eixo.value + centro.value + w.value / 2 }, topo, p, arrasto) { sentido = 1; Central.preferida.value = it.chave; s.expandir(it) }
        // Para onde vou: aparece embaixo da pílula enquanto o dedo desliza.
        AnimatedVisibility(dica != null, Modifier.offset { IntOffset((eixo.value * density).roundToInt(), ((topo + p.altura + 8f) * density).roundToInt()) }, enter = fadeIn(tween(120)) + scaleIn(spring(.6f, 600f), .7f), exit = fadeOut(tween(120)) + scaleOut(tween(140), .8f)) {
            var ult by remember { mutableStateOf(dica) }; if (dica != null) ult = dica
            ult?.let { b -> Box(Modifier.height(32.dp).fundoIlha(p, b.cor, CircleShape, fio), Alignment.Center) { CompositionLocalProvider(LocalPoupa provides true) { Resumo(b, 120.dp) } } }
        }
        AnimatedVisibility(fichas.isNotEmpty() || painel, Modifier.offset { IntOffset(0, ((if (embaixo) -h.value - 8f else topo + h.value * (1f + puxa.value / ENCOLHE) + 8f) * density).roundToInt()) }, enter = fadeIn(tween(180, 120)) + scaleIn(spring(.65f, 500f), .8f), exit = fadeOut(tween(60))) {
            Row(Modifier.widthIn(max = largCartao.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                fichas.forEach { b -> Toque({ s.vibrar(); sentido = 1; s.trocar(b.chave) }, Modifier.weight(1f, false).height(34.dp).fundoIlha(p, b.cor, CircleShape, fio), descricao = tr("Trocar para ${b.titulo}", "Switch to ${b.titulo}")) { Resumo(b, ((largCartao - 40f) / fichas.size - 52f).coerceIn(34f, 120f).dp) } }
                if (painel) Toque({ s.vibrar(); s.trocar("") }, Modifier.size(34.dp).fundoIlha(p, -1, CircleShape, fio), descricao = tr("Abrir o painel da ilha", "Open the island panel")) { Icone(Ic.mais, LocalTinta.current, 18.dp) }
            }
        }
    }
}

/** Quanto cada risco ocupa ao lado da pílula, em dp. */
/** Respiro entre a ilha e os ícones da barra, em dp. */
private const val FOLGA = 3f
private const val PASSO = 9f
/** Até onde a pílula acompanha o dedo, em dp; pouco, para não passar por cima do sinal. */
private const val ARRASTO = 14f
/** Quanto o cartão encolhe ao ser puxado para cima: menor, encolhe mais. */
private const val ENCOLHE = 220f
/** Espaço à direita do centro da câmera para o conteúdo da pílula não ficar atrás dela. */
private fun direitaMinima(i: Item, p: Prefs, camera: Float) = camera / 2 + 3f + p.altura * .32f + if (i.tipo.prioridade == 0 || i.curto.isNotEmpty() || temTempo(i)) TEXTO else 20f
/** A menor metade de pílula em que cabe qualquer conteúdo; é igual para todos para a pílula não andar de um para o outro. */
private fun metadeMinima(p: Prefs, camera: Float) = camera / 2 + 3f + p.altura * .32f + TEXTO
private const val TEXTO = 32f

/**
 * A pilha ao lado da pílula: uma beirada por atividade, a mais próxima maior. O risco diz o que é sem ícone:
 * a cor é a do app, timer e entregas enchem de baixo para cima, música são três traços e notificação tem o ponto.
 * É um desenho parado: só muda quando a atividade muda.
 */
@Composable
private fun Riscos(l: List<Item>, qtd: () -> Float, borda: () -> Float, topo: Float, p: Prefs, arrasto: Animatable<Float, AnimationVector1D>, f: (Item) -> Unit) {
    var ultimos by remember { mutableStateOf(l) }; if (l.isNotEmpty()) ultimos = l
    val tem by remember { derivedStateOf { qtd() >= .02f } }; if (!tem) return
    val aj = LocalCor.current; val agora = relogio(ultimos.any { it.total > 0 && it.pausadoEm < 0 }, 15_000) // o timer desce aos poucos, sem relógio de segundo
    ultimos.forEachIndexed { k, i ->
        fun esc() = (qtd() - k).coerceIn(0f, 1f) // lido só na posição e no desenho
        // Cada risco é um arco que repete a ponta redonda da pílula; o raio abre pouco, para o último continuar curvo.
        val h = p.altura.toFloat(); val r = h / 2 + 1f + PASSO / 2 + k * 2.5f; val a = asin((h * (.38f - .02f * k) / r).coerceIn(.1f, .95f))
        val bl = r * (1 - cos(a)) + FAIXA; val ba = 2 * r * sin(a) + FAIXA; val arco = remember(r, a) { Arco(r, a) }
        Box(Modifier.offset { IntOffset(((borda() + 1f + (k + .5f) * PASSO * esc() + FAIXA / 2 - bl / 2) * density).roundToInt(), ((topo + (h - ba) / 2) * density).roundToInt()) }.size(bl.dp, ba.dp)
            .graphicsLayer { val x = arrasto.value.coerceIn(-ARRASTO, ARRASTO); val vai = if (k == 0 && x < 0) -x / ARRASTO else 0f; val esc = esc(); scaleY = esc * (1f + .1f * vai); translationX = (x + 2f * vai) * density; alpha = esc }
            .fundoIlha(p, i.cor, arco).drawBehind { risco(i, r, a, agora.longValue, aj) })
    }
    // Um alvo de toque só, mais largo que os riscos e entrando um pouco na pílula: abre a atividade mais perto do dedo.
    val dentro = 14f; val alvo = dentro + l.size * PASSO + 8f
    val lista by rememberUpdatedState(l); val abre by rememberUpdatedState(f)
    if (l.isNotEmpty()) Box(Modifier.offset { IntOffset(((borda() - dentro + alvo / 2) * density).roundToInt(), 0) }.size(alvo.dp, (topo + p.altura).dp).pointerInput(Unit) {
        detectTapGestures { o -> lista.getOrNull(((o.x / density - dentro) / PASSO).toInt().coerceIn(0, lista.lastIndex.coerceAtLeast(0)))?.let(abre) }
    }.semantics { contentDescription = l.joinToString(", ") { it.titulo } })
}
private const val FAIXA = 8f
/** Faixa curva de pontas redondas: um pedaço de anel de raio [r] dp, de -[a] a +[a] radianos, encostado à direita da caixa. */
private class Arco(private val r: Float, private val a: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val d = density.density; val e = FAIXA * d / 2; val raio = r * d; val g = a * 180f / PI.toFloat(); val c = Offset(size.width - e - raio, size.height / 2)
        fun ponta(s: Int) = Rect(c + Offset(raio * cos(a), s * raio * sin(a)), e)
        return Outline.Generic(Path().apply {
            arcTo(Rect(c, raio + e), -g, 2 * g, true); arcTo(ponta(1), g, 180f, false)
            arcTo(Rect(c, raio - e), g, -2 * g, false); arcTo(ponta(-1), 180f - g, 180f, false); close()
        })
    }
}
private fun androidx.compose.ui.graphics.drawscope.DrawScope.risco(i: Item, r: Float, a: Float, agora: Long, aj: (Color) -> Color) {
    val c = aj(Color(i.cor).let { if (it == Color.White && Vivos.posicao(i) != null) VERDE else it })
    val l = 3.dp.toPx(); val raio = r.dp.toPx(); val g = a * 180f / PI.toFloat(); val centro = Offset(size.width - FAIXA.dp.toPx() / 2 - raio, size.height / 2)
    val ponta = l / 2 / raio * 180f / PI.toFloat() // a ponta redonda não conta no comprimento
    fun traco(de: Float, ate: Float, cor: Color = c) = drawArc(cor, -g + 2 * g * de + ponta, (2 * g * (ate - de) - 2 * ponta).coerceAtLeast(.1f), false, centro - Offset(raio, raio), Size(raio * 2, raio * 2), style = Stroke(l, cap = StrokeCap.Round))
    when {
        i.tipo == Tipo.MUSICA -> { traco(0f, .24f, c.copy(.7f)); traco(.32f, .68f); traco(.76f, 1f, c.copy(.7f)) }
        i.tipo == Tipo.RECADO -> { traco(0f, .18f); traco(.32f, 1f, c.copy(.75f)) }
        Vivos.posicao(i) != null || i.total > 0 -> {
            val fr = Vivos.posicao(i) ?: (Regras.contagem(i, agora).toFloat() / i.total).coerceIn(0f, 1f)
            traco(0f, 1f, c.copy(.3f)); traco((1f - fr).coerceAtMost(.88f), 1f)
        }
        else -> traco(0f, 1f)
    }
}
