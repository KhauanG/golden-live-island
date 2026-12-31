package com.khauan.ilha

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.roundToInt

internal val ROXO_BOTAO = Color(0xFF7A5AE0) // com letra branca em cima; o roxo claro só dá 3,1 de contraste
private val CARTAO = Color(0xFF1C1C1E); private val LINHA = Color(0xFF38383A); private val ROXO = Color(0xFF9B7BFF); private val SEC = Color(0xFF98989F); private val VERDE = Color(0xFF30D158)

enum class Tela(private val pt: String, private val en: String) { INICIO(NOME, NOME), FORMATO("Tamanho e posição", "Size and position"), VISUAL("Aparência", "Appearance"), ATIVIDADES("Atividades", "Activities"), NOTIFICACOES("Notificações", "Notifications"), GESTOS("Gestos", "Gestures"), ONDE("Onde aparece", "Where it shows"), BATERIA("Bateria", "Battery"), FAVORITOS("Apps favoritos", "Favorite apps"), SEM_AVISO("O que cada app mostra", "What each app shows"), RESPOSTAS("Respostas prontas", "Quick replies"), SEM_ILHA("Esconder em apps", "Hide in apps"), COPIA("Cópia dos ajustes", "Settings backup"), APARELHOS("Aparelhos em 3D", "Devices in 3D"), SAUDE("Saúde da ilha", "Island health"), VERSAO("Atualizações", "Updates"), RELATO("Enviar feedback", "Send feedback");
    val nome get() = tr(pt, en)
}

class MainActivity : ComponentActivity() {
    companion object { /** Um seletor de arquivo está aberto por cima: a resposta dele precisa encontrar a tela de pé. */ var esperando = false }
    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    private var solta = false; private var onde = Tela.INICIO
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Ajustes.iniciar(this); enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(0), androidx.activity.SystemBarStyle.dark(0))
        if (b == null) { esperando = false; Tela.entries.firstOrNull { it.name == intent?.getStringExtra("tela") }?.let { onde = it }; Novidades.aoAbrir(this) } else onde = Tela.entries.firstOrNull { it.name == b.getString("onde") } ?: onde
        mostrar()
    }
    private fun mostrar() { solta = false; setContent { Telas(onde) { onde = it } } }
    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putString("onde", onde.name) }
    override fun onStart() { super.onStart(); h.removeCallbacks(soltar); if (solta) mostrar() }
    override fun onStop() { super.onStop(); Ajustes.gravarJa(); if (!esperando) h.postDelayed(soltar, 15_000) }
    override fun onDestroy() { super.onDestroy(); h.removeCallbacks(soltar); if (isFinishing) Imagem.aliviar() }
    /** Como a ilha segue viva no mesmo processo, o sistema nunca pede de volta a memória desta tela. Fora de vista ela é desmontada, e volta no mesmo lugar. */
    private val soltar = Runnable { solta = true; setContentView(android.view.View(this)); Imagem.aliviar() }
    override fun onResume() { super.onResume(); Rotas.liberar(this); Conexoes.liberou() }
}

fun temAcess(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(":").any { ComponentName.unflattenFromString(it) == ComponentName(c, IslandService::class.java) }
fun temNotif(c: Context) = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty().split(":").any { ComponentName.unflattenFromString(it) == ComponentName(c, NotifService::class.java) }
fun abrirLeitor(c: Context) { runCatching { c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(c, NotifService::class.java).flattenToString())) }.onFailure { c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
fun temPost(c: Context) = android.os.Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

@Composable
fun Telas(inicial: Tela = Tela.INICIO, mudou: (Tela) -> Unit = {}) {
    var tela by remember { mutableStateOf(inicial) }; LaunchedEffect(tela) { mudou(tela) }
    val volta = when (tela) { Tela.INICIO -> null; Tela.FAVORITOS -> Tela.GESTOS; Tela.SEM_AVISO, Tela.RESPOSTAS -> Tela.NOTIFICACOES; Tela.SEM_ILHA -> Tela.ONDE; else -> Tela.INICIO }
    BackHandler(volta != null) { tela = volta!! }
    val guarda = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    fun fundo(t: Tela) = when (t) { Tela.INICIO -> 0; Tela.FAVORITOS, Tela.SEM_AVISO, Tela.SEM_ILHA, Tela.RESPOSTAS -> 2; else -> 1 }
    AnimatedContent(tela, Modifier.fillMaxSize().background(Color.Black), {
        val d = if (fundo(targetState) < fundo(initialState)) -1 else 1
        (slideInHorizontally(tween(260)) { it / 4 * d } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(260)) { -it / 6 * d } + fadeOut(tween(140)))
    }, label = "tela") { t -> guarda.SaveableStateProvider(t) { Pagina(t, volta) { tela = it } } }
}

@Composable
private fun Pagina(t: Tela, volta: Tela?, ir: (Tela) -> Unit) {
    val p by Ajustes.fluxo.collectAsState()
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 14.dp).imePadding()) {
        if (volta != null) Row(Modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { ir(volta) }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icone(Ic.seta, ROXO, 26.dp, Modifier.graphicsLayer { scaleX = -1f }); T(volta.nome, 17, cor = ROXO) }
        T(t.nome, 32, Modifier.padding(20.dp, if (volta == null) 26.dp else 2.dp, 20.dp, 10.dp).semantics { heading() }, FontWeight.Bold, linhas = 2)
        if (t in listOf(Tela.FAVORITOS, Tela.SEM_AVISO, Tela.SEM_ILHA)) { ListaApps(t, p); return@Column }
        if (t == Tela.FORMATO || t == Tela.VISUAL) { Previa(p); MostrarAoAjustar() }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 28.dp)) {
            when (t) {
                Tela.INICIO -> Inicio(p, ir); Tela.FORMATO -> Formato(p); Tela.VISUAL -> VisualTela(p); Tela.ATIVIDADES -> Atividades(p); Tela.NOTIFICACOES -> Notificacoes(p, ir); Tela.RESPOSTAS -> Respostas(p)
                Tela.GESTOS -> Gestos(p, ir); Tela.ONDE -> Onde(p, ir); Tela.BATERIA -> Bateria(p); Tela.COPIA -> Copia(); Tela.APARELHOS -> AparelhosTela(p); Tela.SAUDE -> SaudeTela(p); Tela.VERSAO -> VersaoTela(p); Tela.RELATO -> RelatoTela(); else -> {}
            }
        }
    }
}

