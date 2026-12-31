package com.khauan.ilha

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Uma linha de trabalho fora da principal, em ordem de chegada, que morre sozinha depois de 10 s sem nada para fazer. */
fun linhaUnica() = ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS, LinkedBlockingQueue()).apply { allowCoreThreadTimeOut(true) }

/** O que a faixa diz de si, sem a capa: os dados inteiros do player prenderiam megabytes enquanto a música tocasse. */
data class Ficha(val id: String = "", val titulo: String = "", val artista: String = "", val album: String = "", val duracao: Long = 0)

/** O último salto pedido ao player. */
data class Pulo(val faixa: String, val para: Long, val em: Long)

/** Regras da mídia sem nada do sistema, para poderem ser testadas. */
object Faixas {
    /** O mesmo que PlaybackState.isActive: trocar de faixa, carregar e conectar não é pausar. */
    fun toca(e: Int?) = e in setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS, PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM)
    /** Só nestes a posição corre; carregando ela espera. */
    fun anda(e: Int?) = e == PlaybackState.STATE_PLAYING || e == PlaybackState.STATE_FAST_FORWARDING || e == PlaybackState.STATE_REWINDING
    /** O relógio da barra. Tocando com velocidade zero o som está parado, e a barra também, como no painel do Android. Posição negativa é "não sei": segue de onde estava. */
    fun relogio(posicao: Long, em: Long, vel: Float, estado: Int?, antes: Musica, agora: Long): Musica { val corre = anda(estado) && vel != 0f
        return if (posicao >= 0) Musica(posicao, 0, em, vel, corre) else if (antes.tocando == corre && antes.vel == vel) antes
            else Musica(antes.agora(agora), 0, if (antes.em > 0) agora else 0, vel, corre) }
    /** Para onde um toque em 10 segundos leva. Dois toques seguidos somam, mesmo antes de o player responder ao primeiro; se a [faixa] já é outra, conta do lugar dela. */
    fun pular(antes: Pulo?, faixa: String, posicao: Long, duracao: Long, ms: Long, agora: Long): Pulo {
        val para = ((antes?.takeIf { it.faixa == faixa && agora - it.em < 1200 }?.para ?: posicao) + ms).coerceAtLeast(0)
        return Pulo(faixa, if (duracao > 0) para.coerceAtMost(duracao) else para, agora) }
    /** O player encerrou, em vez de pausar: não há o que retomar dali. */
    fun fechou(e: Int?) = e == null || e == PlaybackState.STATE_NONE || e == PlaybackState.STATE_STOPPED
    /** Identidade da faixa. Título que muda no meio da mesma música, como em player que põe a letra nele, não é faixa nova. */
    fun faixa(antes: Ficha?, chave: String, agora: Ficha, posicao: Long): String {
        val nova = agora.id.ifEmpty { "${agora.titulo}|${agora.artista}|${agora.album}" }
        if (antes == null || chave.isEmpty()) return nova
        fun outro(a: String, b: String) = a.isNotEmpty() && b.isNotEmpty() && a != b // o que ainda não veio não conta como mudança
        val outra = antes.duracao > 0 && agora.duracao > 0 && kotlin.math.abs(antes.duracao - agora.duracao) > 1500 && (antes.titulo != agora.titulo || posicao <= 3000)
        if (outro(antes.id, agora.id) || outro(antes.artista, agora.artista) || outro(antes.album, agora.album) || outra)
            return if (nova == chave) "$nova|${agora.titulo}|${agora.duracao}" else nova // player que repete o número em todas as faixas
        if (antes.titulo == agora.titulo) return chave
        return if (agora.id.isNotEmpty() && agora.id == antes.id || agora.duracao > 0 && antes.duracao > 0 && posicao > 3000) chave else nova
    }
}

