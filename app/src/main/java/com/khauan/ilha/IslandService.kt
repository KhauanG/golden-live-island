package com.khauan.ilha

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.AlarmManager
import android.app.RemoteInput
import android.content.*
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.*
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.*
import androidx.savedstate.*
import kotlin.math.abs
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** O que a interface precisa saber sobre o aparelho. */
class Estado {
    var expandida by mutableStateOf(false)
    /** Chave do que está aberto; vazia quando é o painel da ilha sem atividade. */
    var aberto by mutableStateOf("")
    /** Chamada tocando que a pessoa preferiu deixar pequena. */
    var chamadaMenor by mutableStateOf<String?>(null)
    var bloqueado by mutableStateOf(false)
    /** Cada vez que a tela acende o desenho recomeça: o cartão ou a largura de antes não aparece por um instante na tela de bloqueio. */
    var vez by mutableStateOf(0); var faixa = ""
    var deitado by mutableStateOf(false)
    var cheia by mutableStateOf(false)
    /** A tela cheia de quem está ligando já está na frente: o cartão da ilha taparia o nome e os botões dela. */
    var naChamada by mutableStateOf(false)
    var appOculto by mutableStateOf(false)
    var economia by mutableStateOf(false)
    var lanterna by mutableStateOf(false)
    /** A tela de tamanho ou de aparência está aberta: a ilha fica à vista mesmo sem atividade. */
    var ajustando by mutableStateOf(false)
    var respondendo by mutableStateOf(false)
    /** O que ficou escrito e não foi enviado, por notificação. */
    val rascunhos = HashMap<String, String>()
    /** Centro da câmera em dp: distância do topo e desvio do meio da tela. Nulo quando não há recorte. */
    var cameraY by mutableStateOf<Float?>(null)
    var cameraX by mutableFloatStateOf(0f)
    var telaLargura by mutableFloatStateOf(360f)
    /** Em dp, da esquerda da tela: onde acabam o relógio e as notificações e onde começam o sinal e a bateria. Zero quando não deu para medir. */
    var barraEsq by mutableFloatStateOf(0f)
    var barraDir by mutableFloatStateOf(0f)
    /** Altura do recorte da câmera em dp: muda quando a pessoa altera o zoom da tela. */
    var cameraTam by mutableFloatStateOf(0f)
    /** O que a última leitura achou na barra: só tipo e posição, nunca o texto. Aparece em Tamanho e posição. */
    var pecas by mutableStateOf(emptyList<Barra.Peca>()); var pecasTrava by mutableStateOf(emptyList<Barra.Peca>())
    /** O texto só é montado quando alguém olha. */
    val barraVista get() = Barra.texto(pecas)
    val travaVista get() = Barra.texto(pecasTrava)
}

@SuppressLint("ViewConstructor")
class Janela(c: Context, private val chegou: () -> Unit, private val fora: () -> Unit, private val volta: () -> Unit) : FrameLayout(c) {
    private val compasso = Compasso(c)
    private val olho = object : android.database.ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(eu: Boolean) = compasso.ler() }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); post(chegou)
        // Antes de os filhos entrarem na janela, e de novo cada vez que ela é recolocada: o Compose usa este ritmo no lugar da escala do Android.
        compasso.ler(); runCatching { context.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, olho) }
        compositionContext = createLifecycleAwareWindowRecomposer(compasso)
        // Do Android 16 em diante o gesto de voltar não chega mais como tecla.
        if (Build.VERSION.SDK_INT >= 33) runCatching { findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { volta() } }
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); runCatching { context.contentResolver.unregisterContentObserver(olho) } }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { fora(); return true }
        return super.dispatchTouchEvent(e)
    }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) volta(); return true }
        return super.dispatchKeyEvent(e)
    }
}