// ---------- peças ----------
@Composable
internal fun Grupo(titulo: String? = null, rodape: String? = null, c: @Composable ColumnScope.() -> Unit) {
    if (titulo != null) T(titulo, 13, Modifier.padding(16.dp, 22.dp, 16.dp, 7.dp), cor = SEC) else Spacer(Modifier.height(18.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CARTAO), content = c)
    if (rodape != null) T(rodape, 13, Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp), cor = SEC, linhas = Int.MAX_VALUE)
}
@Composable internal fun Div() = Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(.5.dp).background(LINHA))
@Composable
private fun Interruptor(v: Boolean) {
    val x by animateDpAsState(if (v) 22.dp else 2.dp, spring(.8f, 700f), label = "x"); val c by animateColorAsState(if (v) VERDE else Color(0xFF39393D), label = "c")
    Box(Modifier.size(51.dp, 31.dp).clip(CircleShape).background(c)) { Box(Modifier.offset(x, 2.dp).size(27.dp).background(Color.White, CircleShape)) }
}
@Composable
internal fun Chave(nome: String, v: Boolean, sub: String? = null, ultimo: Boolean = false, f: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(v, role = Role.Switch, onValueChange = f).heightIn(min = 52.dp).padding(16.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(nome, 16, linhas = 2); if (sub != null) T(sub, 13, cor = SEC, linhas = 3) }; Spacer(Modifier.width(12.dp)); Interruptor(v) }
    if (!ultimo) Div()
}
@Composable
internal fun Ir(nome: String, valor: String = "", icone: ImageVector? = null, fundo: Color = ROXO, ultimo: Boolean = false, f: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = f).heightIn(min = 52.dp).padding(16.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icone != null) { Box(Modifier.size(30.dp).background(fundo, RoundedCornerShape(8.dp)), Alignment.Center) { Icone(icone, Color.White, 18.dp) }; Spacer(Modifier.width(14.dp)) }
        T(nome, 16, Modifier.weight(1f), linhas = 2); if (valor.isNotEmpty()) T(valor, 15, cor = SEC); Icone(Ic.seta, Color(0xFF5A5A5F), 20.dp) }
    if (!ultimo) Div()
}
@Composable
private fun Regua(nome: String, v: Int, faixa: IntRange, un: String = "", ultimo: Boolean = false, f: (Int) -> Unit) {
    val meio = with(androidx.compose.ui.platform.LocalDensity.current) { 13.dp.toPx() } // metade da bolinha: ela para embaixo do dedo
    var larg by remember { mutableIntStateOf(1) }; val atual by rememberUpdatedState(f); val vv by rememberUpdatedState(v)
    fun por(x: Float) { val n = (faixa.first + ((x - meio) / (larg - 2 * meio).coerceAtLeast(1f)).coerceIn(0f, 1f) * (faixa.last - faixa.first)).roundToInt(); if (n != vv) atual(n) }
    Column(Modifier.padding(16.dp, 10.dp, 16.dp, 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { T(nome, 16, Modifier.weight(1f), linhas = 2)
            Passo1("−", tr("Diminuir $nome", "Decrease $nome")) { if (vv > faixa.first) atual(vv - 1) }
            T("$v$un", 15, Modifier.widthIn(min = 52.dp), cor = SEC, alinhar = TextAlign.Center, algarismos = true)
            Passo1("+", tr("Aumentar $nome", "Increase $nome")) { if (vv < faixa.last) atual(vv + 1) } }
        Box(Modifier.fillMaxWidth().height(48.dp).onSizeChanged { larg = it.width.coerceAtLeast(1) }
            .semantics { contentDescription = nome; stateDescription = "$v$un"; progressBarRangeInfo = ProgressBarRangeInfo(v.toFloat(), faixa.first.toFloat()..faixa.last.toFloat())
                setProgress { x -> val n = x.roundToInt().coerceIn(faixa); if (n != vv) atual(n); true } }.pointerInput(faixa) { detectTapGestures { por(it.x) } }
            .pointerInput(faixa) { detectHorizontalDragGestures { c, _ -> c.consume(); por(c.position.x) } }, Alignment.CenterStart) {
            val fr = ((v - faixa.first).toFloat() / (faixa.last - faixa.first)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0xFF39393D))) { Box(Modifier.fillMaxHeight().fillMaxWidth(fr).background(ROXO)) }
            Box(Modifier.offset { IntOffset(((larg - 26.dp.toPx()) * fr).roundToInt(), 0) }.size(26.dp).shadow(4.dp, CircleShape).background(Color.White, CircleShape))
        }
    }
    if (!ultimo) Div()
}
/** Um passo por toque; segurando, anda sozinho. */
@Composable
private fun Passo1(sinal: String, descricao: String, f: () -> Unit) {
    val s = remember { MutableInteractionSource() }; val ap by s.collectIsPressedAsState(); val faz by rememberUpdatedState(f); val andou = remember { booleanArrayOf(false) }
    LaunchedEffect(ap) { andou[0] = false; if (ap) { delay(400); while (true) { andou[0] = true; faz(); delay(60) } } }
    Box(Modifier.size(48.dp).graphicsLayer { alpha = if (ap) .6f else 1f }.clickable(s, null, role = Role.Button) { if (!andou[0]) faz() }.semantics { contentDescription = descricao }, Alignment.Center) { T(sinal, 22, cor = ROXO) }
}
@Composable
internal fun <E> Escolha(lista: List<E>, atual: E, nome: (E) -> String, f: (E) -> Unit) = lista.forEachIndexed { k, e ->
    Row(Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { f(e) }.semantics { selected = e == atual }.heightIn(min = 50.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { T(nome(e), 16, Modifier.weight(1f), linhas = 2); if (e == atual) Icone(Ic.certo, ROXO, 22.dp) }
    if (k < lista.lastIndex) Div()
}

// ---------- telas ----------
@Composable
private fun Inicio(p: Prefs, ir: (Tela) -> Unit) {
    val c = LocalContext.current; var n by remember { mutableIntStateOf(0) }; val escopo = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { n++ }
    val a = remember(n) { temAcess(c) }; val b = remember(n) { temNotif(c) }; val d = remember(n) { temPost(c) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { n++ }
    if (!a || !b || !d) {
        val prox = if (!a) 0 else if (!b) 1 else 2
        Grupo(tr("Falta liberar", "Permission needed"), tr("Se o Android mostrar \"Configuração restrita\", abra as informações do app no botão abaixo, toque nos três pontos no alto da tela e em \"Permitir configurações restritas\". Depois volte aqui.", "If Android shows \"Restricted setting\", open App info with the button below, tap the three dots at the top and choose \"Allow restricted settings\". Then come back here.")) {
            Passo(tr("Mostrar a ilha na tela", "Show the island on screen"), if (GALAXY) tr("Acessibilidade > Apps instalados > $NOME", "Accessibility > Installed apps > $NOME") else tr("Acessibilidade > $NOME", "Accessibility > $NOME"), a, prox == 0) { if (IslandTile.religar(c)) escopo.launch { delay(1500); n++ } else c.startActivity(IslandTile.acessibilidade()) }
            Div(); Passo(tr("Ler notificações e música", "Read notifications and music"), tr("Ative $NOME na lista", "Turn on $NOME in the list"), b, prox == 1) { abrirLeitor(c) }
            Div(); Passo(tr("Avisar o fim do timer", "Tell you when the timer ends"), tr("Permissão comum de notificação", "Regular notification permission"), d, prox == 2) { pedir.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        Grupo { Ir(tr("Informações do app", "App info"), icone = Ic.celular, fundo = Color(0xFF636366), ultimo = true) { c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))) } }
    }
    // Logo depois de abrir o processo o Android ainda está ligando os dois serviços: só acusa depois de um tempo.
    val assentou by produceState(vida() > FOLGA) { delay((FOLGA - vida()).coerceAtLeast(0)); value = true }
    val parada = remember(n, assentou) { a && assentou && IslandService.ativo == null }; val surda = remember(n, assentou) { b && assentou && NotifService.ativo == null }
    val nova = Novidades.estado.collectAsState().value as? Novidades.Estado.Nova
    if (nova != null) Grupo { Ir(tr("Versão ${nova.v.nome} disponível", "Version ${nova.v.nome} is available"), tr("Ver", "See"), Ic.progresso, ROXO, true) { ir(Tela.VERSAO) } }
    if (parada || surda) Grupo(tr("Precisa de atenção", "Needs attention")) { Ir(if (parada) tr("A ilha parou", "The island stopped") else tr("A leitura de notificações parou", "Notification reading stopped"), tr("Resolver", "Fix"), Ic.sino, Color(0xFFFF453A), true) { ir(Tela.SAUDE) } }
    val viva = remember(n, assentou) { IslandService.ativo != null }; val pode = remember { IslandTile.podeReligar(c) }; var desligar by remember { mutableStateOf(false) }
    Grupo(rodape = if (!a) tr("Se a Proteção Avançada do Android estiver ligada, ela impede a ilha de funcionar.", "If Android's Advanced Protection is on, it keeps the island from working.") else if (pode) tr("O botão $NOME do painel rápido desliga e liga tudo de uma vez. Segure nele para abrir estes ajustes.", "The $NOME quick settings tile turns everything off and on at once. Hold it to open these settings.") else tr("O botão $NOME do painel rápido esconde e mostra a ilha. Segure nele para abrir estes ajustes.", "The $NOME quick settings tile hides and shows the island. Hold it to open these settings.")) {
        Chave(tr("Mostrar a ilha", "Show the island"), p.ligada, ultimo = !viva) { v -> Ajustes.mudar { it.copy(ligada = v) } }
        if (viva) {
            Ir(tr("Desligar de vez", "Turn off completely"), "", ultimo = true) { desligar = !desligar }
            AnimatedVisibility(desligar) { Column(Modifier.background(Color(0xFF242426)).padding(16.dp, 12.dp)) {
                T(tr("Para app de banco que reclama de acessibilidade. A ilha para de mostrar tudo, até chamadas; um timer já ligado ainda toca. Para voltar, ", "For banking apps that complain about accessibility. The island stops showing everything, even calls; a running timer still rings. To bring it back, ") + (if (pode) tr("toque no botão $NOME do painel rápido.", "tap the $NOME quick settings tile.") else tr("abra este app e toque em Liberar: o Android pede para ligar $NOME de novo em Acessibilidade.", "open this app and tap Allow: Android asks you to turn $NOME on again in Accessibility.")), 14, cor = SEC, linhas = Int.MAX_VALUE)
                Toque({ IslandService.ativo?.disableSelf(); desligar = false; escopo.launch { delay(700); n++ } }, Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 48.dp).background(Color(0xFFC9302C), CircleShape).padding(16.dp, 10.dp)) { T(tr("Desligar a ilha", "Turn off the island"), 15, cor = Color.White, peso = FontWeight.SemiBold) } } }
        } }
    Grupo(tr("Experimentar", "Try it"), impedido(c)) { Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(8.dp)) {
        testes(c).forEach { (nome, f) -> Toque({ experimentar(c, f) }, Modifier.heightIn(min = 48.dp).background(Color(0xFF2C2C2E), CircleShape).padding(horizontal = 18.dp)) { T(nome, 15) } } } }
    Grupo(tr("Personalizar", "Customize")) {
        Ir(tr("Tamanho e posição", "Size and position"), icone = Ic.celular, fundo = Color(0xFF0A84FF)) { ir(Tela.FORMATO) }
        Ir(tr("Aparência", "Appearance"), p.visual.nome, Ic.nota, ROXO) { ir(Tela.VISUAL) }
        Ir(tr("Atividades", "Activities"), icone = Ic.timer, fundo = Color(0xFFFF9F0A)) { ir(Tela.ATIVIDADES) }
        Ir(tr("Notificações", "Notifications"), if (p.notificacoes) "" else tr("Desligadas", "Off"), Ic.sino, Color(0xFFFF453A)) { ir(Tela.NOTIFICACOES) }
        Ir(tr("Aparelhos em 3D", "Devices in 3D"), if (p.aparelhos) "" else tr("Desligado", "Off"), Ic.fone, Color(0xFF32ADE6)) { ir(Tela.APARELHOS) }
        Ir(tr("Gestos", "Gestures"), icone = Ic.vibra, fundo = Color(0xFF5E5CE6)) { ir(Tela.GESTOS) }
        Ir(tr("Onde aparece", "Where it shows"), icone = Ic.cadeado, fundo = Color(0xFF636366)) { ir(Tela.ONDE) }
        Ir(tr("Bateria", "Battery"), icone = Ic.raio, fundo = VERDE) { ir(Tela.BATERIA) }
        Ir(tr("Cópia dos ajustes", "Settings backup"), icone = Ic.progresso, fundo = Color(0xFFFF9F0A)) { ir(Tela.COPIA) }
        Ir(tr("Saúde da ilha", "Island health"), icone = Ic.certo, fundo = Color(0xFF32ADE6)) { ir(Tela.SAUDE) }
        Ir(Tela.VERSAO.nome, if (nova != null) nova.v.nome else "", Ic.progresso, ROXO) { ir(Tela.VERSAO) }
        Ir(Tela.RELATO.nome, icone = Ic.enviar, fundo = Color(0xFF30B0C7), ultimo = true) { ir(Tela.RELATO) }
    }
    if (!GALAXY) T(tr("Aprimorado para Samsung Galaxy. Em outras marcas ainda é experimental: conte em Enviar feedback como ficou no seu.", "Tuned for Samsung Galaxy. On other brands it is still experimental: use Send feedback to tell us how it looks on yours."), 13, Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp), cor = SEC, linhas = 5)
    T(tr("O que a ilha lê fica no celular. Ela só usa a internet para procurar versão nova.", "What the island reads stays on the phone. It only goes online to look for new versions.") + "\n" + tr("Versão ${versao(c)}", "Version ${versao(c)}"), 13, Modifier.padding(16.dp, 16.dp), cor = SEC, linhas = 5)
}
@Composable
private fun Passo(nome: String, sub: String, ok: Boolean, agora: Boolean, f: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(!ok, onClick = f).padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { T(nome, 16, linhas = 2); T(if (ok) tr("Liberado", "Allowed") else sub, 13, cor = if (ok) VERDE else SEC, linhas = 2) }
    Spacer(Modifier.width(10.dp))
    if (ok) Icone(Ic.certo, VERDE, 24.dp) else Box(Modifier.background(if (agora) ROXO_BOTAO else Color(0xFF3A3A3C), CircleShape).padding(16.dp, 8.dp)) { T(tr("Liberar", "Allow"), 14, peso = FontWeight.SemiBold) }
}