/** Quanto falta para cada música pausada sair da ilha. Durante uma ligação nada corre, e depois dela o prazo recomeça inteiro. */
class Pausas {
    private val prazo = LinkedHashMap<String, Long>(); private var ligacao = false
    val vazia get() = prazo.isEmpty()
    /** Avisos repetidos não esticam; quem estava em pausa e encerrou sai antes. */
    fun parou(ch: String, agora: Long, dura: Long) { prazo[ch] = minOf(prazo[ch] ?: Long.MAX_VALUE, agora + dura) }
    fun sai(ch: String) { prazo.remove(ch) }
    fun recomecar(agora: Long, dura: Long) { prazo.keys.toList().forEach { prazo[it] = agora + dura } }
    fun ligacao(sim: Boolean, agora: Long, dura: Long) { if (ligacao && !sim) recomecar(agora, dura); ligacao = sim }
    /** [mao]: a que a pessoa está usando não some. */
    fun vencidas(agora: Long, mao: String?) = if (ligacao) emptyList() else prazo.filter { it.value <= agora && it.key != mao }.keys.toList()
    /** Em quanto tempo olhar de novo; nulo quando não há o que esperar. */
    fun falta(agora: Long): Long? = if (ligacao) null else prazo.values.minOrNull()?.let { if (it <= agora) 5000 else it - agora }
}

/** Acompanha a música pelos avisos do próprio player; a posição é calculada, nunca consultada. Tudo na linha principal, menos ler e preparar a capa. */
class Midia(private val c: Context) {
    private val m = c.getSystemService(MediaSessionManager::class.java); private val audio = c.getSystemService(AudioManager::class.java)
    private val comp = ComponentName(c, NotifService::class.java)
    private val h = Handler(Looper.getMainLooper()); private val fundo = linhaUnica(); private val escopo = MainScope()
    private var ligada = false; private var pendente = false
    private var lista = listOf<Sessao>()
    private val pausas = Pausas(); private val saindo = HashMap<String, Runnable>()
    /** O toque muda o botão na hora; se o player não obedecer, volta ao que era. */
    private class Palpite(val quer: Boolean, val posicao: Long, val desfaz: Runnable)
    private val palpites = HashMap<String, Palpite>()
    private fun agora() = SystemClock.elapsedRealtime(); private fun dura() = Ajustes.atual.pausaSome * 1000L