class IslandService : AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner {
    companion object { var ativo: IslandService? = null; private const val SISTEMA = "com.android.systemui"; private val CONFERE = Any() }
    private val reg = LifecycleRegistry(this); override val lifecycle: Lifecycle get() = reg
    private val salvo = SavedStateRegistryController.create(this); override val savedStateRegistry get() = salvo.savedStateRegistry
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.w("Ilha", "tarefa", e) })
    val estado = Estado()
    private lateinit var wm: WindowManager; private lateinit var raiz: Janela; private lateinit var lp: WindowManager.LayoutParams
    private val h = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val cameras by lazy { getSystemService(CameraManager::class.java) }
    private var camera: String? = null
    private var modoSom = -1; private var pronto = false; private var montado = false

    override fun onServiceConnected() {
        Ajustes.iniciar(this); ativo = this; ligacao++
        if (montado) { configurar(); return } // o sistema pode ligar de novo a mesma instância: sem isto os ouvintes abaixo dobrariam
        montar()
        escopo.launch { Ajustes.fluxo.map { Triple(it.semIlha, it.medirBarra && it.ligada, it.ligada to it.anotar) }.distinctUntilChanged().collect { (s, mede, geral) ->
            medeBarra = mede; temApps = s.isNotEmpty() && geral.first; surda = false; if (!temApps) estado.appOculto = false; configurar(); conferirCheia()
            if (!Ajustes.atual.medirBarra) { medidasBarra.clear(); estado.barraEsq = 0f; estado.barraDir = 0f }
            medirBarra()
        } }
        escopo.launch { Ajustes.fluxo.map { listOf(it.notificacoes, it.guardar, it.musica, it.chamadas, it.progresso, it.cronometros, it.semAviso, it.alarmes, it.gravacoes, it.roteador, it.juntarPedidos, it.soVivos, it.propaganda) }.distinctUntilChanged().collect { NotifService.ativo?.reavaliar() } }
        escopo.launch { Ajustes.fluxo.map { Triple(it.sumirCheia, it.emVideos, it.ligada) }.distinctUntilChanged().collect { vigiar(); IslandTile.atualizar(this@IslandService) } }
        vivas(NotifService.ativo?.temVivas == true); IslandTile.atualizar(this)
    }

    private var medeBarra = false; private var temApps = false; private var aoVivo = false
    /** Exceção, não rotina: só por 4 s, quando a barra ou a cortina avisa dezenas de vezes sem que nada útil mude. */
    private var surda = false
    /** Enquanto algum app tem uma notificação ao vivo, a ficha dela entra e sai da barra a cada troca de app: aí cada troca pede mais leituras. */
    fun vivas(sim: Boolean) { if (sim == aoVivo) return; aoVivo = sim; if (montado) remedir() }
    /** Começo, ficha entrando e ficha parada: na troca de app a ficha anda sem avisar. */
    private fun remedir() { if (!telaLigada) return; h.removeCallbacks(passo); medirBarra(); for (t in longArrayOf(120, 450, 1000)) h.postDelayed(passo, t); h.removeCallbacks(confirmar); h.postDelayed(confirmar, 2400) }
    private val passo = Runnable { medirBarra() }
    private val confirmar = Runnable { medirBarra() }
    /** O que a escuta deve ser. A [ligacao] entra na conta porque, religado, o sistema esquece tudo o que foi pedido. */
    private data class Escuta(val ligacao: Int, val tipos: Int, val marcas: Int, val cache: Boolean)
    private var ligacao = 0; private val pedido = Ultimo<Escuta>()
    private var posto: Escuta? = null; private var cacheLigado: Escuta? = null // o que o sistema já sabe; só a fila mexe
    /**
     * Só a interface do sistema é ouvida, nunca o conteúdo dos outros apps. Cada gravação aqui faz o Android refazer a acessibilidade do celular
     * inteiro, então só acontece quando algo muda, e fora da linha principal. Entrar e sair da tela cheia não muda nada: [barraAvisou] descarta.
     */
    private fun configurar() {
        val ouve = medeBarra && telaLigada && !foraDaqui && !surda; val janelas = vigia || medeBarra || temApps
        val tipos = (if (janelas && telaLigada) AccessibilityEvent.TYPE_WINDOWS_CHANGED else 0) or (if (ouve) AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED else 0)
        val marcas = if (!janelas) 0 else AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
            (if (Ajustes.atual.anotar) AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS else 0) // os nomes das peças só servem ao diagnóstico
        if (!pedido.pede(Escuta(ligacao, tipos, marcas, ouve))) return
        // A fila é uma só e cada volta grava o pedido mais novo, não o que a chamou: um antigo nunca ganha de um novo.
        escopo.launch { withContext(leitor) { pedido.alvo?.takeIf { a -> !runCatching { gravar(a) }.getOrDefault(false) } }?.let(pedido::falhou) }
    }
    private fun gravar(a: Escuta): Boolean {
        if (posto?.copy(cache = a.cache) != a) {
            val i = serviceInfo ?: return false
            // O aviso de janela que entra ou sai vem sem nome de pacote: o nulo na lista deixa ele passar sem abrir a porta para os outros apps.
            @Suppress("UNCHECKED_CAST")
            i.packageNames = arrayOf<String?>(SISTEMA, null) as Array<String>
            i.eventTypes = a.tipos; i.flags = a.marcas; i.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC; i.notificationTimeout = 0 // sem espera: ela não junta avisos, só atrasa cada um
            serviceInfo = i; posto = a
        }
        // Com o cache, a barra inteira vem em poucas respostas; ligado com a tela apagada ou escondida, só traria avisos à toa.
        if (Build.VERSION.SDK_INT >= 33 && (cacheLigado?.ligacao != a.ligacao || cacheLigado?.cache != a.cache)) { if (!setCacheEnabled(a.cache)) return false; cacheLigado = a }
        return true
    }
    private var colarEm = 3000L
    /** O sistema pode recusar a janela logo depois de ligar o celular; tenta de novo, cada vez com mais calma e só com a tela acesa. O pai existe desde o addView; "attached" só vale depois do primeiro desenho. */
    private fun colar() { h.removeCallbacks(recolar); if (raiz.parent == null) runCatching { wm.addView(raiz, lp) }.onSuccess { colarEm = 3000L }
        .onFailure { android.util.Log.w("Ilha", "janela", it); if (telaLigada) h.postDelayed(recolar, colarEm); colarEm = (colarEm * 2).coerceAtMost(60_000L) } }
    private val recolar = Runnable { if (telaLigada) colar() }

    private fun montar() {
        montado = true
        salvo.performRestore(null); reg.currentState = Lifecycle.State.CREATED
        wm = getSystemService(WindowManager::class.java)
        lp = WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, BASE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; title = NOME
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            setFitInsetsTypes(0); windowAnimations = 0
            if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
        }
        raiz = Janela(this, { idIlha = -1; aplicarToque() }, { if (!estado.respondendo || raiz.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) != true) recolher() }, ::recolher) // tocar no teclado também conta como fora
        raiz.setViewTreeLifecycleOwner(this); raiz.setViewTreeSavedStateRegistryOwner(this)
        raiz.addView(ComposeView(this).apply { setContent { androidx.compose.runtime.key(estado.vez) { Ilha(estado, this@IslandService) } } })
        medir()
        colar(); escopo.launch { vigiarTela() }
        val pm = getSystemService(PowerManager::class.java)
        estado.economia = pm.isPowerSaveMode; estado.bloqueado = trancado()
        registerReceiver(receptor, IntentFilter().apply {
            listOf(Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT, Intent.ACTION_POWER_CONNECTED, Intent.ACTION_BATTERY_LOW,
                AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED, Intent.ACTION_AIRPLANE_MODE_CHANGED,
                AudioManager.RINGER_MODE_CHANGED_ACTION, PowerManager.ACTION_POWER_SAVE_MODE_CHANGED).forEach(::addAction)
        }, RECEIVER_EXPORTED) // USER_PRESENT vem da interface do sistema, que não conta como "sistema" para um receptor fechado; todos estes avisos são protegidos
        tela(pm.isInteractive)
        modoSom = audio.ringerMode
        audio.registerAudioDeviceCallback(fones, h); conexoes.ligar(); Sistema.ligar(this)
        runCatching { cameras.registerTorchCallback(tocha, h) }
        runCatching { cameras.registerAvailabilityCallback(usoCamera, h) }; runCatching { audio.registerAudioRecordingCallback(usoMicrofone, h) }
        acharCamera(); h.postDelayed(::conferirLeitor, 15_000)
        for (t in longArrayOf(3000, 15000, 60000)) h.postDelayed(::conferirTrava, t)
        h.postDelayed({ pronto = true }, 1500) // os ouvintes acima começam contando o que já estava ligado
    }

    private fun acharCamera() { if (camera == null) runCatching { camera = cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } } }
    private val vigia get() = Ajustes.atual.ligada && (Ajustes.atual.sumirCheia || Ajustes.atual.emVideos)
    /** Liga ou desliga a procura por tela cheia conforme os ajustes. */
    private fun vigiar() { if (!montado) return; if (!vigia) porCheia(false); configurar(); conferirCheia() }
    private fun porCheia(c: Boolean) { if (c == estado.cheia) return; estado.cheia = c; if (!montado) return; h.removeCallbacks(rondar); if (c) { medindo?.cancel(); avisoEm = 0L; surda = false; ronda = RONDA; h.postDelayed(rondar, ronda) } else { surda = false; h.post { medirBarra() }; h.post { if (telaLigada) NotifService.ativo?.soltarGuardadas() } }; configurar() } // apagada, quem solta é o acender
    private var ronda = RONDA
    /** App que esconde a barra devagar: o último aviso pode chegar antes de ela sair, e não vem outro. Uma conferência só, depois que as janelas sossegam. Barra puxada num vídeo: se o app sai da tela cheia com ela ainda à vista, nenhuma janela muda e ninguém avisa. */
    private val passageira = Runnable { conferirCheia() }
    /** Segurança para a ilha nunca ficar escondida à toa, caso o sistema não avise que a tela cheia acabou. Num filme inteiro são umas poucas voltas. */
    private val rondar: Runnable = object : Runnable { override fun run() { if (estado.cheia && telaLigada) { conferirCheia(); ronda = (ronda * 2).coerceAtMost(60_000L); h.postDelayed(this, ronda) } } }
    /** Uma leitura de janelas por vez: cancelar não interrompe uma pergunta em andamento, e duas juntas mexeriam no mesmo cache. */
    @OptIn(ExperimentalCoroutinesApi::class) private val leitor = Dispatchers.Default.limitedParallelism(1)
    /** Perguntar a um app travado pode levar segundos; por isso tem fila própria e nada espera por ela. */
    @OptIn(ExperimentalCoroutinesApi::class) private val perguntador = Dispatchers.IO.limitedParallelism(2)
    private val sinal = Channel<Unit>(Channel.CONFLATED); private var palpiteAte = 0L
    /** Barato: uma rajada de avisos vira uma leitura só. */
    fun conferirCheia() { if (montado && (vigia || temApps) && telaLigada) sinal.trySend(Unit) }
    /** Some com uma leitura. Para voltar confere de novo, porque entre dois apps em tela cheia a barra aparece por um instante. */
    private suspend fun vigiarTela() { for (x in sinal) try {
        if (!telaLigada) continue
        conferirTrava(); val r = withContext(leitor) { lerTela() }
        if (r != null && r != estado.cheia) {
            val firme = r || run { delay(maxOf(120L, palpiteAte - SystemClock.uptimeMillis())); withContext(leitor) { lerTela() } == r }
            if (firme && telaLigada && (vigia || !r)) porCheia(r)
        }
        delay(40)
    } catch (e: CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("Ilha", "tela cheia", e) } }
    /**
     * A barra é perguntada ao gerente de janelas ([WindowManager.getMaximumWindowMetrics]). Nunca use rootWindowInsets da nossa janela: ela fica
     * acima da barra e por isso recebe sempre "escondida".
     */
    private fun lerTela(): Boolean? = runCatching {
        if (estado.cheia && Build.VERSION.SDK_INT >= 33) clearCache() // a ronda existe para quando o sistema não avisa: a lista guardada repetiria o engano
        val p = Ajustes.atual; val m = wm.maximumWindowMetrics; val js by lazy(LazyThreadSafetyMode.NONE) { windows }
        val trava = estado.bloqueado; val barra = m.windowInsets.isVisible(WindowInsets.Type.statusBars())
        val sumir = p.sumirCheia && p.ligada; val videos = p.emVideos && p.ligada
        val liga = Central.continuos.value.values.firstOrNull { it.chamando && it.pacote.isNotEmpty() && (trava || "incallui" in it.pacote) }
        val app = if (liga == null && (trava || !barra && sumir || !videos && !temApps)) null else appDaFrente(js, m.bounds); val dono = app?.let(::donoDe)
        (liga != null && dono == liga.pacote).let { n -> if (n != estado.naChamada) h.post { estado.naChamada = n } }
        if (trava) frente = "" else if (dono != null) frente = dono
        if (!trava && (dono != null || temApps && barra && (app == null && dividida(js) || app != null && app.id == mudo))) h.post { ocultar(dono.orEmpty()) }
        sumico.avaliar(SystemClock.elapsedRealtime(), estado.cheia, barra, sumir, videos, trava, { naLista(js, m) }, { capa(js, m) }) {
            if (app == null) (if (js.none { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }) null else false) else if (dono != null) ehVideo(dono) else if (app.id == mudo) false else null
        }.also { h.removeCallbacks(tirarDuvida); if (sumico.espera > 0) h.postDelayed(tirarDuvida, sumico.espera + 50) }
    }.onFailure { android.util.Log.w("Ilha", "tela cheia", it) }.getOrDefault(false) // sem resposta, a ilha aparece
    /** O app na tela, quando se sabe qual é. */
    @Volatile var frente = ""; private set
    private val sumico = Sumico(); private val tirarDuvida = Runnable { conferirCheia() }
    private fun faixaDe(m: WindowMetrics): Int { val d = resources.displayMetrics.density; return maxOf(m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top, (28 * d).toInt()) + (6 * d).toInt() }
    private fun medidas(js: List<AccessibilityWindowInfo>): List<Pair<Triple<Int, Int, Int>, Boolean>> { val b = Rect(); return js.filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }.map { it.getBoundsInScreen(b); Triple(b.top, b.width(), b.height()) to it.isFocused } }
    /** A barra na lista de janelas. Lista vazia não prova nada: o sistema a esvazia por instantes. */
    private fun naLista(js: List<AccessibilityWindowInfo>, m: WindowMetrics) = if (js.isEmpty()) null else Barra.naLista(medidas(js).map { it.first }, m.bounds.width(), faixaDe(m))
    private fun capa(js: List<AccessibilityWindowInfo>, m: WindowMetrics) = Barra.capa(medidas(js), m.bounds.width(), m.bounds.height(), faixaDe(m))
    private fun dividida(js: List<AccessibilityWindowInfo>) = js.any { it.type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER }
    /** Na tela dividida nenhum app é dono da tela, nem o que ficou com a parte maior. */
    private fun appDaFrente(js: List<AccessibilityWindowInfo>, tela: Rect): AccessibilityWindowInfo? { val b = Rect(); return if (dividida(js)) null else js.firstOrNull { it.getBoundsInScreen(b); it.type == AccessibilityWindowInfo.TYPE_APPLICATION && !it.isInPictureInPictureMode && b.width() >= tela.width() * .9f && b.height() > tela.height() * .6f } }

    /** De quem é cada janela. Do app só interessa isso; o conteúdo não é lido, e cada janela é perguntada uma vez. */
    private val donos = android.util.LruCache<Int, String>(16); private val perguntando = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    @Volatile private var mudo = -1; private var tentativas = 0
    private fun donoDe(j: AccessibilityWindowInfo): String? {
        donos.get(j.id)?.let { return it }
        if (j.id != mudo && perguntando.add(j.id)) escopo.launch {
            val p = withContext(perguntador) { runCatching { (if (Build.VERSION.SDK_INT >= 33) j.getRoot(0) else j.root)?.packageName?.toString() }.getOrNull() }
            perguntando -= j.id
            // O app ainda estava abrindo e não disse quem é: tenta mais algumas vezes, e na dúvida a ilha fica à vista.
            if (p != null) { donos.put(j.id, p); tentativas = 0; conferirCheia() } else if (tentativas++ < 3) h.postDelayed(::conferirCheia, 700) else { tentativas = 0; mudo = j.id; conferirCheia() }
        }
        return null
    }
    private val videos = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private fun ehVideo(p: String) = videos.getOrPut(p) { val c = runCatching { packageManager.getApplicationInfo(p, 0).category }.getOrDefault(-1)
        p in Regras.DE_VIDEO || c == android.content.pm.ApplicationInfo.CATEGORY_GAME || c == android.content.pm.ApplicationInfo.CATEGORY_VIDEO }
    /** "Sem ilha em certos apps": vale o app que ocupa a tela; painel lateral, teclado e janelinhas não contam. */
    private fun ocultar(dono: String) { val some = temApps && dono != SISTEMA && dono in Ajustes.atual.semIlha; if (some != estado.appOculto) { estado.appOculto = some; configurar(); if (!some) medirBarra() } }

    /** Nem todo desbloqueio avisa (sem senha, ou logo depois de ligar o celular): confere sempre que a barra muda. */
    fun conferirTrava() { if (montado && reg.currentState == Lifecycle.State.RESUMED) { val t = trancado(); if (t && SystemClock.elapsedRealtime() - soltouEm < 1500) return; if (t != estado.bloqueado) { travar(t); h.post { medirBarra() }; h.post(::conferirCheia) } } }
    /** A tela de bloqueio tem outra barra, com a operadora no lugar do relógio: cada uma guarda a sua medida. */
    private fun travar(t: Boolean) { if (t != estado.bloqueado) { trocarMedida(estado.telaLargura, t); estado.bloqueado = t
        // Desbloquear de volta no jogo ou no vídeo: já volta escondida, e a conferência que vem em seguida desfaz se for outro app.
        if (t) { eraCheia = estado.cheia; porCheia(false) } else { h.removeCallbacks(repouso); if (eraCheia && vigia) { palpiteAte = SystemClock.uptimeMillis() + 600; porCheia(true) }; eraCheia = false }; if (temApps) configurar() } }
    private var eraCheia = false; private var soltouEm = 0L
    private fun trocarMedida(largura: Float, trava: Boolean) {
        medindo?.cancel(); avisoEm = 0L; medidor.zerar(); freio.soltar(); idBarra = -1; ancora = null; vigias = emptyList(); lidaEm = 0L
        if (estado.barraDir > 0f && !emprestada) medidasBarra[estado.telaLargura to estado.bloqueado] = estado.barraEsq to estado.barraDir
        if (trava) { contorno(largura); return }
        val sua = medidasBarra[largura to false]; val outra = medidasBarra[largura to true]; emprestada = sua == null && outra != null
        val (a, b) = sua ?: outra ?: (0f to 0f); estado.barraEsq = a; estado.barraDir = b
    }
    /** Bloqueado e ainda sem medir: as duas bordas em cima da câmera deixam só o contorno dela, que não alcança ícone nenhum. */
    private fun contorno(largura: Float) { if (!Ajustes.atual.medirBarra) return; emprestada = true; val x = largura / 2 + estado.cameraX + Ajustes.atual.deslocX; estado.barraEsq = x; estado.barraDir = x }
    private var emprestada = false; private val medidasBarra = HashMap<Pair<Float, Boolean>, Pair<Float, Float>>()
    private val medidor = Medidor(); private val freio = Freio()
    private var medindo: Job? = null; private var pedidos = 0; private var urgente = false; private var lidaEm = 0L
    /** Quando chegou o primeiro aviso ainda não resolvido, para saber quanto a ilha demorou. */
    private var avisoEm = 0L
    private val acorda = Channel<Unit>(Channel.CONFLATED)

    /** Algo vai mexer na barra e o sistema avisou por outro caminho: mede já e confere quando a animação acabar. [flutua]: também vem um aviso por cima, que esconde o relógio por uns 5 s. */
    fun barraMudou(flutua: Boolean = false) { if (!montado || !telaLigada) return; if (flutua) segurar(5_500); medirBarra(urge = true); h.removeCallbacks(confirmar); h.postDelayed(confirmar, 2400) }
    /** Por um tempo a barra pode estar vazia só de passagem: a ilha encolhe se precisar, mas não cresce. */
    private fun segurar(ms: Long) = medidor.segurar(SystemClock.elapsedRealtime(), ms)
    /** Ao acender bloqueado, podem ter chegado ícones com a tela apagada: aparece só o contorno da câmera, e o resto quando a medida chegar. Cartão de chamada e alarme não dependem disso. */
    private fun acenderBloqueado() {
        if (!estado.bloqueado || !Ajustes.atual.medirBarra) return
        contorno(estado.telaLargura); medidor.zerar(); h.removeCallbacks(confirmar); h.postDelayed(confirmar, 1300); h.removeCallbacks(repouso); h.postDelayed(repouso, 3500)
    }
    private val repouso = Runnable { medirBarra() }
    private val assentar = Runnable { medirBarra() }
    private val soltar = Runnable { medirBarra() }

    /** No bloqueio o app escolhido não está na frente: a ilha aparece e precisa medir. */
    private val foraDaqui get() = estado.appOculto && !estado.bloqueado
    private fun podeMedir() = montado && medeBarra && Ajustes.atual.medirBarra && Ajustes.atual.ligada && !foraDaqui && !estado.cheia && telaLigada
    /** Mede já. Pedidos no meio de uma leitura viram uma leitura a mais, nunca uma fila. [aviso] é a hora do aviso do sistema; [urge] passa na frente do freio. */
    fun medirBarra(aviso: Long = 0L, urge: Boolean = false) {
        if (!podeMedir()) return
        val lendo = medindo?.isActive == true; if (!lendo) conferirTrava()
        if (avisoEm == 0L) avisoEm = if (aviso > 0) aviso else SystemClock.uptimeMillis()
        pedidos++; if (urge) { urgente = true; freio.soltar() }
        if (lendo) acorda.trySend(Unit) else medindo = escopo.launch { medirAteAssentar() }
    }
    /** Espera [ms], ou menos se chegar um pedido novo; com [soUrgente], só um urgente interrompe. */
    private suspend fun pausa(ms: Long, soUrgente: Boolean) { val fim = SystemClock.elapsedRealtime() + ms
        while (true) { val falta = fim - SystemClock.elapsedRealtime(); if (falta <= 0 || withTimeoutOrNull(falta) { acorda.receive() } == null || !soUrgente || urgente) return } }
    private suspend fun medirAteAssentar() {
        var voltas = 0; var vazias = 0
        while (podeMedir()) {
            if (voltas++ >= 25) { h.removeCallbacks(assentar); h.postDelayed(assentar, 1000); return } // a barra não para quieta: solta e volta daqui a pouco
            val falta = freio.falta(SystemClock.elapsedRealtime(), lidaEm); if (falta > 0) pausa(falta, true)
            urgente = false; val vez = pedidos; val trava = estado.bloqueado; val d = resources.displayMetrics.density; val tela = wm.maximumWindowMetrics.bounds.width(); var ms = 0L
            val l = withContext(leitor) { val t0 = SystemClock.elapsedRealtime(); runCatching { lerIcones(d, trava) }.getOrNull().also { ms = SystemClock.elapsedRealtime() - t0 } }
            val agora = SystemClock.elapsedRealtime(); lidaEm = agora; Barra.Medidas.leu(ms, l == null || l.livres.isEmpty())
            if (trava != estado.bloqueado || !podeMedir()) continue
            if (l == null || l.livres.isEmpty()) { // barra escondida, ainda aparecendo, ou aparelho que não informa: fica a última medida
                freio.leu(false); if (vazias++ < 5) { pausa(100L * vazias, false); continue }; break
            }
            if (trava) estado.pecasTrava = l.pecas else estado.pecas = l.pecas
            val p = Regras.livre(l.livres, tela / 2 + ((estado.cameraX + Ajustes.atual.deslocX) * d).toInt(), tela); val e0 = estado.barraEsq; val d0 = estado.barraDir
            // Lado sem nada legível: a bateria está sempre lá, então é leitura falha, não espaço livre. Cresce no máximo até a largura fixa.
            val nova = d0 == 0f || emprestada; val meio = tela / 2 / d + estado.cameraX + Ajustes.atual.deslocX; val teto = Ajustes.atual.limite / 2f
            val le = if (p.first > 0) p.first / d else minOf(if (nova) tela / d else e0, maxOf(0f, meio - teto)); val ld = if (p.second < tela) p.second / d else maxOf(if (nova) 0f else d0, minOf(tela / d, meio + teto))
            val r = medidor.avaliar(Lida(le, ld, p.first <= 0 || l.duvida, p.second >= tela || l.duvida, l.coberta), e0, d0, agora, d0 == 0f || emprestada, trava)
            if (r.valeu) { emprestada = false; estado.barraEsq = r.esq; estado.barraDir = r.dir }
            val mudou = r.valeu && (r.esq != e0 || r.dir != d0); freio.leu(mudou)
            if (mudou) { Barra.Medidas.adaptou(SystemClock.uptimeMillis() - avisoEm, r.esq > e0 || r.dir < d0); if (r.espera == 0L) avisoEm = SystemClock.uptimeMillis() }
            if (vez != pedidos) continue
            if (r.espera > 700) { h.removeCallbacks(soltar); h.postDelayed(soltar, r.espera); break }
            if (r.espera > 0) pausa(r.espera, false) else if (mudou) pausa(120, false) else break
        }
        avisoEm = 0L
    }

    /** O que uma leitura achou. [duvida]: quase tudo estava escondido; [coberta]: há aviso flutuante ou cortina por cima. */
    private class Achado(val livres: List<Pair<Int, Int>>, val pecas: List<Barra.Peca>, val duvida: Boolean = false, val coberta: Boolean = false)
    private class Folha(val e: Int, val d: Int, val no: AccessibilityNodeInfo)
    @Volatile private var idBarra = -1; @Volatile private var ancora: AccessibilityNodeInfo? = null
    /** As duas peças que fazem as bordas: quando só um texto muda, basta reler estas. */
    @Volatile private var vigias = emptyList<Folha>()
    /** Só as posições do que está na barra de status. Janelas de aplicativos nem são abertas. */
    private fun lerIcones(d: Float, trava: Boolean): Achado {
        if (Build.VERSION.SDK_INT < 33) return lerBarra(d, trava)
        clearCache() // só na nossa memória, não vai ao sistema: garante posições novas
        try { return if (trava) lerBarra(d, true) else lerSolta(d) } finally { clearCache() } // vazio, o sistema não relê nada nosso a cada aviso
    }
    private fun peca(n: AccessibilityNodeInfo, e: Int, r: Int, d: Float) = Barra.Peca(n.className?.toString()?.substringAfterLast('.')?.take(40) ?: "?", (e / d).toInt(), (r / d).toInt(), !n.isVisibleToUser, if (Ajustes.atual.anotar) Barra.nomeTecnico(n.viewIdResourceName) else "")
    private fun ehFolha(n: AccessibilityNodeInfo) = n.childCount == 0 && (!n.contentDescription.isNullOrEmpty() || !n.text.isNullOrEmpty() || n.className?.let { "Image" in it || "Icon" in it } == true)
    /** A raiz da janela nunca traz os filhos junto; pedir o pai de um filho guardado traz a raiz e mais uns 49 nós numa resposta só. */
    @RequiresApi(33) private fun raizDe(j: AccessibilityWindowInfo): AccessibilityNodeInfo? {
        ancora?.takeIf { it.windowId == j.id }?.getParent(TUDO)?.let { return it }
        val r = j.getRoot(0) ?: return null
        ancora = if (r.childCount > 0) r.getChild(0, TUDO) else null; return r
    }
    /** Desbloqueado: a barra inteira em uma lista de janelas e uma pergunta a cada 50 nós. */
    @RequiresApi(33) private fun lerSolta(d: Float): Achado {
        val b = Rect(); val m = wm.maximumWindowMetrics; val tela = m.bounds.width(); val faixa = faixaDe(m)
        val doSistema = windows.filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
        val topo = doSistema.filter { it.getBoundsInScreen(b); !b.isEmpty && b.top < faixa && b.height() <= (90 * d).toInt() }
        // A barra ocupa a largura toda e fica embaixo da cortina e dos avisos flutuantes, que são do mesmo pacote.
        var raiz: AccessibilityNodeInfo? = null; var id = -1
        for (j in topo.asReversed()) { j.getBoundsInScreen(b); if (b.top <= 0 && b.width() >= tela) { val r = raizDe(j); if (r?.packageName == SISTEMA) { raiz = r; id = j.id; break } } }
        if (raiz == null) return Achado(emptyList(), emptyList())
        idBarra = id; var restam = 250; val vistas = ArrayList<Folha>(); val ocultas = ArrayList<Folha>(); val soltas = ArrayList<Pair<Int, Int>>(); val pecas = ArrayList<Barra.Peca>()
        // Fichas que o sistema desenha em janelinha própria, por cima da barra.
        for (j in topo) if (j.id != id) { j.getBoundsInScreen(b); if (b.width() < tela * .48f) { soltas += b.left to b.right; pecas += Barra.Peca("janela", (b.left / d).toInt(), (b.right / d).toInt()) } }
        fun andar(n: AccessibilityNodeInfo) {
            if (restam-- <= 0) return
            n.getBoundsInScreen(b); val e = b.left; val r = b.right
            // O fundo arredondado de um chip, que é clicável, vai além do texto dele.
            if (!b.isEmpty && b.bottom <= faixa && (ehFolha(n) || n.isClickable && r - e < tela * .45f)) { (if (n.isVisibleToUser) vistas else ocultas) += Folha(e, r, n); pecas += peca(n, e, r, d) }
            for (k in 0 until n.childCount) n.getChild(k, TUDO)?.let(::andar)
        }
        andar(raiz); val valem = vistas.ifEmpty { ocultas }; val todos = soltas + valem.map { it.e to it.d }
        val (le, ld) = Regras.livre(todos, tela / 2 + ((estado.cameraX + Ajustes.atual.deslocX) * d).toInt(), tela)
        vigias = listOfNotNull(valem.firstOrNull { it.d == le }, valem.firstOrNull { it.e == ld })
        return Achado(todos, pecas, ocultas.size > vistas.size, doSistema.any { it.getBoundsInScreen(b); it.id != id && Barra.cobre(b.top, b.width(), b.height(), tela, faixa) })
    }
    /** Tela de bloqueio, e a barra comum antes do Android 13. */
    private fun lerBarra(d: Float, trava: Boolean): Achado {
        val b = Rect(); val m = wm.maximumWindowMetrics; val tela = m.bounds.width(); val faixa = faixaDe(m)
        val doSistema = windows.filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
        val doTopo = doSistema.filter { j -> j.getBoundsInScreen(b); !b.isEmpty && b.top < faixa && b.height() <= (90 * d).toInt() }
        val barra = doTopo.lastOrNull { j -> j.getBoundsInScreen(b); b.top <= 0 && b.width() >= tela && j.root?.packageName == SISTEMA }
        // Bloqueado, os ícones ficam dentro da cortina, que cobre a tela toda.
        val cortina = if (!trava) null else doSistema.firstOrNull { j -> j.getBoundsInScreen(b); b.top <= 0 && b.width() >= tela && b.height() > (90 * d).toInt() && j.root?.packageName == SISTEMA }
        val fonte = cortina ?: barra ?: return Achado(emptyList(), emptyList())
        idBarra = fonte.id; vigias = emptyList(); var restam = if (cortina != null) 600 else 250; val vistos = ArrayList<Pair<Int, Int>>(); val ocultos = ArrayList<Pair<Int, Int>>(); val pecas = ArrayList<Barra.Peca>()
        for (j in doTopo) if (j.id != barra?.id && j.id != fonte.id) { j.getBoundsInScreen(b); if (b.width() < tela * .48f) { vistos += b.left to b.right; pecas += Barra.Peca("janela", (b.left / d).toInt(), (b.right / d).toInt()) } }
        fun andar(n: AccessibilityNodeInfo?) {
            if (n == null || restam-- <= 0) return
            n.getBoundsInScreen(b); if (cortina != null && (b.top >= faixa || !n.isVisibleToUser)) return // o resto da tela de bloqueio não interessa
            val e = b.left; val filhos = n.childCount
            // A caixa da operadora pode atravessar a câmera com um nome curto dentro: vale o tamanho aproximado do texto.
            val r = if (cortina != null && filhos == 0 && e < tela / 2 && b.right > tela / 2 && !n.text.isNullOrEmpty()) minOf(e + (n.text.length * 7.5f * resources.configuration.fontScale * d).toInt(), tela / 2 - (16 * d).toInt()) else b.right
            if (!b.isEmpty && b.bottom <= faixa && (ehFolha(n) || n.isClickable && r - e < tela * .45f)) { (if (n.isVisibleToUser) vistos else ocultos) += e to r; pecas += peca(n, e, r, d) }
            for (k in 0 until filhos) andar(n.getChild(k))
        }
        andar(fonte.root); if (cortina != null) andar(barra?.root)
        return if (trava) Achado(vistos, pecas) else Achado(vistos.ifEmpty { ocultos }, pecas, ocultos.size > vistos.size, doSistema.any { it.getBoundsInScreen(b); it.id != fonte.id && Barra.cobre(b.top, b.width(), b.height(), tela, faixa) })
    }

    private var conferidaEm = 0L
    private val ouvirDeNovo = Runnable { surda = false; configurar(); medirBarra() }
    /** Algo mudou na interface do sistema: separa o que pode ter mexido no espaço livre do que é só texto ou outra janela. */
    private fun barraAvisou(e: AccessibilityEvent) {
        if (!podeMedir()) { // em tela cheia nada disto serve; se vier demais, para de ouvir até ela acabar
            if (estado.cheia && telaLigada && !surda) { Barra.Medidas.inuteis++; if (freio.inutil(SystemClock.elapsedRealtime())) { Barra.Medidas.surdez++; surda = true; configurar() } }
            return
        }
        val agora = SystemClock.elapsedRealtime(); val t = e.contentChangeTypes; val nossa = idBarra < 0 || e.windowId == idBarra
        if (nossa && (t == 0 || t and AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE != 0)) {
            // Na tela de bloqueio a mesma janela traz o relógio e o player, que mudam toda hora: no máximo uma leitura a cada 10 s.
            val falta = if (estado.bloqueado) lidaEm + (if (emprestada) 1000 else 10_000) - agora else 0L
            Barra.Medidas.uteis++; conferidaEm = agora; h.removeCallbacks(textoMudou); if (falta <= 0) medirBarra(e.eventTime)
            h.removeCallbacks(assentar); h.postDelayed(assentar, maxOf(450L, falta)) // algumas animações andam sem avisar: uma leitura quando tudo parou
        } else { Barra.Medidas.inuteis++; if (nossa && !estado.bloqueado && !h.hasCallbacks(textoMudou)) h.postDelayed(textoMudou, (conferidaEm + 20_000 - agora).coerceAtLeast(0)) }
        if (nossa && !freio.cansado || surda || !freio.inutil(agora)) return
        Barra.Medidas.surdez++; surda = true; configurar(); h.removeCallbacks(ouvirDeNovo); h.postDelayed(ouvirDeNovo, 4_000)
    }
    /** Só texto mudou, como o relógio: relê as duas peças das bordas, e se nenhuma andou não há o que medir. */
    private val textoMudou = Runnable {
        conferidaEm = SystemClock.elapsedRealtime(); val v = vigias
        if (podeMedir() && !estado.bloqueado) escopo.launch {
            if (withContext(leitor) { v.isEmpty() || runCatching { val b = Rect(); v.any { f -> !f.no.refresh() || run { f.no.getBoundsInScreen(b); b.left != f.e || b.right != f.d } } }.getOrDefault(true) }) medirBarra()
        }
    }
    private var idIlha = -1 // o número da nossa janela: abrir e fechar a ilha também gera avisos
    private fun daIlha(e: AccessibilityEvent): Boolean { if (idIlha < 0) idIlha = runCatching { raiz.createAccessibilityNodeInfo()?.windowId }.getOrNull() ?: -1; return idIlha >= 0 && e.windowId == idIlha }
    private fun janelaMudou(e: AccessibilityEvent) {
        val o = e.windowChanges; if (!montado || daIlha(e)) return
        if (o == 0 || o and UTEIS != 0) { conferirCheia(); h.removeCallbacks(passageira); h.postDelayed(passageira, if (estado.cheia) 4_000 else 1_500) }
        if (o != 0 && o and (AccessibilityEvent.WINDOWS_CHANGE_ADDED or AccessibilityEvent.WINDOWS_CHANGE_REMOVED) == 0 || !podeMedir()) return
        if (e.windowId == idBarra) { idBarra = -1; ancora = null; vigias = emptyList() }
        if (aoVivo) remedir() else { h.removeCallbacks(assentar); h.postDelayed(assentar, 150) } // ficha em janelinha própria, ou a do app que saiu da frente
    }

    val telaLigada get() = reg.currentState == Lifecycle.State.RESUMED
    private fun trancado() = getSystemService(KeyguardManager::class.java).isKeyguardLocked
    /** Tela apagada: a composição para por completo e a janela sai da frente. */
    private fun tela(ligada: Boolean) {
        if (ligada) estado.vez++
        reg.currentState = if (ligada) Lifecycle.State.RESUMED else Lifecycle.State.CREATED
        raiz.visibility = if (ligada) View.VISIBLE else View.GONE
        surda = false; avisoEm = 0L; lidaEm = 0L; h.removeCallbacks(ouvirDeNovo)
        if (ligada) { colar(); configurar(); conferirCheia(); if (estado.cheia) { ronda = RONDA; h.removeCallbacks(rondar); h.postDelayed(rondar, ronda) }; acharCamera(); Central.vencer(); NotifService.ativo?.vencerMusica(); acenderBloqueado(); medirBarra(urge = true); NotifService.ativo?.soltarGuardadas(); conexoes.acendeu(); Saude.acendeu(); insistiu = 0; if (pronto) conferirLeitor() }
        else { medindo?.cancel(); listOf(passo, confirmar, repouso, assentar, soltar, textoMudou, recolar, rondar, passageira, tirarDuvida).forEach(h::removeCallbacks); configurar(); Central.soMensagens(); recolher(); Central.esquecerEscolha() }
    }

    private var religouEm = -60_000L; private var insistiu = 0
    /** Depois de atualizar o app, o sistema às vezes liga a acessibilidade e esquece o leitor de notificações. Pedir para religar só vale depois de pedir para soltar. */
    private fun conferirLeitor() {
        h.removeCallbacks(religar); val t = SystemClock.elapsedRealtime(); if (NotifService.ativo != null || !temNotif(this)) return
        val falta = Saude.insistir(t, religouEm, insistiu, telaLigada) ?: return
        h.postDelayed(religar, if (falta > 0) falta else 60_000); if (falta > 0) return
        religouEm = t; insistiu++; val eu = ComponentName(this, NotifService::class.java)
        runCatching { if (Build.VERSION.SDK_INT >= 34) android.service.notification.NotificationListenerService.requestUnbind(eu) }
        runCatching { android.service.notification.NotificationListenerService.requestRebind(eu) }
    }

    private val religar = Runnable { conferirLeitor() }
    /** O leitor caiu com a ilha ligada: pede já, sem esperar a tela apagar e acender, e insiste umas poucas vezes. Se não der, a próxima vez que ela acender tenta de novo. */
    fun leitorCaiu() { insistiu = 0; h.removeCallbacks(religar); h.postDelayed(religar, maxOf(3_000L, religouEm + 60_000 - SystemClock.elapsedRealtime())) }

    fun medir() {
        val m = wm.maximumWindowMetrics; val d = resources.displayMetrics.density
        val nova = m.bounds.width() / d
        if (nova != estado.telaLargura) { // cada posição e cada zoom tem a sua medida; na volta vale a última
            trocarMedida(nova, estado.bloqueado)
        }
        estado.telaLargura = nova
        estado.deitado = m.bounds.width() > m.bounds.height()
        val r = m.windowInsets.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty }
        estado.cameraY = r?.let { (if (it.top <= 0 && it.height() > it.width()) it.bottom - it.width() / 2f else it.exactCenterY()) / d }; estado.cameraTam = r?.let { it.width().coerceAtMost(it.height()) / d } ?: 0f; estado.cameraX = r?.let { (it.exactCenterX() - m.bounds.width() / 2f) / d } ?: 0f
        if (!Regras.noMeio(estado.cameraX, nova)) { estado.cameraX = 0f; estado.cameraTam = 0f } // no canto fica o relógio: a ilha vai para o meio, sem câmera para contornar
    }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); if (montado) { val era = estado.deitado; medir(); medirBarra()
        // Ao deitar, quase sempre é vídeo ou jogo: some na hora e volta logo depois se a barra estiver lá.
        if (!era && estado.deitado && Ajustes.atual.ligada && Ajustes.atual.sumirCheia && !estado.bloqueado && !estado.cheia) { palpiteAte = SystemClock.uptimeMillis() + 350; porCheia(true) }
        conferirCheia(); h.postDelayed(::conferirCheia, 400) // alguns apps escondem a barra só depois de girar
        if (estado.deitado) recolher() } }

    private var toque = android.graphics.Region(); private var recusada = false
    private fun aplicarToque() { if (Build.VERSION.SDK_INT >= 33) runCatching { raiz.rootSurfaceControl?.setTouchableRegion(toque) } }
    /**
     * A janela ocupa sempre a largura da tela e só a altura muda: se a largura mudasse, o sistema a moveria antes de a ilha
     * redesenhar, e a pílula pularia para o lado. O toque vale apenas em cima da ilha; o resto passa para o que está embaixo.
     */
    fun janela(esq: Float, dir: Float, alt: Float, x: Float, embaixo: Boolean, y: Float, toca: Boolean = true) {
        val d = resources.displayMetrics.density; val some = esq + dir <= 0f || alt <= 0f; val tela = wm.maximumWindowMetrics.bounds
        val pe = (esq * d).toInt(); val pd = (dir * d).toInt(); val na = (alt * d).toInt(); val nx = (x * d).toInt(); val fixa = Build.VERSION.SDK_INT >= 33
        // Presa embaixo, a altura também fica parada, porque ali é o topo da janela que andaria.
        val nh = if (some) 1 else if (!fixa) na else if (embaixo) maxOf(na, (380 * d).toInt()) else if (lp.height in na..na + (30 * d).toInt()) lp.height else { val g = (96 * d).toInt(); if (na <= g) na else (na + g - 1) / g * g } // sobra pouca não vale uma mudança; o cartão cresce em degraus
        val largura = if (fixa) WindowManager.LayoutParams.MATCH_PARENT else if (some) 1 else (2 * (maxOf(pe, pd) + abs(nx))).coerceAtMost(tela.width())
        val fl = BASE or (if (estado.expandida) WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else 0) or (if (some || !toca) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0) or
            (if (estado.respondendo) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        val g = (if (embaixo) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL; val ny = (y * d).toInt()
        val area = android.graphics.Region().apply { if (!some && toca) { val c = tela.width() / 2 + nx; set(c - pe, if (embaixo) nh - na else 0, c + pd, if (embaixo) nh else na) } }
        if (fixa && area != toque) { toque = area; aplicarToque() }
        if (!recusada && lp.width == largura && lp.height == nh && lp.flags == fl && lp.gravity == g && lp.y == ny) return
        lp.width = largura; lp.height = nh; lp.flags = fl; lp.gravity = g; lp.x = 0; lp.y = ny
        // Recusada, a medida não conta como posta: a próxima chamada igual tenta de novo.
        recusada = raiz.parent != null && runCatching { wm.updateViewLayout(raiz, lp) }.onFailure { android.util.Log.w("Ilha", "medida", it) }.isFailure
    }

    /** Uma mensagem abriu: anota já o que se sabe, e logo depois confere se ela apareceu mesmo. Uma conferência por mensagem. */
    fun conferirAviso(chave: String) {
        Chegadas.muda(chave, porQueNao() ?: Chegadas.TROCADA) // quando ela aparece, o próprio desenho corrige
        if (!telaLigada) return
        if (estado.cheia) conferirCheia()
        h.removeCallbacksAndMessages(CONFERE); h.postDelayed({ aparece(chave, false) }, CONFERE, 1_100)
    }
    /** Por que uma atividade que entrou agora não está à vista, para o registro. */
    fun motivo(i: Item): String? = if (estado.deitado && Ajustes.atual.deitado == Deitado.IMPORTANTE && !Regras.importa(i)) Chegadas.DEITADA else porQueNao()
    /** O motivo certo para o aviso de agora não estar à vista; nulo quando ele devia estar. */
    private fun porQueNao(): String? { val p = Ajustes.atual; return when {
        !telaLigada -> Chegadas.APAGADA
        !p.ligada -> Chegadas.ESCONDIDA
        estado.cheia -> if (p.emVideos && frente.isNotEmpty() && ehVideo(frente)) Chegadas.VIDEO else Chegadas.CHEIA
        foraDaqui -> Chegadas.EMAPP
        estado.deitado && p.deitado == Deitado.NADA -> Chegadas.DEITADA
        estado.bloqueado && p.bloqueio == Bloqueio.OCULTA -> Chegadas.BLOQUEADA
        estado.bloqueado && Central.aviso.value?.secreto == true -> Chegadas.SECRETA
        else -> null } }
    private fun aparece(chave: String, certeza: Boolean) {
        if (Chegadas.vista(chave) || Central.aviso.value?.chave != chave) return
        porQueNao()?.let { Chegadas.muda(chave, it); return }
        if (estado.expandida) return // há um cartão na mão da pessoa: o desenho está vivo, e refazer fecharia a resposta que ela escreve
        if (!certeza) { h.postDelayed({ aparece(chave, true) }, CONFERE, 400); return } // celular lento: o desenho pode estar na fila logo atrás desta conferência
        android.util.Log.w("Ilha", "aviso sem desenho"); Chegadas.muda(chave, Chegadas.SEMDESENHO); colar() // refazer a ilha inteira aqui já fechou resposta no meio: fica só o registro
    }

    fun recolher() { estado.respondendo = false; if (estado.expandida) { estado.expandida = false; Central.arrumar(estado.aberto) } else Central.soltar() } // chamada deixada pequena não é cartão aberto, mas também libera a fila
    /** Troca o que está aberto sem fechar o cartão; vazio é o painel da ilha. */
    fun trocar(chave: String) {
        val antes = estado.aberto; estado.respondendo = false; estado.aberto = chave; if (chave.isNotEmpty()) Central.preferida.value = chave
        if (antes != chave && Central.aviso.value?.chave == antes) Central.fecharAviso()
    }
    fun expandir(i: Item?) {
        if (estado.expandida) return
        if (i != null && i.chave == Central.aviso.value?.chave) Central.segurarAviso()
        conferirTrava(); vibrar(); estado.aberto = i?.chave ?: ""; if (i?.chamando == true) estado.chamadaMenor = null; estado.expandida = true
    }
    fun vibrar() { if (Ajustes.atual.vibrar) raiz.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }

    fun gesto(g: Gesto, i: Item?) {
        val k = Central.controle(i); val t = k?.transportControls
        when (g) {
            Gesto.EXPANDIR -> expandir(i)
            Gesto.ABRIR -> if (i == null || (i.abrir == null && i.pacote.isEmpty())) expandir(i) else abrir(i)
            Gesto.NOTIFICACOES -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            Gesto.PAINEL -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            Gesto.TOCAR -> Central.controles.entries.firstOrNull { it.value === k }?.key?.let { Som.alternar(it, i?.tipo == Tipo.MUSICA) }
            Gesto.PROXIMA -> t?.skipToNext()
            Gesto.LANTERNA -> lanterna()
            Gesto.CAPTURA -> captura()
            Gesto.NADA -> {}
        }
    }
    fun captura() { recolher(); h.postDelayed({ performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) }, 450) }
    fun bloquear() { recolher(); performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
    fun lanterna() { acharCamera(); camera?.let { runCatching { cameras.setTorchMode(it, !estado.lanterna) } } }

    fun abrir(i: Item) {
        recolher(); if (Central.aviso.value?.chave == i.chave) Central.fecharAviso()
        if (i.chave == Relogio.FIM) return // tocar no fim do timer só dispensa o alarme
        destravar {
            if (i.abrir == null || !enviar(i.abrir)) abrirApp(i.pacote)
            if (i.tipo == Tipo.NOTIFICACAO || i.tipo == Tipo.RECADO) { Central.tirar(i.chave); if (i.some) runCatching { NotifService.ativo?.cancelNotification(i.chave.removePrefix("n:")) } }
        }
    }
    /** Tira da ilha e da barra do celular, sem abrir nada; o cartão já fecha aqui. Para o app é como dispensar: a mensagem não fica como lida. */
    fun limpar(i: Item) {
        vibrar(); recolher(); if (Central.aviso.value?.chave == i.chave) Central.fecharAviso()
        Central.tirar(i.chave); val n = NotifService.ativo; if (n == null || !i.chave.startsWith("n:")) return
        escopo.launch(Dispatchers.Default) { runCatching {
            val l = aLimpar(i.chave.removePrefix("n:"), n.activeNotifications.orEmpty().map { Posta(it.key, it.groupKey, it.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY != 0, it.isClearable) })
            l.forEach(n::cancelNotification)
        }.onFailure { android.util.Log.w("Ilha", "limpar", it) } }
    }
    fun abrirApp(pacote: String) {
        recolher()
        val n = packageManager.getLaunchIntentForPackage(pacote) ?: return
        destravar { runCatching { startActivity(n.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
    fun acionar(b: Botao) { vibrar(); b.intent?.let { p ->
        val f = { if (!enviar(p)) android.widget.Toast.makeText(this, tr("O app não aceita mais este botão. Abra o app.", "The app no longer accepts this button. Open the app."), android.widget.Toast.LENGTH_LONG).show() }
        if (b.tom == Tom.NEUTRO && (b.trancado || runCatching { p.isActivity }.getOrDefault(true))) destravar(f) else f() } }
    private var mandouEm = 0L
    fun responder(chave: String, b: Botao, texto: String) {
        if (!estado.expandida) return // o cartão ainda aceita toque enquanto fecha: o segundo Enviar repetiria a mensagem
        val t = SystemClock.elapsedRealtime(); if (Conversa.repetida(t, mandouEm)) return; mandouEm = t
        val dados = Bundle().apply { putCharSequence(b.resposta!!.resultKey, texto) }
        val n = Intent(); RemoteInput.addResultsToIntent(b.entradas.toTypedArray(), n, dados)
        val envia = { runCatching { b.intent!!.send(this, 0, n, null, null, null, opcoes()) }.isSuccess.also { if (it) estado.rascunhos.remove(chave)
            else mandouEm = 0L; if (!it) android.widget.Toast.makeText(this, tr("Não deu para enviar. O texto continua no cartão.", "Couldn't send. The text is still in the card."), android.widget.Toast.LENGTH_LONG).show() } }
        if (trancado()) { recolher(); destravar { envia() } } else if (envia()) recolher()
    }
    private fun opcoes(): Bundle = ActivityOptions.makeBasic().apply {
        if (Build.VERSION.SDK_INT >= 34) @Suppress("DEPRECATION") setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
    }.toBundle()
    private fun enviar(p: PendingIntent) = runCatching { p.send(this, 0, null, null, null, null, opcoes()) }.isSuccess.also { ok ->
        // Quem abre é o outro app, e aí o Android deixa a cortina na frente. Só quando abre tela: pausar a música não mexe nela.
        if (ok && runCatching { p.isActivity }.getOrDefault(false)) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
    }
    fun destravar(f: () -> Unit) {
        if (!trancado()) { f(); return }
        UnlockActivity.depois = f
        runCatching { startActivity(Intent(this, UnlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun bateria() = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    private var estavaTrancado = false
    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, n: Intent) {
            val p = Ajustes.atual
            when (n.action) {
                Intent.ACTION_SCREEN_ON -> { travar(trancado()); estavaTrancado = estado.bloqueado; medir(); tela(true) }
                Intent.ACTION_SCREEN_OFF -> { soltouEm = 0L; tela(false); travar(true) }
                Intent.ACTION_USER_PRESENT -> {
                    val estava = estavaTrancado || estado.bloqueado; estavaTrancado = false; soltouEm = SystemClock.elapsedRealtime(); travar(false); conferirCheia(); if (aoVivo) remedir() else barraMudou()
                    if (estava && p.desbloqueio && Central.aviso.value == null) Central.avisar(Item("s:cadeado", Tipo.DESBLOQUEIO), 1)
                }
                AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED, Intent.ACTION_AIRPLANE_MODE_CHANGED -> barraMudou()
                // Ao ligar o carregador a barra troca os ícones por uma ficha por uns segundos.
                Intent.ACTION_POWER_CONNECTED -> { segurar(4_300); barraMudou(); Sistema.ligouNaTomada() }
                Intent.ACTION_BATTERY_LOW -> if (p.bateriaFraca) Central.avisar(Item("s:fraca", Tipo.FRACA, tr("Bateria fraca", "Low battery"), valor = bateria(), cor = 0xFFFF453A.toInt()), 4)
                AudioManager.RINGER_MODE_CHANGED_ACTION -> { val m = audio.ringerMode; if (m != modoSom) barraMudou()
                    if (pronto && m != modoSom && p.somModo) Central.avisar(Item("s:som", Tipo.SOM, when (m) { 0 -> tr("Mudo", "Mute"); 1 -> tr("Vibrar", "Vibrate"); else -> tr("Som", "Sound") }, valor = m, cor = if (m == 2) -1 else 0xFFFF9F0A.toInt()), 2)
                    modoSom = m }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> estado.economia = getSystemService(PowerManager::class.java).isPowerSaveMode
            }
        }
    }
    private val conexoes by lazy { Conexoes(this) }
    private val fones = object : AudioDeviceCallback() {
        private val tipos = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
        override fun onAudioDevicesAdded(l: Array<AudioDeviceInfo>) {
            if (pronto) barraMudou()
            if (!pronto || !Ajustes.atual.fones && !Ajustes.atual.aparelhos) return
            l.firstOrNull { it.isSink && it.type in tipos }?.let { d ->
                val bt = d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || d.type in setOf(AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER)
                val nome = d.productName?.toString()?.takeIf { it.isNotBlank() && it != Build.MODEL } ?: tr("Fone", "Headphones")
                if (bt) conexoes.som(nome, d.address) else if (Ajustes.atual.fones) Central.avisar(Item("s:fone", Tipo.FONE, nome, tr("Conectado", "Connected")), 3)
            }
        }
        override fun onAudioDevicesRemoved(l: Array<AudioDeviceInfo>) { if (pronto) barraMudou() }
    }
    /** Microfone ou câmera em uso: o sistema troca os ícones da direita por uma ficha de privacidade por uns 4 s. Aqui só se sabe que começou, nunca quem. */
    private val usoCamera = object : CameraManager.AvailabilityCallback() { override fun onCameraUnavailable(id: String) { if (pronto) { segurar(4_300); barraMudou() } } }
    private val usoMicrofone = object : AudioManager.AudioRecordingCallback() { override fun onRecordingConfigChanged(l: MutableList<AudioRecordingConfiguration>?) { if (pronto) { segurar(4_300); barraMudou() } } }
    private val tocha = object : CameraManager.TorchCallback() {
        override fun onTorchModeUnavailable(id: String) { if (id == camera) { estado.lanterna = false; Central.tirar("lanterna") } } // a câmera tomou o flash
        override fun onTorchModeChanged(id: String, on: Boolean) {
            if (id != camera) return
            estado.lanterna = on
            if (on && Ajustes.atual.lanterna) Central.por(Item("lanterna", Tipo.LANTERNA, tr("Lanterna", "Flashlight"), tr("Ligada", "On"), cor = 0xFFFFD60A.toInt())) else Central.tirar("lanterna")
        }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) janelaMudou(e) else if (e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) barraAvisou(e)
    }
    override fun onInterrupt() {}
    /** Diagnóstico: adb shell dumpsys activity service com.khauan.ilha/.IslandService. Só estados, nenhum conteúdo de mensagem. */
    override fun dump(fd: java.io.FileDescriptor?, w: java.io.PrintWriter, a: Array<out String>?) { if (montado) with(estado) {
        w.println("ilha vida=${reg.currentState} janela=${lp.width}x${lp.height} expandida=$expandida bloqueado=$bloqueado deitado=$deitado cheia=$cheia appOculto=$appOculto economia=$economia camera=$cameraX,$cameraY tela=$telaLargura barra=$barraEsq..$barraDir")
        w.println("ilha vivo=$aoVivo surda=$surda medindo=${medindo?.isActive} viu=$barraVista trava=$travaVista")
        w.println("ilha barra ${Barra.Medidas.resumo()}"); w.println("ilha tela cheia=$cheia duvida=${sumico.espera}ms ronda=${ronda / 1000}s")
        w.println("ilha itens=${Central.continuos.value.values.map { it.tipo }} aviso=${Central.aviso.value?.tipo} ouvinte=${NotifService.ativo != null}"); w.println("ilha fotos trouxe=${Fotos.trouxe} abriu=${Fotos.abriu}")
    } }
    override fun onDestroy() {
        if (montado) {
            runCatching { unregisterReceiver(receptor) }; audio.unregisterAudioDeviceCallback(fones); conexoes.desligar(); runCatching { cameras.unregisterTorchCallback(tocha) }; runCatching { cameras.unregisterAvailabilityCallback(usoCamera) }; runCatching { audio.unregisterAudioRecordingCallback(usoMicrofone) }
            reg.currentState = Lifecycle.State.DESTROYED; runCatching { wm.removeViewImmediate(raiz) }
        }
        Central.esquecerFila(); recolher(); Central.fecharAviso(); h.removeCallbacksAndMessages(null); escopo.cancel(); Sistema.desligar(this); if (ativo === this) ativo = null; IslandTile.atualizar(this); super.onDestroy()
    }
}
/** Uma notificação da barra, só com o que decide a limpeza. */
class Posta(val chave: String, val grupo: String, val resumo: Boolean, val limpavel: Boolean)
/** O que cancelar para limpar [chave]: ela e o resumo do grupo, se ele ficaria sozinho na barra. */
fun aLimpar(chave: String, vivas: List<Posta>): List<String> {
    val eu = vivas.firstOrNull { it.chave == chave && it.limpavel } ?: return emptyList()
    val resto = vivas.filter { it.grupo == eu.grupo && it.chave != chave }.singleOrNull()?.takeIf { it.resumo && it.limpavel }
    return listOfNotNull(chave, resto?.chave)
}
private const val RONDA = 20_000L
/** Mudanças de janela que podem esconder ou mostrar a barra; camada, título e parentesco são ruído. */
private const val UTEIS = AccessibilityEvent.WINDOWS_CHANGE_ADDED or AccessibilityEvent.WINDOWS_CHANGE_REMOVED or AccessibilityEvent.WINDOWS_CHANGE_ACTIVE or AccessibilityEvent.WINDOWS_CHANGE_FOCUSED or AccessibilityEvent.WINDOWS_CHANGE_PIP
private const val TUDO = AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_DEPTH_FIRST or AccessibilityNodeInfo.FLAG_PREFETCH_UNINTERRUPTIBLE
private const val BASE = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

/** Pede a senha ou a digital quando algo é aberto com o celular bloqueado, e só então abre. */
class UnlockActivity : Activity() {
    companion object { var depois: (() -> Unit)? = null }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val f = depois; depois = null
        val km = getSystemService(KeyguardManager::class.java)
        if (f == null || !km.isKeyguardLocked) { f?.invoke(); finish(); return }
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { f(); finish() }
            override fun onDismissCancelled() = finish()
            override fun onDismissError() { if (!km.isKeyguardLocked) f() ; finish() }
        })
    }
}

/** Botão do painel rápido: esconde e mostra a ilha ou, com a permissão que só o computador dá, desliga o serviço inteiro e religa. Segurar abre os ajustes. */
class IslandTile : TileService() {
    companion object {
        fun atualizar(c: Context) = runCatching { requestListeningState(c, ComponentName(c, IslandTile::class.java)) }
        fun podeReligar(c: Context) = c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        fun religar(c: Context): Boolean {
            if (!podeReligar(c)) return false
            val k = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES; val eu = ComponentName(c, IslandService::class.java).flattenToString()
            val atuais = Settings.Secure.getString(c.contentResolver, k).orEmpty().split(":").filter { it.isNotBlank() }
            val outros = atuais.filter { ComponentName.unflattenFromString(it) != ComponentName(c, IslandService::class.java) }
            fun por(l: List<String>) = runCatching { Settings.Secure.putString(c.contentResolver, k, l.joinToString(":")) }.getOrDefault(false)
            if (outros.size == atuais.size) return por(outros + eu)
            // Consta como ligada, mas o sistema desistiu dela: gravar o mesmo valor não faria nada, então sai da lista e volta.
            por(outros); Handler(Looper.getMainLooper()).postDelayed({ por(outros + eu) }, 800); return true
        }
        fun acessibilidade() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    override fun onStartListening() { pintar(IslandService.ativo != null, Ajustes.atual.ligada) }
    private fun pintar(viva: Boolean, ligada: Boolean) { qsTile?.run { state = if (viva && ligada) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        subtitle = if (!viva) tr("Desligada", "Off") else if (ligada) tr("Ligada", "On") else tr("Escondida", "Hidden"); updateTile() } }
    override fun onClick() = if (isLocked) unlockAndRun(::alternar) else alternar()
    private fun alternar() {
        val s = IslandService.ativo; fun por(v: Boolean) { Ajustes.mudar { it.copy(ligada = v) }; Ajustes.gravarJa() }
        when (toqueNoBloco(s != null, Ajustes.atual.ligada, podeReligar(this))) {
            Bloco.MOSTRAR -> { por(true); pintar(true, true) }
            Bloco.ESCONDER -> { por(false); pintar(true, false) }
            Bloco.DESLIGAR -> { s?.disableSelf(); pintar(false, true) }
            Bloco.RELIGAR -> if (religar(this)) { por(true); pintar(true, true) } else liberar()
            Bloco.LIBERAR -> liberar()
        }
    }
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun liberar() {
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 3, acessibilidade(), PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(acessibilidade())
    }
}