internal fun versao(c: Context) = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull().orEmpty()
private const val FOLGA = 10_000L
private fun vida() = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
private fun impedido(c: Context) = impede(IslandService.ativo != null, temAcess(c), Ajustes.atual.ligada)
/** Um teste que não apareceria diz por quê, em vez de não fazer nada. */
private fun experimentar(c: Context, f: () -> Unit) { val m = impedido(c); if (m != null) Toast.makeText(c, m, Toast.LENGTH_SHORT).show() else { avisarBasico(c); f() } }
/** As etapas do teste de entrega. Um só: apertar de novo cancela as que faltavam, senão duas entregas se misturam. */
private val roteiro = android.os.Handler(android.os.Looper.getMainLooper())
/** Depois de uma queda a ilha mostra só o básico por uns minutos: sem este recado o botão parece quebrado. */
private fun avisarBasico(c: Context) { if (Saude.seguro) Toast.makeText(c, tr("A ilha está no modo básico por mais ${Saude.faltam} min: só parte dos testes aparece", "The island is in basic mode for ${Saude.faltam} more min: only some tests will show"), Toast.LENGTH_LONG).show() }
private fun mensagem(c: Context) = Central.testar(Item("t:n", Tipo.NOTIFICACAO, NOME, tr("É assim que uma mensagem aparece", "This is how a message looks"), c.packageName, NOME, Imagem.app(c, c.packageName)))
private fun testes(c: Context): List<Pair<String, () -> Unit>> {
    val ic = Imagem.app(c, c.packageName)
    return listOf(
        tr("Notificação", "Notification") to { mensagem(c) },
        tr("Carregador", "Charger") to { Central.testar(Item("t:c", Tipo.CARGA, tr("Carregando", "Charging"), valor = 78, cor = 0xFF30D158.toInt()), 3) },
        "Galaxy Watch7" to { Central.testar(Aparelhos.item("Galaxy Watch7", Modelo3D.WATCH7, 82), Conexoes.SEGUNDOS) },
        "Buds FE" to { Central.testar(Aparelhos.item("Galaxy Buds FE", Modelo3D.BUDS_FE, 90), Conexoes.SEGUNDOS) },
        "Timer" to { Central.trazer(Relogio.TIMER); if (Relogio.TIMER !in Central.continuos.value) Relogio.iniciar(c, 60_000) },
        tr("Cronômetro", "Stopwatch") to { Central.trazer(Relogio.CRONO); if (Relogio.CRONO !in Central.continuos.value) Relogio.cronometro(c) },
        tr("Entrega", "Delivery") to { roteiro.removeCallbacksAndMessages(null); if ("t:p" in Central.continuos.value) Central.tirar("t:p") else {
            Central.trazer("t:p")
            val b = Item("t:p", Tipo.VIVO, pacote = c.packageName, nomeApp = NOME, icone = ic, cor = 0xFFFF6B6B.toInt(), assunto = Assunto.ENTREGA, etapas = 4)
            listOf(b.copy(titulo = tr("Pedido confirmado", "Order confirmed"), texto = tr("Aguardando a loja", "Waiting for the store"), curto = "35 min", etapa = 0), b.copy(titulo = tr("Preparando seu pedido", "Preparing your order"), texto = tr("Está quase pronto", "Almost ready"), curto = "25 min", etapa = 1),
                b.copy(titulo = tr("Pedido a caminho", "Order on the way"), texto = tr("O entregador saiu da loja", "The courier left the store"), curto = "8 min", etapa = 2), b.copy(titulo = tr("Pedido a caminho", "Order on the way"), texto = tr("O entregador saiu da loja", "The courier left the store"), curto = "7 min", etapa = 2),
                b.copy(titulo = tr("Pedido entregue", "Order delivered"), texto = tr("Bom apetite!", "Enjoy your meal!"), etapa = 3, concluido = true)).forEachIndexed { k, i -> roteiro.postDelayed({ if (k == 0 || "t:p" in Central.continuos.value) Central.por(i) }, k * 6000L) }
        } },
        tr("Lanterna", "Flashlight") to { if (IslandService.ativo?.estado?.lanterna == false) Central.trazer("lanterna"); IslandService.ativo?.lanterna(); Unit },
    )
}