    /** O que já pode aparecer: título, capa e cor sempre da mesma faixa. */
    private class Pronto(val ficha: Ficha, val faixa: String, val foto: Bitmap?, val cor: Int, val propria: Boolean)
    /** Uma sessão do player, mantida enquanto ela existir. */
    private inner class Sessao(val k: MediaController) : MediaController.Callback() {
        val chave = chave(k.packageName)
        var lida = false; private var chegou = false
        var ficha: Ficha? = null; var faixa = ""; var bruto: MediaMetadata? = null // só até a capa ser preparada
        var estado: PlaybackState? = null; var toca = false; var desde = 0L
        var relogio = Musica()
        /** Parado carregando há mais de um instante: segue "tocando", mas sem fingir que há som. */
        var espera = false; private val demora = Runnable { espera = true; mudou(this) }
        /** Lugares que o player quer vazios em vez de cedidos: 1 é o da anterior, 2 o da próxima. Nulo até ser lido. */
        var guarda: Int? = null
        var info: MediaController.PlaybackInfo? = null; var abrir: PendingIntent? = null
        var pronto: Pronto? = null; var daBarra: Pair<String, Icon>? = null; var capaDe = ""
        /** Player que nunca disse o nome da faixa: vale o título da notificação dele, como no painel do Android. */
        var letreiro = ""; var teve = false; private set
        @Volatile var pedido = 0; var preparado = -1
        val remota get() = info?.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE

        fun ligar() {
            runCatching { k.registerCallback(this, h) } // escuta antes de ler: nada se perde entre os dois
            lerEstado(runCatching { k.playbackState }.getOrNull()); toca = Faixas.toca(estado?.state); if (toca) desde = agora()
            fundo.execute {
                val d = runCatching { k.metadata }.getOrNull(); val a = runCatching { k.sessionActivity }.getOrNull(); val i = runCatching { k.playbackInfo }.getOrNull(); val g = guardas(runCatching { k.extras }.getOrNull())
                h.post { if (vale(this)) { lida = true; abrir = a; if (guarda == null) guarda = g; if (info == null) info = i; if (!chegou) receber(d); escolher() } }
            }
        }
        fun desligar() { h.removeCallbacks(pausa); h.removeCallbacks(demora); runCatching { k.unregisterCallback(this) } }
        fun receber(d: MediaMetadata?) {
            chegou = true; val f = d?.let { runCatching { fichar(it) }.getOrNull() }?.also { teve = true } ?: letreiro.takeIf { !teve && it.isNotEmpty() }?.let { Ficha(titulo = it) }
            if (f != null) { val era = faixa; faixa = Faixas.faixa(ficha ?: pronto?.ficha, faixa, f, posicao()); pedido++; if (era != faixa && (estado?.position ?: 0) < 0) relogio = relogio.copy(posicao = 0, em = agora()) }
            ficha = f; bruto = d.takeIf { f != null }
        }
        fun posicao() = relogio.copy(duracao = ficha?.duracao ?: 0).agora(agora())
        private fun lerEstado(e: PlaybackState?) {
            estado = e; relogio = Faixas.relogio(e?.position ?: 0, e?.lastPositionUpdateTime ?: 0, e?.playbackSpeed ?: 1f, e?.state, relogio, agora())
            if (!Faixas.toca(e?.state) || Faixas.anda(e?.state)) { espera = false; h.removeCallbacks(demora) } else if (!espera && !h.hasCallbacks(demora)) h.postDelayed(demora, 800)
        }
        val pausa = Runnable { toca = false; mudou(this) }
        override fun onPlaybackStateChanged(e: PlaybackState?) {
            lerEstado(e); val vai = Faixas.toca(e?.state); val p = palpites[chave]?.takeIf { Central.controles[chave] === k }
            if (p != null && p.quer == vai) largar(chave)
            h.removeCallbacks(pausa)
            if (vai) { if (!toca) { toca = true; desde = agora() }; mudou(this) }
            else if (toca && p?.quer != false && IslandService.ativo?.telaLigada != false) h.postDelayed(pausa, 180) // pausa de passagem, entre uma faixa e outra, não aparece
            else { toca = false; mudou(this) }
        }
        override fun onMetadataChanged(d: MediaMetadata?) { receber(d); mudou(this) }
        override fun onAudioInfoChanged(i: MediaController.PlaybackInfo) { val era = remota; info = i; mudou(this); if (era != remota && Som.aberto == chave) Som.lerSaida() }
        override fun onExtrasChanged(b: android.os.Bundle?) { val g = guardas(b); if (g != guarda) { guarda = g; mudou(this) } }
        override fun onSessionDestroyed() { h.removeCallbacks(pausa); lerEstado(null); lida = true; chegou = true; ficha = null; bruto = null; toca = false
            if (porNotif.values.removeAll { it.sessionToken == k.sessionToken }) juntar() else escolher() }
    }
    private fun guardas(b: android.os.Bundle?) = runCatching { listOf("PREVIOUS", "NEXT").foldIndexed(0) { k, r, x -> if (b?.getBoolean("android.media.playback.ALWAYS_RESERVE_SPACE_FOR.ACTION_SKIP_TO_$x") == true) r or (1 shl k) else r } }.getOrDefault(0)
    private fun vale(s: Sessao) = ligada && s in lista
    private fun fichar(d: MediaMetadata): Ficha? {
        fun t(k: String) = d.getString(k)?.trim()?.take(300).orEmpty() // o texto vem de outro app e pode ser enorme
        val titulo = t(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).ifEmpty { t(MediaMetadata.METADATA_KEY_TITLE) }; if (titulo.isEmpty()) return null
        return Ficha(t(MediaMetadata.METADATA_KEY_MEDIA_ID), titulo, t(MediaMetadata.METADATA_KEY_ARTIST).ifEmpty { t(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) }, t(MediaMetadata.METADATA_KEY_ALBUM), d.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0))
    }

    private val ouvinte = MediaSessionManager.OnActiveSessionsChangedListener { doSistema = it.orEmpty(); juntar() }
    companion object { fun chave(pacote: String) = "musica:$pacote"; private val TENTA = longArrayOf(750, 2500, 8000) }
    /** O que o Android lista, e o que só a notificação conta: player que desativa a sessão ao pausar sai da lista, mas continua no painel do Android. */
    private var doSistema = emptyList<MediaController>(); private val porNotif = LinkedHashMap<String, MediaController>()
    private fun juntar() = trocar(doSistema + porNotif.values)
    fun saiuDaBarra(chave: String) { if (porNotif.remove(chave) != null) juntar() }
    fun soNaBarra(chaves: Set<String>) { if (porNotif.keys.retainAll(chaves)) juntar() }
    /** Se o sistema falhar aqui, a música só voltaria com o leitor: tenta de novo três vezes e para. */
    private fun escutar(vez: Int) { if (!ligada) return
        runCatching { m.addOnActiveSessionsChangedListener(ouvinte, comp, h); m.getActiveSessions(comp) }.onSuccess { doSistema = it; runCatching(::juntar) }
            .onFailure { runCatching { m.removeOnActiveSessionsChangedListener(ouvinte) }; if (vez < TENTA.size) h.postDelayed({ escutar(vez + 1) }, TENTA[vez]) } }

    fun ligar() {
        ligada = true; escutar(0)
        escopo.launch { Central.continuos.map { it.values.any { i -> i.tipo == Tipo.CHAMADA } }.distinctUntilChanged().collect { pausas.ligacao(it, agora(), dura()); armar() } }
    }
    fun desligar() {
        ligada = false; escopo.cancel(); runCatching { m.removeOnActiveSessionsChangedListener(ouvinte) }
        lista.forEach { it.desligar() }; lista = emptyList(); h.removeCallbacksAndMessages(null); palpites.clear(); saindo.clear(); doSistema = emptyList(); porNotif.clear()
        minhas.filter { (ch, k) -> Central.controles[ch] === k }.keys.toList().forEach(::esquecer); fundo.shutdown() // um leitor novo pode já ter assumido as outras
    }
    /** O Android manda a lista inteira a cada mudança: só o que é novo é lido, o resto continua como está. */
    private fun trocar(novos: List<MediaController>) {
        if (!ligada) return
        val velhas = lista.associateBy { it.k.sessionToken }; val chegaram = ArrayList<Sessao>()
        lista = novos.distinctBy { it.sessionToken }.map { k -> velhas[k.sessionToken] ?: Sessao(k).also { chegaram += it } }
        velhas.values.filter { it !in lista }.forEach { it.desligar() }; chegaram.asReversed().forEach { it.ligar() }
        escolher()
    }
    /** As que esta mídia pôs na ilha, e com que controle. */
    private val minhas = HashMap<String, MediaController>()
    private fun naIlha() = (Central.controles.keys + Central.continuos.value.keys.filter { it.startsWith("musica:") }).toSet()

    fun escolher() {
        if (!ligada) return
        val p = Ajustes.atual
        // Um por app: se o app abrir duas sessões, vale a que está tocando, e entre duas tocando a mais recente.
        // Sessão sem nome, como a de um vídeo curto, não tem o que mostrar: só conta a que já está na ilha e perdeu o nome entre duas faixas.
        val atuais = if (!p.musica) emptyList() else lista.filter { it.k.packageName !in p.semAviso && (!it.lida || it.ficha != null || Central.controles[it.chave] === it.k) }.sortedWith(compareByDescending<Sessao> { it.toca && (!it.lida || it.ficha != null) }.thenByDescending { it.toca }.thenByDescending { it.ficha != null }.thenByDescending { it.desde }).distinctBy { it.chave }
        val vivos = atuais.filter { s -> runCatching { mostrar(s) }.getOrDefault(false) }.mapTo(HashSet()) { it.chave }
        vivos.forEach { saindo.remove(it)?.let(h::removeCallbacks) }
        naIlha().filter { it !in vivos }.forEach { ch ->
            if (!p.musica || ch.removePrefix("musica:") in p.semAviso) esquecer(ch)
            // Tocava e a sessão caiu: alguns players fecham uma e abrem outra entre as faixas.
            else if (ch !in saindo) { if (Central.continuos.value[ch]?.tocando == true) Runnable { esquecer(ch) }.let { saindo[ch] = it; h.postDelayed(it, 700) } else esquecer(ch) }
        }
        lista.forEach { it.bruto = null } // quem ia aparecer já o levou: capa inteira de player parado não fica na memória
        armar()
    }
    /** Tocando com a tela apagada ninguém vê: guarda e mostra ao acender. Pausa e fim seguem na hora. */
    private fun mudou(s: Sessao) { if (IslandService.ativo?.telaLigada != true && s.toca && pausas.vazia) pendente = true else { pendente = false; escolher() } }
    fun soltar() { if (pendente) { pendente = false; escolher() } }

    // ---- prazo da pausa ----
    private val prazo = Runnable { vencer() }
    private fun armar() { h.removeCallbacks(prazo); if (ligada) pausas.falta(agora())?.let { h.postDelayed(prazo, it) } }
    /** O tempo da pausa não corre com o celular dormindo: ao acender, o que já venceu sai antes de aparecer. */
    fun vencer() {
        // Ligação de app que não chega como notificação de chamada: o modo do áudio conta.
        if (!pausas.vazia && runCatching { audio.mode }.getOrDefault(AudioManager.MODE_NORMAL) in setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION)) pausas.recomecar(agora(), dura())
        pausas.vencidas(agora(), Central.aberta).forEach(::esquecer); armar()
    }
    private fun esquecer(ch: String) { pausas.sai(ch); saindo.remove(ch)?.let(h::removeCallbacks); largar(ch); minhas.remove(ch); Central.controles.remove(ch); Central.musicas.value -= ch; Central.tirar(ch) }

    // ---- capa ----
    /** Capa e cor ficam prontas fora da linha principal, e a faixa nova entra de uma vez: título, capa e cor no mesmo quadro. */
    private fun preparar(s: Sessao, f: Ficha) {
        val n = s.pedido; s.preparado = n
        val d = s.bruto; val antes = s.pronto; val fx = s.faixa; val barra = s.daBarra?.takeIf { it.first == f.titulo }?.second; val pacote = s.k.packageName
        fundo.execute {
            if (s.pedido != n) return@execute // já veio outra faixa
            val dados = d ?: runCatching { s.k.metadata?.takeIf { fichar(it) == f } }.getOrNull() // só se ainda for a mesma faixa
            val nova = runCatching { dados?.let(::capa) }.getOrNull() ?: runCatching { barra?.loadDrawable(c)?.let { Imagem.de(it, 256) } }.getOrNull()
            // A mesma imagem chega em objetos diferentes: ficar com o antigo evita redesenhar.
            val foto = nova?.let { x -> antes?.foto?.takeIf { antes.propria && runCatching { it.sameAs(x) }.getOrDefault(false) } ?: x }
            val icone = Imagem.app(c, pacote); Imagem.nome(c, pacote); val abrir = runCatching { s.k.sessionActivity }.getOrNull()
            val cor = runCatching { if (foto != null && foto === antes?.foto) antes.cor else Imagem.cor(foto ?: icone) }.getOrDefault(-1)
            h.post {
                if (!vale(s) || s.pedido != n) return@post
                s.abrir = abrir ?: s.abrir; val seca = Pronto(f, fx, icone, cor, false)
                s.pronto = when {
                    foto != null -> { s.daBarra = null; s.capaDe = f.titulo; Pronto(f, fx, foto, cor, true) }
                    antes?.propria != true -> seca
                    antes.faixa == fx -> Pronto(f, fx, antes.foto, antes.cor, true)
                    // Faixa nova e a capa ainda vem: espera um pouco pelas duas juntas, em vez de piscar o ícone do app.
                    else -> { h.postDelayed({ if (vale(s) && s.pedido == n) { s.pronto = seca; escolher() } }, 400); return@post }
                }
                escolher()
            }
        }
    }
    private fun capa(d: MediaMetadata) = Imagem.reduzir(d.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: d.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: d.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON))
    /** Player que só põe a capa na notificação. Vale pelo título: a notificação pode chegar antes ou depois da faixa. */
    fun daBarra(chave: String, t: MediaSession.Token?, titulo: String, i: Icon?) {
        if (t == null) saiuDaBarra(chave)
        else if (porNotif[chave]?.sessionToken != t) { val era = porNotif.remove(chave); val ja = lista.firstOrNull { it.k.sessionToken == t }?.k
            (ja ?: MediaController(c, t).takeIf { it.packageName != null })?.let { porNotif[chave] = it }; if (era != null || ja == null) juntar() }
        lista.firstOrNull { it.k.sessionToken == t && !it.teve }?.let { s -> s.letreiro = Leitura.semTempo(titulo.take(300)); if (s.lida && s.letreiro.isNotEmpty() && s.ficha?.titulo != s.letreiro) { s.receber(null); mudou(s) } }
        if (i == null || i.type != Icon.TYPE_BITMAP && i.type != Icon.TYPE_ADAPTIVE_BITMAP && i.type != Icon.TYPE_DATA) return // imagem em endereço de outro app poderia prender a fila
        val s = lista.firstOrNull { it.k.sessionToken == t } ?: return; val nome = titulo.take(300)
        if (s.pronto?.propria == true && s.capaDe == nome) return
        s.daBarra = nome to i; if (s.lida && s.ficha?.titulo == nome) { s.pedido++; mudou(s) }
    }

    /** Atualiza a música de um app; devolve falso quando ela não tem o que mostrar. */
    private fun mostrar(s: Sessao): Boolean {
        val ch = s.chave; val visivel = ch in Central.continuos.value; val palpite = palpites[ch]; val toca = palpite?.quer ?: s.toca
        if (!s.lida) return visivel
        val f = s.ficha ?: return toca && visivel // entre uma faixa e outra alguns players ficam sem nome por um instante
        if (!toca && !visivel) return false // pausada só fica na ilha se já estava nela
        if (s.preparado != s.pedido) preparar(s, f)
        val pr = s.pronto?.takeIf { visivel || it.faixa == s.faixa && it.ficha.titulo == f.titulo } ?: return visivel; val e = s.estado; val acoes = e?.actions ?: 0
        Central.controles[ch] = s.k; minhas[ch] = s.k
        val marca = runCatching { e?.customActions?.filterNotNull()?.joinToString { "${it.action}|${it.name}|${it.icon}" } }.getOrNull().orEmpty()
        val mu = Musica(if (palpite?.quer == false) palpite.posicao else s.relogio.posicao, pr.ficha.duracao, s.relogio.em, s.relogio.vel, toca && s.relogio.tocando,
            acoes and PlaybackState.ACTION_SEEK_TO != 0L, acoes, marca, volumeDe(s), s.guarda ?: 0)
        val era = Central.musicas.value[ch]; if (era != mu) Central.musicas.value += ch to mu
        if (Som.aberto == ch && era?.marca != marca) lerAcoes(ch)
        if (toca) pausas.sai(ch) else pausas.parou(ch, agora(), if (Faixas.fechou(e?.state)) minOf(5000L, dura()) else dura())
        val pacote = s.k.packageName
        val item = Item(ch, Tipo.MUSICA, pr.ficha.titulo, pr.ficha.artista, pacote, Imagem.nome(c, pacote), Imagem.app(c, pacote), pr.foto, pr.cor, tocando = toca, abrir = s.abrir, vez = s.desde, faixa = pr.faixa, espera = toca && s.espera)
        if (Central.continuos.value[ch] != item) Central.por(item)
        return true
    }

    // ---- o que o cartão pede ----
    private fun dona(ch: String) = Central.controles[ch]?.let { k -> lista.firstOrNull { it.k === k } }
    private fun largar(ch: String) { palpites.remove(ch)?.let { h.removeCallbacks(it.desfaz) } }
    fun alternar(ch: String) {
        val s = dona(ch) ?: return; val quer = !(palpites[ch]?.quer ?: s.toca); val onde = palpites[ch]?.takeIf { !it.quer }?.posicao ?: s.posicao(); largar(ch)
        runCatching { s.k.transportControls.run { if (quer) play() else pause() } }.onFailure { return }
        val p = Palpite(quer, onde) { palpites.remove(ch); escolher() }; palpites[ch] = p; h.postDelayed(p.desfaz, 1500); escolher()
    }
    private var pulo: Pulo? = null
    fun pular(ch: String, ms: Long) {
        val s = dona(ch) ?: return; val p = Faixas.pular(pulo, "$ch|${s.faixa}", s.posicao(), s.ficha?.duracao ?: 0, ms, agora())
        pulo = p; runCatching { s.k.transportControls.seekTo(p.para) }
    }
    fun remota(ch: String) = dona(ch)?.remota == true
    fun sinal(ch: String) = Central.controles[ch]?.sessionToken
    /** Ícone de outro app é aberto fora da linha principal, e só com o cartão na tela. */
    fun lerAcoes(ch: String) {
        val s = dona(ch) ?: return; val l = runCatching { s.estado?.customActions?.filterNotNull()?.distinctBy { it.action }?.take(4) }.getOrNull().orEmpty(); val pacote = s.k.packageName
        if (l.isEmpty() && Som.acoes.value[ch].isNullOrEmpty()) return
        fundo.execute {
            val r = l.map { a -> AcaoMidia(a.action, a.name?.toString().orEmpty(), runCatching { Imagem.de(Icon.createWithResource(pacote, a.icon).loadDrawable(c), 72) }.getOrNull()) }
            h.post { if (ligada && Som.aberto == ch) Som.acoes.value += ch to r }
        }
    }
    fun acionar(ch: String, id: String) { val s = dona(ch) ?: return; runCatching { s.estado?.customActions?.firstOrNull { it?.action == id }?.let { s.k.transportControls.sendCustomAction(it, it.extras) } } }

    /** De 0 a 1 quando toca em outro aparelho que deixa mexer no volume; -1 no resto, em que as teclas do celular já resolvem. */
    private fun volumeDe(s: Sessao): Float { val i = s.info ?: return -1f; return if (!s.remota || i.maxVolume <= 0 || i.volumeControl == android.media.VolumeProvider.VOLUME_CONTROL_FIXED) -1f else (i.currentVolume.toFloat() / i.maxVolume).coerceIn(0f, 1f) }
    private var volume: Pair<String, Float>? = null; private var enviouEm = 0L
    private val mandar = Runnable { volume?.let { (ch, v) -> volume = null; enviouEm = agora(); val s = dona(ch) ?: return@let; val i = s.info ?: return@let
        if (volumeDe(s) >= 0) runCatching {
            if (i.volumeControl == android.media.VolumeProvider.VOLUME_CONTROL_ABSOLUTE) s.k.setVolumeTo(Math.round(v.coerceIn(0f, 1f) * i.maxVolume), 0)
            else { val passo = Math.round(v * i.maxVolume).compareTo(i.currentVolume); if (passo != 0) s.k.adjustVolume(passo, 0) } } } }
    /** O dedo manda dezenas de valores por segundo; o aparelho recebe no máximo dez, e sempre o último. */
    fun volume(ch: String, v: Float) { volume = ch to v; if (!h.hasCallbacks(mandar)) h.postDelayed(mandar, (enviouEm + 100 - agora()).coerceIn(0, 100)) }
}