private fun camera() = IslandService.ativo?.estado?.cameraTam ?: 0f
/** A ilha de verdade fica à vista enquanto se mexe no tamanho e na aparência, mesmo sem atividade. Sair, apagar a tela ou trocar de app desfaz. */
@Composable
private fun MostrarAoAjustar() = LifecycleStartEffect(Unit) { IslandService.ativo?.estado?.ajustando = true; onStopOrDispose { IslandService.ativo?.estado?.ajustando = false } }
@Composable
private fun VerCartao() { val c = LocalContext.current; Ir(tr("Ver o cartão", "See the card"), ultimo = true) { experimentar(c) { mensagem(c) } } }
@Composable
private fun Previa(bruto: Prefs) {
    val p = bruto.copy(altura = maxOf(bruto.altura, alturaMinima(camera())))
    val c = LocalContext.current
    val i = remember { Item("p", Tipo.MUSICA, tr("Música", "Music"), tr("Artista", "Artist"), capa = Imagem.app(c, c.packageName), cor = 0xFFB79BFF.toInt(), tocando = true) }
    val e = remember { Estado() }; val w = p.largura * .62f + 2 * lado(i, p)
    Box(Modifier.padding(16.dp, 4.dp, 16.dp, 0.dp).fillMaxWidth().height(96.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0xFF5B6FB5), Color(0xFFB57BC4), Color(0xFFF09AA8)))), Alignment.Center) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.SpaceBetween) { T("9:41", 14, peso = FontWeight.SemiBold); T("100%", 13, peso = FontWeight.SemiBold) }
        Box(Modifier.size(w.dp, p.altura.dp).fundoIlha(p, i.cor, CircleShape), Alignment.Center) { Miolo(Forma.COMPACTA, i, p, null, e); Box(Modifier.size(12.dp).background(Color(0xFF15151C), CircleShape)) }
    }
}
@Composable
private fun Formato(p: Prefs) {
    Grupo(tr("Modelos prontos", "Presets")) { Row(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp)) {
        listOf(tr("Clássica", "Classic") to (104 to 32), tr("Discreta", "Subtle") to (76 to 27), tr("Ampla", "Wide") to (128 to 36)).forEach { (n, m) -> val on = p.largura == m.first && p.altura == m.second
            Toque({ Ajustes.mudar { it.copy(largura = m.first, altura = m.second, deslocX = 0, deslocY = 0, autoY = true) } }, Modifier.weight(1f).heightIn(min = 48.dp).semantics { selected = on }.background(if (on) ROXO_BOTAO else Color(0xFF2C2C2E), CircleShape)) { T(n, 15) } } } }
    val min = alturaMinima(camera())
    Grupo(tr("Tamanho", "Size"), (if (min > 22) tr("A altura começa em $min neste celular, por causa da câmera. ", "Height starts at $min on this phone because of the camera. ") else "") + if (p.medirBarra) tr("A ilha acha sozinha o relógio, as notificações, o Wi-Fi, o sinal e a bateria, e se ajusta ao espaço que sobra.", "The island finds the clock, notifications, Wi-Fi, signal and battery on its own and fits the space left.") else tr("Diminua a largura máxima se a ilha encostar no relógio, no sinal, no Wi-Fi ou na bateria.", "Lower the maximum width if the island touches the clock, signal, Wi-Fi or battery.")) {
        Chave(tr("Desviar dos ícones da barra", "Avoid status bar icons"), p.medirBarra) { v -> Ajustes.mudar { it.copy(medirBarra = v) } }
        Regua(tr("Largura", "Width"), p.largura, 60..200) { v -> Ajustes.mudar { it.copy(largura = v) } }
        Regua(tr("Altura", "Height"), p.altura.coerceAtLeast(min), min..48) { v -> Ajustes.mudar { it.copy(altura = v) } }
        if (!p.medirBarra) Regua(tr("Largura máxima", "Maximum width"), p.limite, 130..300) { v -> Ajustes.mudar { it.copy(limite = v) } }
        Regua(tr("Cantos do cartão", "Card corners"), p.raio, 12..56) { v -> Ajustes.mudar { it.copy(raio = v) } }
        VerCartao() }
    Grupo(tr("Posição", "Position"), tr("Com o alinhamento automático, a ilha acha a câmera sozinha e a altura abaixo vira só um ajuste fino.", "With automatic alignment the island finds the camera on its own and the height below is just fine tuning.")) {
        Chave(tr("Alinhar à câmera", "Align to the camera"), p.autoY) { v -> Ajustes.mudar { it.copy(autoY = v) } }
        Regua(tr("Para os lados", "Sideways"), p.deslocX, -120..120) { v -> Ajustes.mudar { it.copy(deslocX = v) } }
        Regua(tr("Para baixo", "Down"), p.deslocY, -20..60, ultimo = true) { v -> Ajustes.mudar { it.copy(deslocY = v) } } }
    val visto = IslandService.ativo?.estado
    if (p.medirBarra && visto != null && visto.barraDir > 0f) Grupo(tr("O que a ilha vê na barra", "What the island sees in the bar"), tr("Se ela cobrir algum ícone ou notificação ao vivo, tire um print desta tela com ele aparecendo na barra. Aqui só entram posições, nunca o conteúdo.", "If it covers an icon or live notification, take a screenshot of this screen while it's in the bar. Only positions are shown here, never content.")) {
        T(tr("Livre de ${visto.barraEsq.roundToInt()} a ${visto.barraDir.roundToInt()} de ${visto.telaLargura.roundToInt()}. Câmera em ${(visto.telaLargura / 2 + visto.cameraX).roundToInt()}.", "Free from ${visto.barraEsq.roundToInt()} to ${visto.barraDir.roundToInt()} of ${visto.telaLargura.roundToInt()}. Camera at ${(visto.telaLargura / 2 + visto.cameraX).roundToInt()}."), 15, Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), linhas = 3)
        T(visto.barraVista, 12, Modifier.padding(16.dp, 0.dp, 16.dp, 12.dp), cor = SEC, linhas = 14)
        if (visto.travaVista.isNotEmpty()) T(tr("Na tela de bloqueio: ", "On the lock screen: ") + visto.travaVista, 12, Modifier.padding(16.dp, 0.dp, 16.dp, 12.dp), cor = SEC, linhas = 14) }
    Grupo { Chave(tr("Mostrar mesmo sem atividade", "Show even with no activity"), p.repouso, tr("Desligado, a ilha só aparece quando há algo para mostrar", "When off, the island only appears when there's something to show"), true) { v -> Ajustes.mudar { it.copy(repouso = v) } } }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualTela(p: Prefs) {
    Grupo(tr("Estilo", "Style")) { Escolha(Visual.entries, p.visual, { it.nome }) { v -> Ajustes.mudar { it.copy(visual = v) } } }
    if (p.visual == Visual.PROPRIA) Grupo(tr("Cor", "Color")) {
        FlowRow(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp)) {
            listOf(0xFF000000 to tr("Preto", "Black"), 0xFF2B1A5E to tr("Roxo escuro", "Dark purple"), 0xFF6E4BD8 to tr("Roxo", "Purple"), 0xFF0B3D91 to tr("Azul", "Blue"), 0xFF0A6E5C to tr("Verde", "Green"), 0xFF7A1F3D to tr("Vinho", "Burgundy"), 0xFF8A4B12 to tr("Marrom", "Brown"), 0xFF3A3A3C to tr("Cinza", "Gray"), 0xFFF2F2F7 to tr("Branco", "White")).forEach { (x, nome) -> val v = x.toInt()
                Box(Modifier.size(48.dp).background(Color(v), CircleShape).border(if (p.cor == v) 3.dp else 1.dp, if (p.cor == v) ROXO else LINHA, CircleShape).clip(CircleShape).selectable(p.cor == v, role = Role.RadioButton) { Ajustes.mudar { it.copy(cor = v) } }.semantics { contentDescription = nome }) } }
        // Matiz e saturação ficam guardados: no preto e no branco a cor sozinha não os lembra, e a régua voltaria a zero.
        var hsv by remember { mutableStateOf(FloatArray(3).also { android.graphics.Color.colorToHSV(p.cor, it) }) }
        LaunchedEffect(p.cor) { if (android.graphics.Color.HSVToColor(hsv) != p.cor) hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(p.cor, it) } }
        fun por(k: Int, v: Float) { val n = hsv.copyOf(); n[k] = v; hsv = n; Ajustes.mudar { it.copy(cor = android.graphics.Color.HSVToColor(n)) } }
        Div(); Regua(tr("Matiz", "Hue"), hsv[0].roundToInt().coerceIn(0, 359), 0..359, "°") { por(0, it.toFloat()) }
        Regua(tr("Saturação", "Saturation"), (hsv[1] * 100).roundToInt(), 0..100, "%") { por(1, it / 100f) }
        Regua(tr("Claridade", "Brightness"), (hsv[2] * 100).roundToInt(), 0..100, "%", true) { por(2, it / 100f) } }
    if (p.visual in listOf(Visual.VIDRO, Visual.VIDRO_ROXO, Visual.PROPRIA)) Grupo { val min = if (p.visual == Visual.VIDRO_ROXO) 80 else 20; Regua(tr("Opacidade", "Opacity"), p.opacidade.coerceAtLeast(min), min..100, "%", true) { v -> Ajustes.mudar { it.copy(opacidade = v) } } }
    Grupo(tr("Detalhes", "Details")) {
        if (p.visual != Visual.VIDRO && p.visual != Visual.VIDRO_ROXO) Chave(tr("Contorno", "Outline"), p.borda, tr("Uma linha fina na cor da atividade", "A thin line in the activity's color")) { v -> Ajustes.mudar { it.copy(borda = v) } }
        if (p.visual == Visual.PRETO) Chave(tr("Fio cinza no modo escuro", "Gray hairline in dark mode"), p.fio, tr("Separa a ilha do fundo preto, para o contorno não sumir", "Keeps the island's edge visible on a black background")) { v -> Ajustes.mudar { it.copy(fio = v) } }
        Chave(tr("Brilho em volta", "Glow around it"), p.brilho, ultimo = true) { v -> Ajustes.mudar { it.copy(brilho = v) } } }
    Grupo(tr("Ritmo das animações", "Animation pace"), when (p.ritmo) { Ritmo.NATURAL -> tr("A velocidade com que a ilha foi desenhada, mesmo com as animações do celular aceleradas.", "The speed the island was designed for, even if the phone's animations are sped up."); Ritmo.AGIL -> tr("Mais rápida, com as mesmas molas.", "Faster, with the same springs."); Ritmo.SISTEMA -> tr("Segue a velocidade de animação escolhida no Android.", "Follows the animation speed chosen in Android.") } + tr(" \"Remover animações\" do celular sempre vale.", " The phone's \"Remove animations\" always applies.")) { Escolha(Ritmo.entries, p.ritmo, { it.nome }) { v -> Ajustes.mudar { it.copy(ritmo = v) } } }
    Grupo(tr("Molas", "Springs")) {
        Regua(tr("Elasticidade", "Bounciness"), p.elastico, 0..100, "%") { v -> Ajustes.mudar { it.copy(elastico = v) } }
        Regua(tr("Velocidade", "Speed"), p.velocidade, 50..200, "%") { v -> Ajustes.mudar { it.copy(velocidade = v) } }
        VerCartao() }
}
@Composable
private fun Atividades(p: Prefs) {
    fun m(f: (Prefs) -> Prefs) = Ajustes.mudar(f)
    Grupo(tr("Ficam na ilha enquanto acontecem", "Stay on the island while they happen")) {
        Chave(tr("Música e vídeo", "Music and video"), p.musica) { v -> m { it.copy(musica = v) } }
        Chave(tr("Chamadas", "Calls"), p.chamadas) { v -> m { it.copy(chamadas = v) } }
        Chave(tr("Alarme tocando", "Ringing alarm"), p.alarmes, tr("Com os botões de adiar e parar do Relógio", "With the Clock app's snooze and stop buttons")) { v -> m { it.copy(alarmes = v) } }
        Chave(tr("Timer e cronômetro", "Timer and stopwatch"), p.cronometros) { v -> m { it.copy(cronometros = v) } }
        Chave(tr("Gravação de tela e de voz", "Screen and voice recording"), p.gravacoes) { v -> m { it.copy(gravacoes = v) } }
        Chave(tr("Lanterna", "Flashlight"), p.lanterna, ultimo = true) { v -> m { it.copy(lanterna = v) } } }
    Grupo(tr("Entregas, rotas e downloads", "Deliveries, routes and downloads")) {
        Chave(tr("Mostrar o andamento", "Show progress"), p.progresso, tr("Apps que mostram andamento em uma notificação fixa", "Apps that show progress in an ongoing notification")) { v -> m { it.copy(progresso = v) } }
        Chave(tr("Juntar os avisos de um pedido", "Group alerts for one order"), p.juntarPedidos, tr("Vários avisos do mesmo pedido viram uma atividade só", "Several alerts for the same order become one activity")) { v -> m { it.copy(juntarPedidos = v) } }
        Chave(tr("Abrir a cada etapa", "Open at each step"), p.abrirEtapa, tr("Entregas e corridas a cada etapa; rotas no começo e perto de cada curva", "Deliveries and rides at each step; routes at the start and near each turn"), true) { v -> m { it.copy(abrirEtapa = v) } } }
    Grupo(tr("Prévia das outras atividades", "Preview of other activities"), tr("Cada risco à direita da ilha é uma atividade, na ordem de prioridade. Toque nele para abrir ou deslize a ilha para trocar.", "Each stroke to the right of the island is an activity, in priority order. Tap it to open or swipe the island to switch.")) { Escolha(Previas.entries, p.previas, { it.nome }) { v -> m { it.copy(previas = v) } } }
    Grupo(tr("Avisos do celular", "Phone alerts"), tr("Aparecem por alguns segundos e nunca tiram da ilha uma mensagem, chamada ou alarme.", "Shown for a few seconds; they never push a message, call or alarm off the island.")) {
        Chave(tr("Carregador", "Charger"), p.carregador) { v -> m { it.copy(carregador = v) } }
        Chave(tr("Bateria fraca", "Low battery"), p.bateriaFraca) { v -> m { it.copy(bateriaFraca = v) } }
        Chave(tr("Som, vibrar e mudo", "Sound, vibrate and mute"), p.somModo) { v -> m { it.copy(somModo = v) } }
        Chave(tr("Não perturbe", "Do Not Disturb"), p.foco) { v -> m { it.copy(foco = v) } }
        Chave(tr("Roteador Wi-Fi", "Wi-Fi hotspot"), p.roteador, tr("Pode ficar na ilha enquanto estiver ligado", "Can stay on the island while it's on")) { v -> m { it.copy(roteador = v) } }
        Chave(tr("Modo avião", "Airplane mode"), p.aviao) { v -> m { it.copy(aviao = v) } }
        Chave(tr("Cadeado ao desbloquear", "Padlock when unlocking"), p.desbloqueio, ultimo = true) { v -> m { it.copy(desbloqueio = v) } } }
    Grupo(tr("Fones e aparelhos", "Headphones and devices")) {
        Chave(tr("Fone conectado", "Headphones connected"), p.fones) { v -> m { it.copy(fones = v) } }
        Chave(tr("Aparelho desconectado", "Device disconnected"), p.desconexao) { v -> m { it.copy(desconexao = v) } }
        Chave(tr("Bateria fraca do aparelho", "Device low battery"), p.foneFraco, tr("Quando o fone ou o relógio informa a bateria ao Android", "When the headphones or watch report their battery to Android"), true) { v -> m { it.copy(foneFraco = v) } } }
    Grupo { Regua(tr("Música pausada some em", "Paused music hides after"), p.pausaSome, 5..120, " s", true) { v -> m { it.copy(pausaSome = v) } } }
}
@Composable
private fun Notificacoes(p: Prefs, ir: (Tela) -> Unit) {
    fun m(f: (Prefs) -> Prefs) = Ajustes.mudar(f)
    val c = LocalContext.current
    Grupo {
        Chave(tr("Mostrar ao chegar", "Show on arrival"), p.notificacoes, ultimo = !p.notificacoes) { v -> m { it.copy(notificacoes = v) } }
        AnimatedVisibility(p.notificacoes) { Column {
            Chave(tr("Mostrar as silenciosas", "Show silent ones"), p.silenciosas, tr("As que chegam sem som, como avisos do iFood e do Maps", "Those that arrive without sound, like delivery and Maps updates")) { v -> m { it.copy(silenciosas = v) } }
            Chave(tr("Mostrar propaganda", "Show ads"), p.propaganda, tr("Ofertas e novidades, quando o app avisa que é isso", "Offers and news, when the app labels them as such")) { v -> m { it.copy(propaganda = v) } }
            Chave(tr("Mostrar no Não perturbe", "Show in Do Not Disturb"), p.noFoco, tr("Aparecem na ilha sem som e sem acender a tela", "They show on the island without sound or waking the screen")) { v -> m { it.copy(noFoco = v) } }
            Chave(tr("Guardar a última mensagem na ilha", "Keep the last message on the island"), p.guardar, tr("Fica ao lado da câmera até você abrir ou limpar a notificação", "Stays by the camera until you open or clear the notification"), true) { v -> m { it.copy(guardar = v) }; if (!v) Central.continuos.value.values.filter { it.tipo == Tipo.RECADO }.forEach { Central.tirar(it.chave) } } } } }
    val regras = p.semAviso.size + p.soVivos.size
    Grupo { Ir(tr("O que cada app mostra", "What each app shows"), if (regras == 0) tr("Tudo", "Everything") else if (regras == 1) tr("1 com regra", "1 with a rule") else tr("$regras com regra", "$regras with rules")) { ir(Tela.SEM_AVISO) }
        Ir(tr("Respostas prontas", "Quick replies"), if (p.respostas.isEmpty()) tr("Nenhuma", "None") else "${p.respostas.size}", ultimo = true) { ir(Tela.RESPOSTAS) } }
    Grupo(tr("Formato", "Format")) { Escolha(Aviso.entries, p.aviso, { it.nome }) { v -> m { it.copy(aviso = v) } } }
    Grupo { Regua(tr("Tempo na tela", "Time on screen"), p.duracao, 2..15, " s", true) { v -> m { it.copy(duracao = v) } } }
    Grupo(rodape = tr("O celular continua mostrando o pop-up dele por baixo da ilha. Para ver só a ilha, desligue o pop-up dos apps nos ajustes de notificação do celular.", "The phone still shows its own pop-up under the island. To see only the island, turn off app pop-ups in the phone's notification settings.")) {
        Ir(tr("Pop-up do celular", "Phone pop-ups"), ultimo = true) { runCatching { c.startActivity(Intent("android.settings.NOTIFICATION_SETTINGS")) }.onFailure { c.startActivity(Intent(Settings.ACTION_SETTINGS)) } } }
}
/** A linha vazia existe só aqui, enquanto se escreve: nos ajustes entra a lista limpa. */
@Composable
private fun Respostas(p: Prefs) {
    var l by rememberSaveable { mutableStateOf(ArrayList(p.respostas)) }
    // Esta tela guarda o que tinha ao sair: depois de restaurar uma cópia, a lista velha voltaria por cima da nova.
    LaunchedEffect(p.respostas) { Ajustes.atual.respostas.let { if (respostasLimpas(l) != it) l = ArrayList(it) } }
    fun por(n: List<String>) { l = ArrayList(n); Ajustes.mudar { it.copy(respostas = respostasLimpas(n)) } }
    Grupo(rodape = tr("Aparecem ao responder pela ilha e vão com um toque. Até $MAX_RESPOSTAS, com até $LETRAS_RESPOSTA letras. Sem nenhuma, fica só o campo de escrever.", "Shown when you reply from the island and sent with one tap. Up to $MAX_RESPOSTAS, with up to $LETRAS_RESPOSTA characters. With none, only the text field stays.")) {
        l.forEachIndexed { k, s -> Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 14.dp)) { if (s.isEmpty()) T(tr("Escreva a resposta", "Write the reply"), 16, cor = SEC)
                BasicTextField(s, { v -> por(l.toMutableList().also { it[k] = v.replace('\n', ' ').take(LETRAS_RESPOSTA) }) }, Modifier.fillMaxWidth().semantics { contentDescription = tr("Resposta ${k + 1}", "Reply ${k + 1}") }, textStyle = TextStyle(Color.White, 16.sp), cursorBrush = SolidColor(ROXO)) }
            Toque({ por(l.toMutableList().also { it.removeAt(k) }) }, Modifier.size(48.dp), descricao = tr("Tirar ${s.ifEmpty { "resposta ${k + 1}" }}", "Remove ${s.ifEmpty { "reply ${k + 1}" }}")) { Icone(Ic.fechar, SEC, 20.dp) } }
            if (k < l.lastIndex || l.size < MAX_RESPOSTAS) Div() }
        if (l.size < MAX_RESPOSTAS) Ir(tr("Adicionar resposta", "Add reply"), ultimo = true) { if (l.none { it.isBlank() }) l = ArrayList(l + "") } }
}
@Composable
private fun Gestos(p: Prefs, ir: (Tela) -> Unit) {
    var aberto by remember { mutableStateOf<String?>(null) }
    @Composable fun linha(nome: String, g: Gesto, ultimo: Boolean = false, f: (Prefs, Gesto) -> Prefs) {
        Ir(nome, g.nome, ultimo = ultimo && aberto != nome) { aberto = if (aberto == nome) null else nome }
        AnimatedVisibility(aberto == nome) { Column(Modifier.background(Color(0xFF242426))) { Escolha(Gesto.entries, g, { it.nome }) { v -> Ajustes.mudar { f(it, v) }; aberto = null } } }
    }
    Grupo(tr("O que cada gesto faz", "What each gesture does")) {
        linha(tr("Tocar", "Tap"), p.toque) { x, g -> x.copy(toque = g) }
        linha(tr("Segurar", "Hold"), p.segurar) { x, g -> x.copy(segurar = g) }
        linha(tr("Tocar duas vezes", "Double tap"), p.toqueDuplo) { x, g -> x.copy(toqueDuplo = g) }
        linha(tr("Deslizar para baixo", "Swipe down"), p.baixo, true) { x, g -> x.copy(baixo = g) } }
    Grupo(tr("Sempre funcionam", "Always work")) { listOf(tr("Deslizar para o lado", "Swipe sideways") to tr("Troca de atividade; com uma só, esconde e traz de volta", "Switches activity; with just one, hides it and brings it back"), tr("Deslizar para cima", "Swipe up") to tr("Fecha", "Closes"), tr("Tocar na notificação", "Tap the notification") to tr("Abre o app", "Opens the app"), tr("Segurar a notificação", "Hold the notification") to tr("Mostra responder e outras ações", "Shows reply and other actions")).forEachIndexed { k, (a, b) ->
        Column(Modifier.padding(16.dp, 10.dp)) { T(a, 16, linhas = 2); T(b, 13, cor = SEC, linhas = 3) }; if (k < 3) Div() } }
    Grupo { Chave(tr("Vibrar ao toque", "Vibrate on touch"), p.vibrar) { v -> Ajustes.mudar { it.copy(vibrar = v) } }
        Ir(tr("Apps favoritos", "Favorite apps"), tr("${p.favoritos.size} de 4", "${p.favoritos.size} of 4"), ultimo = true) { ir(Tela.FAVORITOS) } }
}
@Composable
private fun Onde(p: Prefs, ir: (Tela) -> Unit) {
    Grupo(tr("Na tela de bloqueio", "On the lock screen"), if (!GALAXY) tr("Embaixo, a ilha vira uma barra larga.", "At the bottom, the island becomes a wide bar.") else tr("Embaixo, a ilha vira uma barra no lugar da Now Bar da Samsung. Para não ver tudo em dobro, desligue a Now Bar nos ajustes do celular.", "At the bottom, the island becomes a bar in place of Samsung's Now Bar. To avoid seeing everything twice, turn off the Now Bar in the phone's settings.")) { Escolha(Bloqueio.entries, p.bloqueio, { it.nome }) { v -> Ajustes.mudar { it.copy(bloqueio = v) } } }
    Grupo { if (p.bloqueio == Bloqueio.EMBAIXO) Regua(tr("Distância de baixo", "Distance from bottom"), p.alturaBloqueio, 0..300) { v -> Ajustes.mudar { it.copy(alturaBloqueio = v) } }
        Chave(tr("Esconder o texto com a tela bloqueada", "Hide text while the screen is locked"), p.esconderTexto, tr("Mostra só o nome do app até desbloquear. Chamadas e música continuam aparecendo", "Shows only the app name until you unlock. Calls and music still show"), true) { v -> Ajustes.mudar { it.copy(esconderTexto = v) } } }
    Grupo(tr("Com o celular deitado", "In landscape"), tr("O importante são chamadas, alarme, timer e cronômetro. Notificações passam por alguns segundos. Música, entregas e a ilha vazia ficam de fora. Em tela cheia vale a opção abaixo.", "Important means calls, alarm, timer and stopwatch. Notifications show for a few seconds. Music, deliveries and the empty island stay out. In full screen the option below applies.")) { Escolha(Deitado.entries, p.deitado, { it.nome }) { v -> Ajustes.mudar { it.copy(deitado = v) } } }
    Grupo(tr("Quando sumir", "When to hide"), tr("Uma chamada ou um alarme tocando e o fim do timer aparecem mesmo assim.", "A ringing call or alarm and the end of a timer still show.")) {
        Chave(tr("Em tela cheia", "In full screen"), p.sumirCheia, tr("Tudo que esconde a barra de status, em pé ou deitado", "Anything that hides the status bar, in portrait or landscape")) { v -> Ajustes.mudar { it.copy(sumirCheia = v) } }
        Chave(tr("Em apps de vídeo e jogos", "In video apps and games"), p.emVideos, tr("YouTube, TikTok, Netflix e jogos, mesmo com a barra de status à vista", "YouTube, TikTok, Netflix and games, even with the status bar visible")) { v -> Ajustes.mudar { it.copy(emVideos = v) } }
        Ir(tr("Em apps escolhidos", "In chosen apps"), if (p.semIlha.isEmpty()) tr("Nenhum", "None") else "${p.semIlha.size}", ultimo = true) { ir(Tela.SEM_ILHA) } }
}
@Composable
private fun Bateria(p: Prefs) {
    val c = LocalContext.current; var livre by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { livre = c.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }
    if (!livre) Grupo(tr("Para o celular não desligar a ilha", "Keep the phone from closing the island"), tr("Abra as informações do app, toque em Bateria e escolha Sem restrições. O gasto não muda: só evita que o sistema feche a ilha sozinho.", "Open App info, tap Battery and choose Unrestricted. Battery use doesn't change: it only keeps the system from closing the island on its own.")) {
        Ir(tr("Abrir informações do app", "Open app info"), icone = Ic.celular, fundo = Color(0xFF636366), ultimo = true) { c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))) } }
    Grupo(tr("Onda da música", "Music wave"), tr("É a única parte que se mexe o tempo todo, e só com música tocando e a tela ligada. A econômica começa solta e acalma depois de 20 segundos; a fluida se redesenha cerca de 30 vezes por segundo o tempo todo e gasta mais.", "It's the only part that moves all the time, and only with music playing and the screen on. Saver starts lively and settles after 20 seconds; Smooth redraws about 30 times a second all the time and uses more battery.")) { Escolha(Onda.entries, p.onda, { it.nome }) { v -> Ajustes.mudar { it.copy(onda = v) } } }
    Grupo { Chave(tr("Parar animações na economia", "Stop animations in power saving"), p.pararNaEconomia, tr("Com a economia de energia do celular ligada, a onda para e as animações ficam simples", "With the phone's power saving on, the wave stops and animations are simple"), true) { v -> Ajustes.mudar { it.copy(pararNaEconomia = v) } } }
    Grupo(tr("Como a ilha economiza", "How the island saves battery")) { listOf(tr("Com a tela apagada, ela não desenha nada.", "With the screen off, it draws nothing."), tr("Só reage quando o sistema avisa. Em tela cheia, confere de vez em quando se pode voltar.", "It only reacts when the system tells it to. In full screen, it checks now and then if it can come back."), tr("Não usa localização nem mantém o celular acordado. A internet só serve para procurar versão nova, no máximo uma vez por dia.", "It doesn't use location or keep the phone awake. The internet is only used to look for new versions, at most once a day.")).forEachIndexed { k, s -> T(s, 15, Modifier.padding(16.dp, 12.dp), linhas = 3); if (k < 2) Div() } }
}
@Composable
private fun Copia() {
    val c = LocalContext.current; var confirma by remember { mutableStateOf(false) }
    fun diz(s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> MainActivity.esperando = false; if (u != null) runCatching { c.contentResolver.openOutputStream(u)!!.use { it.write(Ajustes.atual.json().toString(2).toByteArray()) } }.onSuccess { diz(tr("Ajustes salvos", "Settings saved")) }.onFailure { diz(tr("Não consegui salvar nesse lugar", "Couldn't save there")) } }
    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> MainActivity.esperando = false; if (u != null) runCatching { val s = c.contentResolver.openInputStream(u)!!.use { val b = ByteArray(65_537); var n = 0; while (n < b.size) { val l = it.read(b, n, b.size - n); if (l < 0) break; n += l }; require(n <= 65_536); b.decodeToString(0, n) }; trocar(Prefs.de(JSONObject(s).also { require(it.has("largura")) })) }.onSuccess { diz(tr("Ajustes restaurados", "Settings restored")) }.onFailure { diz(tr("Esse arquivo não é uma cópia dos ajustes", "That file isn't a settings backup")) } }
    Grupo(rodape = tr("Desinstalar o app apaga os ajustes: salve antes.", "Uninstalling the app erases the settings: save them first.")) { Ir(tr("Salvar em um arquivo", "Save to a file")) { MainActivity.esperando = true; salvar.launch(tr("ilha-ajustes.json", "island-settings.json")) }; Ir(tr("Restaurar de um arquivo", "Restore from a file"), ultimo = true) { MainActivity.esperando = true; abrir.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) } }
    LaunchedEffect(confirma) { if (confirma) { delay(4000); confirma = false } }
    val antes = anterior
    Grupo(rodape = tr("As listas de apps, os modelos dos aparelhos e as respostas prontas ficam como estão.", "App lists, device models and quick replies stay as they are.")) {
        Ir(if (confirma) tr("Toque de novo para confirmar", "Tap again to confirm") else tr("Voltar tudo ao padrão", "Reset everything to default"), ultimo = antes == null) { if (confirma) { trocar(Ajustes.atual.padrao()); diz(tr("Ajustes no padrão", "Settings reset")) }; confirma = !confirma }
        AnimatedVisibility(antes != null) { Ir(tr("Desfazer", "Undo"), tr("Voltar ao que era", "Go back to how it was"), ultimo = true) { anterior?.let { a -> Ajustes.mudar { a }; diz(tr("Ajustes de antes", "Previous settings restored")) }; anterior = null } } }
}
/** Os ajustes de antes da última troca de tudo, para poder desfazer enquanto o app estiver vivo. */
private var anterior by mutableStateOf<Prefs?>(null)
private fun trocar(n: Prefs) { val a = Ajustes.atual; if (n == a) return; Ajustes.mudar { n }; anterior = a } // padrão duas vezes não apaga o que há para desfazer

@Composable
private fun ListaApps(t: Tela, p: Prefs) {
    val c = LocalContext.current; var busca by remember { mutableStateOf("") }; val porApp = t == Tela.SEM_AVISO; var aberto by remember { mutableStateOf("") }
    // Com regra ou que acabaram de notificar ficam no alto, também os que não têm ícone na gaveta. A ordem é a de quando a tela abriu: mexer em um não o tira do lugar.
    val topo = remember { if (porApp) (p.semAviso + p.soVivos + Chegadas.lista().map { it.pacote }).distinct() - c.packageName else emptyList() }
    val apps by produceState<Pair<List<Pair<String, String>>, List<Pair<String, String>>>?>(null) { value = withContext(Dispatchers.IO) { val pm = c.packageManager
        val alto = topo.mapNotNull { k -> runCatching { k to pm.getApplicationInfo(k, 0).loadLabel(pm).toString() }.getOrNull() }.sortedBy { semAcento(it.second) }
        alto to pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }.filter { x -> !porApp || x.first != c.packageName && alto.none { it.first == x.first } }.sortedBy { semAcento(it.second) } } }
    T(when (t) { Tela.FAVORITOS -> tr("Até 4 apps que aparecem ao abrir a ilha vazia.", "Up to 4 apps shown when you open the empty island."); Tela.SEM_AVISO -> tr("Atividades são pedido, corrida, rota, música e timer. Chamadas aparecem sempre.", "Activities are orders, rides, routes, music and timers. Calls always show."); else -> tr("Ligue os apps em que a ilha deve sumir.", "Turn on the apps where the island should hide.") }, 14, Modifier.padding(horizontal = 20.dp), cor = SEC, linhas = 4)
    Box(Modifier.padding(16.dp, 12.dp).fillMaxWidth().background(CARTAO, RoundedCornerShape(12.dp)).padding(14.dp, 14.dp)) { if (busca.isEmpty()) T(tr("Buscar app", "Search apps"), 16, cor = SEC); BasicTextField(busca, { busca = it }, Modifier.fillMaxWidth().semantics { contentDescription = tr("Buscar app", "Search apps") }, textStyle = TextStyle(Color.White, 16.sp), cursorBrush = SolidColor(ROXO), singleLine = true) }
    val q = semAcento(busca.trim()); fun acha(l: List<Pair<String, String>>) = if (q.isEmpty()) l else l.filter { q in semAcento(it.second) }
    val alto = apps?.first?.let(::acha); val resto = apps?.second?.let(::acha)
    @Composable fun linha(k: String, nome: String) {
        val ic by produceState<android.graphics.Bitmap?>(null, k) { value = withContext(Dispatchers.IO) { Imagem.app(c, k) } }
        val v = when (t) { Tela.FAVORITOS -> k in p.favoritos; else -> k in p.semIlha }; val m = p.mostra(k)
        Row(Modifier.fillMaxWidth().then(if (porApp) Modifier.clickable(role = Role.Button) { aberto = if (aberto == k) "" else k }.semantics { stateDescription = m.nome } else Modifier.toggleable(v, role = Role.Switch) {
            if (t == Tela.FAVORITOS && !v && p.favoritos.size >= 4) { Toast.makeText(c, tr("Já são 4. Tire um para trocar", "That's already 4. Remove one to swap"), Toast.LENGTH_SHORT).show(); return@toggleable }
            Ajustes.mudar { if (t == Tela.FAVORITOS) it.copy(favoritos = if (v) it.favoritos - k else it.favoritos + k) else it.copy(semIlha = if (v) it.semIlha - k else it.semIlha + k) }
        }).padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { ic.let { if (it != null) Foto(it, 36.dp, 9.dp) else Spacer(Modifier.size(36.dp)) }; Spacer(Modifier.width(14.dp)); T(nome, 16, Modifier.weight(1f), linhas = 2)
            if (!porApp) Interruptor(v) else { T(m.curto, 15, Modifier.padding(start = 10.dp), cor = SEC); Icone(Ic.seta, Color(0xFF5A5A5F), 20.dp) } }
        if (porApp) AnimatedVisibility(aberto == k) { Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)).background(CARTAO)) { Escolha(Mostra.entries, m, { it.nome }) { e -> Ajustes.mudar { it.mostrar(k, e) }; aberto = "" } } }
    }
    if (alto == null || resto == null) T(tr("Lendo os apps", "Reading apps"), 15, Modifier.padding(20.dp), cor = SEC) else if (alto.isEmpty() && resto.isEmpty()) T(tr("Nenhum app com esse nome", "No app with that name"), 15, Modifier.padding(20.dp), cor = SEC)
    else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        if (alto.isNotEmpty()) { item { T(tr("Com regra ou recentes", "With a rule or recent"), 13, Modifier.padding(20.dp, 8.dp, 20.dp, 4.dp).semantics { heading() }, cor = SEC) }; items(alto, { it.first }) { (k, nome) -> Column { linha(k, nome) } }
            if (resto.isNotEmpty()) item { T(tr("Outros apps", "Other apps"), 13, Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp).semantics { heading() }, cor = SEC) } }
        items(resto, { it.first }) { (k, nome) -> Column { linha(k, nome) } } }
}

/** Os aparelhos pareados com o modelo de cada um, e a coleção para ver a animação sem precisar conectar. */
@Composable
private fun AparelhosTela(p: Prefs) {
    val c = LocalContext.current; var n by remember { mutableIntStateOf(0) }; LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { n++ }
    val pode = remember(n) { Aparelhos.pode(c) }; val pares by produceState(emptyList<android.bluetooth.BluetoothDevice>(), n, pode) { value = withContext(Dispatchers.IO) { Aparelhos.pareados(c) } }
    var negou by remember { mutableStateOf(false) }; var escolhendo by rememberSaveable { mutableStateOf("") }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { negou = !it; n++ }
    val ver = { nome: String, m: Modelo3D -> experimentar(c) { Central.testar(Aparelhos.item(nome, m), Conexoes.SEGUNDOS) } }
    Grupo(rodape = tr("A animação toca uma vez quando o aparelho conecta e para. A bateria do aparelho aparece quando ele informa ao Android.", "The animation plays once when the device connects, then stops. The device's battery shows when it reports it to Android.")) { Chave(tr("Animação ao conectar", "Animation on connect"), p.aparelhos, ultimo = true) { v -> Ajustes.mudar { it.copy(aparelhos = v) } } }
    if (!pode) Grupo(tr("Falta liberar", "Permission needed"), tr("Sem isso a ilha reconhece só fones e caixas de som, e não vê a bateria deles.", "Without this the island only recognizes headphones and speakers, and can't see their battery.")) { Passo(tr("Dispositivos por perto", "Nearby devices"), if (negou) tr("Abra Permissões nas informações do app", "Open Permissions in App info") else tr("Para reconhecer relógio, controle, teclado e carro", "To recognize watches, controllers, keyboards and cars"), false, true) {
        if (negou) c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))) else pedir.launch(Manifest.permission.BLUETOOTH_CONNECT) } }
    if (pares.isNotEmpty()) Grupo(tr("Seus aparelhos", "Your devices"), tr("Toque em um para trocar o modelo ou deixar sem animação.", "Tap one to change its model or turn its animation off.")) { pares.forEachIndexed { k, d ->
        val nome = Aparelhos.nome(d) ?: return@forEachIndexed; val m = Aparelhos.modelo(d, p)
        LinhaAparelho(Aparelhos.limpo(nome), m?.nome ?: tr("Sem animação", "No animation"), m) { escolhendo = if (escolhendo == nome) "" else nome }
        if (escolhendo == nome) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp, 4.dp, 12.dp, 12.dp), Arrangement.spacedBy(8.dp)) {
            val marca = { v: String? -> Ajustes.mudar { a -> a.copy(modelos = if (v == null) a.modelos - nome else a.modelos + (nome to v)) } }
            Opcao(tr("Nenhum", "None"), null, m == null) { marca(Aparelhos.NENHUM) }
            Modelo3D.entries.forEach { x -> Opcao(x.nome, x, x == m) { marca(x.name); ver(nome, x) } }
        }
        if (k < pares.lastIndex) Div()
    } }
    Aparelhos.famosos.forEach { (marca, l) -> Grupo(marca, if (marca == "Samsung") tr("Toque em qualquer um para ver a animação.", "Tap any of them to see the animation.") else null) { l.forEachIndexed { k, nome ->
        val m = remember(nome) { Aparelhos.achar(nome) }; if (m != null) LinhaAparelho(nome, null, m) { ver(nome, m) }; if (k < l.lastIndex) Div() } } }
}
@Composable
private fun LinhaAparelho(nome: String, sub: String?, m: Modelo3D?, f: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = f).padding(12.dp, 6.dp, 16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
    if (m != null) Pose(m.name, 48.dp) else Spacer(Modifier.size(48.dp)); Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) { T(nome, 16); if (sub != null) T(sub, 13, cor = SEC) }; Icone(Ic.seta, SEC, 18.dp)
}
@Composable
private fun Opcao(nome: String, m: Modelo3D?, sim: Boolean, f: () -> Unit) = Column(Modifier.width(92.dp).clip(RoundedCornerShape(14.dp)).background(if (sim) ROXO.copy(.45f) else Color(0xFF2C2C2E)).clickable(role = Role.RadioButton, onClick = f).semantics { selected = sim }.padding(6.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    if (m != null) Pose(m.name, 60.dp) else Box(Modifier.size(60.dp), Alignment.Center) { Icone(Ic.celular, SEC, 26.dp) }; T(nome, 11, Modifier.padding(top = 4.dp).height(30.dp), linhas = 2, alinhar = TextAlign.Center)
}
