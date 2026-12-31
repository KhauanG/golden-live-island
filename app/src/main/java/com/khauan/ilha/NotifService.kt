package com.khauan.ilha

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifService : NotificationListenerService() {
    companion object { var ativo: NotifService? = null
        /** Hora da notificação mais nova que o leitor já recebeu neste processo; zero se nenhuma. */
        private var lida = 0L
        /** Última versão mostrada de cada notificação, para não repetir o aviso quando o app só atualiza a mesma. Vale para o processo: o leitor que volta sabe o que o anterior já mostrou. */
        private val vistas = HashMap<String, Vista>()
        /** Apps em que a hora da notificação não acompanha a mensagem: neles ela não decide nada. */
        private val semHora = HashSet<String>()
        /** Grupos em que cada conversa chega com as mensagens dentro: neles o resumo que só conta não diz nada de novo. */
        private val comFalas = HashSet<String>() }
    private val h = Handler(Looper.getMainLooper())
    var midia: Midia? = null; private set
    /** Downloads e rotas podem mudar dezenas de vezes por segundo: aqui viram no máximo uma por segundo. */
    private val ritmo = HashMap<String, Long>(); private val espera = HashMap<String, Runnable>()

    /** Andamento que chegou com a tela apagada: ninguém vê, então só a última versão é lida, ao acender. */
    private val guardadas = HashMap<String, StatusBarNotification>()
    fun soltarGuardadas() { val l = guardadas.values.filterNot(::ninguemVe); l.forEach { guardadas.remove(it.key); tratar(it, null, false) }; vencerVelhas() }
    /** O fim de um pedido dura 5 s na ilha: com a tela apagada ou cheia passaria sem ninguém ver. Chamada, alarme e conversa não esperam a tela cheia acabar. */
    private fun ninguemVe(s: StatusBarNotification): Boolean { val i = IslandService.ativo ?: return true; val n = s.notification
        return !i.telaLigada || i.estado.cheia && n.category !in setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM, Notification.CATEGORY_MESSAGE) && !n.extras.containsKey(Notification.EXTRA_MESSAGES) }
    private val postada = HashMap<String, Long>(); private val nasceu = HashMap<String, Long>()
    /** Há quanto tempo o app não mexe nesta notificação. */
    fun paradaHa(chave: String) = (postada[chave] ?: pedidos[chave]?.em)?.let { System.currentTimeMillis() - it } ?: 0L
    /** Quando cada atividade nasceu, por chave: atualizar não muda a vez dela na pilha. */
    private val vezes = HashMap<String, Long>()
    /** Quando cada notificação abriu o cartão há pouco, para o freio de rajada. */
    private val rajadas = HashMap<String, ArrayDeque<Long>>()
    /** Pedido montado a partir de avisos comuns: um por app, com a última notificação que falou dele e até quando vale. */
    private class Pedido(val ultima: String, val em: Long, val ate: Long)
    private val pedidos = HashMap<String, Pedido>(); private val prazo = Runnable { vencerVelhas() }
    /** Até que hora os avisos de cada app já foram contados: reler um "saiu para entrega" antigo não traz de volta um pedido que acabou. */
    private val contados = HashMap<String, Long>()
    private fun fecharPedido(ch: String) { if (pedidos.remove(ch) == null) return; vezes -= ch; if (Central.continuos.value[ch]?.concluido != true) Central.tirar(ch) }
    private fun vencerVelhas() { val t = System.currentTimeMillis(); Central.continuos.value.values.filter { i -> postada[i.chave]?.let { Regras.velha(i, t - it, t) } == true }.forEach { Central.tirar(it.chave) }
        pedidos.filterValues { it.ate <= t }.keys.toList().forEach(::fecharPedido)
        Central.continuos.value.values.filter { Vivos.venceu(it, t) }.forEach { Central.por(it.copy(base = 0, regressiva = false, dito = false), true) } // a previsão passou: volta o anel
        h.removeCallbacks(prazo); (pedidos.values.map { it.ate } + Central.continuos.value.values.filter { it.dito && it.base > 0 }.map { it.base + Vivos.VENCE }.filter { it > t }).minOrNull()?.let { h.postDelayed(prazo, it - t + 500) } }

    override fun onListenerConnected() {
        Ajustes.iniciar(this); ativo = this
        midia?.desligar(); midia = Midia(this).also { it.ligar() }
        val l = runCatching { activeNotifications }.getOrNull()?.sortedBy { it.postTime }.orEmpty(); val falhou = falhou(l); filhos.clear(); orfaos.clear(); buscadas.clear()
        if (!falhou) { vezes.keys.retainAll(l.map { "n:" + it.key }.toSet()); vistas.keys.retainAll(l.map { it.key }.toSet()) }
        corte = if (Saude.seguro) System.currentTimeMillis() else desde() /* depois de uma queda nada se repete: a própria mensagem pode ter sido a causa */; lida = maxOf(corte, l.lastOrNull()?.postTime ?: 0L); velhas = corte - 60_000
        if (!falhou) Central.continuos.value.values.filter { i -> i.tipo == Tipo.RECADO && l.none { "n:" + it.key == i.chave } }.forEach { Central.tirar(it.chave) }
        l.forEach { anotar(it); tratar(it, null, inicial = true) } // da mais antiga para a mais nova: as etapas de um pedido têm ordem
        // Chegaram com o leitor fora do ar: o celular tocou e a ilha não viu. As fixas já entraram na leitura de cima.
        l.filter { it.postTime > corte && it.notification.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) == 0 }.forEach { tratar(it, null, false) }
        conferir(runCatching { currentRanking }.getOrNull())
    }
    /** O Android não lança erro quando a leitura falha: devolve uma lista vazia. As chaves dizem se a barra está mesmo vazia. */
    private fun falhou(l: List<StatusBarNotification>) = l.isEmpty() && runCatching { currentRanking?.orderedKeys }.getOrNull()?.isNotEmpty() == true

    // Cada aviso do Android traz as chaves de tudo que está na barra: uma que nunca foi entregue é buscada, uma vez só. Sem falta não há consulta nenhuma.
    private val buscadas = HashSet<String>()
    private val buscar = Runnable { val f = Regras.faltam(runCatching { currentRanking?.orderedKeys }.getOrNull(), postada.keys, buscadas).take(10); buscadas += f
        if (f.isNotEmpty()) runCatching { getActiveNotifications(f.toTypedArray()) }.getOrNull().orEmpty().filter { "n:" + it.key !in postada }.sortedBy { it.postTime }.forEach { s ->
            val r = runCatching { currentRanking }.getOrNull()
            if (r == null || s.postTime <= corte) { anotar(s); tratar(s, null, true) } // de antes de a ilha ligar: não é novidade
            else { if (s.packageName != packageName) Chegadas.por("n:" + s.key, s.packageName, Chegadas.ACHADA); onNotificationPosted(s, r) } }
        conferir(runCatching { currentRanking }.getOrNull()) }
    /** A fila normal leva um instante para entregar: só depois dele a chave conta como perdida. */
    private fun conferir(r: RankingMap?) { if (r == null) return; if (buscadas.size > 100) buscadas.clear()
        if (!h.hasCallbacks(buscar) && Regras.faltam(r.orderedKeys, postada.keys, buscadas).isNotEmpty()) h.postDelayed(buscar, 1500) }
    override fun onNotificationRankingUpdate(r: RankingMap?) = conferir(r)
    /** O que foi publicado depois desta hora ainda não passou pela ilha: a releitura não pode dar por visto. */
    private var corte = 0L
    /** Ao religar: conversa cuja última mensagem é anterior a isto foi só reposta pelo app. */
    private var velhas = 0L
    /** Desde quando a ilha não vê notificações: a última recebida, ou o fim do processo anterior se este acabou de nascer. No máximo meia hora. */
    private fun desde(): Long { val t = System.currentTimeMillis(); if (lida > 0) return lida.coerceIn(t - 1_800_000, t)
        if (android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime() > 120_000) return t
        return maxOf(Saude.ultimaParada(this)?.em ?: t, t - 1_800_000) }
    override fun onListenerDisconnected() {
        // Um leitor antigo que o sistema solta depois de ligar o novo só arruma o que é dele: não apaga o que o novo já trouxe.
        if (ativo != null && ativo !== this) { midia?.desligar(); midia = null; h.removeCallbacksAndMessages(null); return }
        ativo = null; midia?.desligar(); midia = null; h.removeCallbacksAndMessages(null); espera.clear(); guardadas.clear(); aoVivo.clear(); saiu.clear(); postada.clear(); nasceu.clear(); ritmo.clear(); filhos.clear(); orfaos.clear(); buscadas.clear(); rajadas.clear(); letrasDe.clear(); resumos.clear(); esperas.clear(); tocou = null; dupla = null; pedidos.keys.toList().forEach(::fecharPedido); IslandService.ativo?.vivas(false)
        Central.continuos.value.values.filter { it.chave.startsWith("n:") && it.tipo != Tipo.RECADO }.forEach { Central.tirar(it.chave) }
        // O leitor costuma voltar em instantes: a última mensagem só sai da pílula se ele não voltar. Ao voltar, a que foi lida sai.
        h.postDelayed({ if (ativo == null) Central.continuos.value.values.filter { it.tipo == Tipo.RECADO }.forEach { Central.tirar(it.chave) } }, 15_000)
        IslandService.ativo?.leitorCaiu() // o sistema às vezes solta o leitor sozinho
    }
    override fun onInterruptionFilterChanged(f: Int) = Sistema.filtro(f)
    fun reavaliar() { h.post {
        val l = runCatching { activeNotifications }.getOrNull()?.sortedBy { it.postTime } ?: return@post; if (falhou(l)) return@post; corte = System.currentTimeMillis() - 60_000; velhas = 0L
        l.forEach { tratar(it, null, true) }; val vivas = l.map { "n:" + it.key }.toSet(); val p = Ajustes.atual
        Central.continuos.value.values.filter { it.chave.startsWith("n:") && (it.chave !in vivas || it.tipo == Tipo.RECADO && !(p.notificacoes && p.guardar)) }.forEach { Central.tirar(it.chave) }
        pedidos.filter { (ch, d) -> "n:" + d.ultima !in vivas || !p.juntarPedidos || !p.progresso || ch.removePrefix("p:") in p.semAviso }.keys.toList().forEach(::fecharPedido)
        vencerVelhas(); midia?.soNaBarra(l.mapTo(HashSet()) { it.key }); midia?.escolher()
    } }
    override fun onNotificationPosted(s: StatusBarNotification, r: RankingMap) {
        anotar(s); conferir(r); lida = maxOf(lida, s.postTime); val k = s.key; val agora = android.os.SystemClock.elapsedRealtime(); val nova = k !in ritmo
        if (nova) nasceu[k] = agora; espera.remove(k)?.let(h::removeCallbacks)
        val t = Central.continuos.value["n:$k"]?.tipo
        val falta = (ritmo[k] ?: 0) + Regras.ritmo(t, Central.aberta == "n:$k") - agora
        val corre = s.notification.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0 // terminou: mostra já
        val anda = !nova && s.notification.fullScreenIntent == null && (t == Tipo.PROGRESSO || t == Tipo.VIVO || t == Tipo.TIMER || t == Tipo.CRONOMETRO || t == Tipo.GRAVACAO || k in estranhas && s.notification.category != Notification.CATEGORY_CALL)
        guardadas.remove(k)
        if (anda && ninguemVe(s)) { guardadas[k] = s; return }
        if (anda && corre && falta > 0) {
            Runnable { espera.remove(k); ritmo[k] = android.os.SystemClock.elapsedRealtime(); tratar(s, null, false) }.let { espera[k] = it; h.postDelayed(it, falta) }
            return
        }
        val volta = saiu.remove(k)?.let { agora - it < 3000 } == true
        ritmo[k] = agora; tratar(s, r, false); if (nova && !volta) IslandService.ativo?.barraMudou(Ranking().let { r.getRanking(k, it) && it.importance >= NotificationManager.IMPORTANCE_HIGH })
    }
    /** Quem tirou foi a pessoa, na cortina, no app ou no relógio. */ private var pessoa = false
    /** O bloqueio total esvazia a barra e depois repõe tudo: nada disso é novo. */ private var trancou = false
    override fun onNotificationRemoved(s: StatusBarNotification, r: RankingMap?, motivo: Int) {
        pessoa = motivo in setOf(REASON_CLICK, REASON_CANCEL, REASON_CANCEL_ALL, REASON_LISTENER_CANCEL, REASON_LISTENER_CANCEL_ALL, 24 /* pacote de avisos dispensado, do Android 16 */); trancou = motivo == REASON_LOCKDOWN
        try { onNotificationRemoved(s) } finally { pessoa = false; trancou = false }
    }
    override fun onNotificationRemoved(s: StatusBarNotification) { val trancou = trancou
        anotar(s, true); espera.remove(s.key)?.let(h::removeCallbacks); ritmo.remove(s.key); guardadas.remove(s.key)
        if (s.packageName == packageName && !Teste.eDaqui(s.packageName, packageName, s.notification.channelId)) { if (s.id == 7 && Central.aviso.value?.chave == Relogio.FIM) Central.fecharAviso(); return }
        h.postDelayed({ if (s.key !in ritmo) midia?.saiuDaBarra(s.key) }, 700)
        // Alguns apps tiram e repõem a mesma notificação: quem está lendo ou respondendo não pode perder o cartão por isso.
        if (!trancou) vistas.computeIfPresent(s.key) { _, v -> v.copy(saiu = true) }; sozinhos.values.removeAll { it.first == s.key }
        val c = "n:" + s.key; h.postDelayed({ if (s.key !in ritmo) { if (!trancou) vistas.remove(s.key); vezes.remove(c); letrasDe.remove(s.key); estranhas.remove(s.key); resumos.remove(c); foiResumo.remove(s.key); IslandService.ativo?.estado?.rascunhos?.remove(c) } }, 3000)
        h.postDelayed({ if (s.key !in ritmo) Central.esquecerFim(c) }, 3000); nasceu.remove(s.key); val t = Central.continuos.value[c]?.tipo
        esperas.remove(c)?.let { if (Central.continuos.value[c]?.chamando == true) tocou = Triple(s.packageName, android.os.SystemClock.elapsedRealtime(), it) }; if (dupla?.first == c) dupla = null
        val pc = "p:" + s.packageName; if (pedidos[pc]?.ultima == s.key) h.postDelayed({ if (s.key !in ritmo && pedidos[pc]?.ultima == s.key) { contados[pc] = pedidos[pc]!!.em; fecharPedido(pc) } }, 900) // a etapa seguinte costuma vir logo depois
        val sai = { if (s.key !in ritmo) { val a = android.os.SystemClock.elapsedRealtime(); Central.sair(c, nasceu.filterValues { a - it < 3000 }.keys.mapTo(HashSet()) { "n:$it" }) } }
        if (Central.continuos.value[c]?.concluido == true) {} // o certo termina de aparecer; a Central tira sozinha
        else if ((t == Tipo.RECADO || Central.aviso.value?.chave == c) && (!pessoa || Central.aberta == c || IslandService.ativo?.estado?.rascunhos?.containsKey(c) == true) || (t == Tipo.VIVO || t == Tipo.PROGRESSO) && IslandService.ativo?.telaLigada == true) h.postDelayed(sai, 900) else sai()
        // Alguns apps tiram e repõem a mesma notificação sem parar: só conta como saída se ela não voltar.
        saiu[s.key] = android.os.SystemClock.elapsedRealtime(); h.postDelayed({ if (s.key !in ritmo && saiu.remove(s.key) != null) IslandService.ativo?.barraMudou() }, 700)
    }
    private val saiu = HashMap<String, Long>()
    fun vencerMusica() { midia?.vencer(); midia?.soltar() }

    /** Notificações que o celular pode mostrar como ficha ao vivo na barra de status, ao lado da câmera. */
    private val aoVivo = HashSet<String>()
    private fun anotar(s: StatusBarNotification, saiu: Boolean = false) {
        val n = s.notification; val x = n.extras
        val sim = !saiu && s.packageName != packageName && runCatching {
            ligacao(s, n, x) || n.flags and Notification.FLAG_GROUP_SUMMARY == 0 && ( n.flags and 0x00040000 != 0 || x.keySet().any { it.startsWith(SAMSUNG) } || n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0 &&
                (x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) || x.containsKey(Notification.EXTRA_MEDIA_SESSION) || "clock" in s.packageName || n.category == Notification.CATEGORY_NAVIGATION || n.category == Notification.CATEGORY_STOPWATCH)) }.getOrDefault(false)
        if (saiu) postada -= "n:" + s.key else postada["n:" + s.key] = s.postTime
        if (sim) aoVivo += s.key else aoVivo -= s.key
        val g = if (!saiu && n.group != null && n.flags and Notification.FLAG_GROUP_SUMMARY == 0) grupo(s) else null
        filhos.entries.removeAll { (de, l) -> de != g && l.remove(s.key) && l.isEmpty().also { if (it) { if (orfaos.size > 50) orfaos.clear(); orfaos[de] = android.os.SystemClock.elapsedRealtime() } } }
        if (g != null && filhos.getOrPut(g) { HashSet() }.add(s.key)) sozinhos.remove(g)?.let { Central.tirar("n:" + it.first) }
        if (g != null && s.key !in foiResumo) { if (comFalas.size > 100) comFalas.clear(); if (x.containsKey(Notification.EXTRA_MESSAGES)) comFalas += g else comFalas -= g }
        IslandService.ativo?.vivas(temVivas)
    }
    val temVivas get() = aoVivo.isNotEmpty()
    /** Filhos de cada grupo que estão na barra agora, quando saiu o último dos que ficaram sem nenhum, e o resumo sozinho: sem filho, o celular mostra o próprio resumo como notificação. */
    private val filhos = HashMap<String, HashSet<String>>(); private val orfaos = HashMap<String, Long>(); private val sozinhos = HashMap<String, Pair<String, Long>>()
    private fun grupo(s: StatusBarNotification) = "${s.packageName}|${s.user.hashCode()}|${s.notification.group}"
    /** O app mandou esta calada, mesmo num canal que toca (Notification.suppressAlertingDueToGrouping e FLAG_SILENT). */
    private fun muda(n: Notification) = n.flags and 0x00020000 != 0 || n.group != null && n.groupAlertBehavior == (if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) Notification.GROUP_ALERT_CHILDREN else Notification.GROUP_ALERT_SUMMARY)

    /** Uma notificação malformada de qualquer app não pode derrubar a ilha. */
    private fun tratar(s: StatusBarNotification, r: RankingMap?, inicial: Boolean, so: Boolean = false) { runCatching { ler(s, r, inicial, so) }.onFailure { android.util.Log.w("Ilha", "notificação de ${s.packageName}", it); if (!inicial) Chegadas.por("n:" + s.key, s.packageName, Chegadas.ERRO + Saude.ponto(it)) }
        if (Ajustes.atual.anotar) runCatching { Anotado.por(s, (Central.continuos.value["n:" + s.key] ?: Central.continuos.value["p:" + s.packageName])?.tipo) } }

    private fun ler(s: StatusBarNotification, r: RankingMap?, inicial: Boolean, so: Boolean) {
        val p = Ajustes.atual
        if (s.packageName == packageName && !Teste.eDaqui(s.packageName, packageName, s.notification.channelId)) return
        val n = s.notification; val x = n.extras; val chave = "n:" + s.key
        if (!x.containsKey(Notification.EXTRA_MEDIA_SESSION)) midia?.saiuDaBarra(s.key) else midia?.daBarra(s.key, runCatching { androidx.core.os.BundleCompat.getParcelable(x, Notification.EXTRA_MEDIA_SESSION, android.media.session.MediaSession.Token::class.java) }.getOrNull(), texto(x, Notification.EXTRA_TITLE), n.getLargeIcon())
        // Há app que marca a própria ligação como resumo de grupo: ela conta, menos quando a de verdade também veio.
        val resumo = n.flags and Notification.FLAG_GROUP_SUMMARY != 0 && !so; if (resumo) resumos += chave else resumos -= chave
        // O WhatsApp mexe no resumo muito depois de a conversa ter sido lida, e o Android pode soltá-lo do grupo: "1 mensagem", sem dizer de quem, não abre.
        if (resumo) foiResumo += s.key
        if (s.key in foiResumo && s.packageName in Regras.DE_CONVERSA && !x.containsKey(Notification.EXTRA_MESSAGES) && grupo(s) in comFalas && Regras.soConta(texto(x, Notification.EXTRA_TITLE), texto(x, Notification.EXTRA_TEXT), Imagem.nome(this, s.packageName))) {
            if (!inicial && grupo(s) !in filhos) Chegadas.por(chave, s.packageName, Chegadas.RESUMO); Central.tirar(chave); return }
        // Resumo sem filho nenhum: espera o filho por um segundo e, se não veio, vale como notificação. 0x400 é o resumo que o próprio Android monta.
        if (resumo && !ligacao(s, n, x) && !x.containsKey(Notification.EXTRA_MEDIA_SESSION) && n.flags and 0x400 == 0 && !muda(n)) { val g = grupo(s); if (g !in filhos) {
            // O app costuma mexer no resumo logo depois de apagar o último filho, e antes de apagar o próprio resumo.
            if (orfaos[g]?.let { android.os.SystemClock.elapsedRealtime() - it < 3000 } == true) { if (!inicial) Chegadas.por(chave, s.packageName, Chegadas.RESUMO); return }
            if (!inicial) { if (sozinhos.size > 100) sozinhos.clear(); val v = s.key to s.postTime; sozinhos[g] = v; h.postDelayed({ if (sozinhos[g] == v) tratar(s, null, false, true) }, if (s.packageName in Regras.DE_CONVERSA) 2000 else 1000) }; return } } // em conversa, dá tempo de a [buscar] achar a mensagem
        if (resumo && (!ligacao(s, n, x) || Central.continuos.value.values.any { it.tipo == Tipo.CHAMADA && it.pacote == s.packageName && it.chave !in resumos }) || x.containsKey(Notification.EXTRA_MEDIA_SESSION)) { Central.tirar(chave); return }
        // A lanterna já tem item próprio, pelo aviso da câmera.
        if (p.lanterna && s.packageName == "com.android.systemui" && (s.id == 4660 || s.tag == "Flashlight")) { Central.tirar(chave); return }
        fun conta(fim: String) { if (!inicial) Chegadas.por(chave, s.packageName, fim) }
        if (s.packageName in p.semAviso && !ligacao(s, n, x)) { conta(Chegadas.FORA); Central.tirar(chave); return }
        val rk = Ranking(); val temRk = (r ?: runCatching { currentRanking }.getOrNull())?.getRanking(s.key, rk) == true
        val secreto = n.visibility == Notification.VISIBILITY_SECRET || temRk && rk.lockscreenVisibilityOverride == Notification.VISIBILITY_SECRET
        val privado = secreto || temRk && rk.lockscreenVisibilityOverride == Notification.VISIBILITY_PRIVATE || n.visibility != Notification.VISIBILITY_PUBLIC

        val continuo = continuo(s, n, x, chave, privado)
        if (continuo == null && s.packageName in p.semAviso) { conta(Chegadas.FORA); Central.tirar(chave); return } // chamada perdida: só a ligação de verdade passa
        // Canal mínimo é o app dizendo que ninguém precisa ver: cópia de segurança e sincronização.
        val calada = temRk && rk.importance <= NotificationManager.IMPORTANCE_MIN
        val fixo = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0; val antiga = Central.continuos.value[chave]?.takeIf { it.tipo != Tipo.RECADO }
        val cancelado = (continuo ?: antiga)?.assunto in Vivos.COM_ETAPA && Leitura.cancelou(continuo?.let { it.titulo + " " + it.texto } ?: (texto(x, Notification.EXTRA_TITLE) + " " + texto(x, Notification.EXTRA_TEXT)))
        if (cancelado && fixo) { // sai da pilha e avisa uma vez; o app pode deixar a notificação lá por horas
            Central.tirar(chave)
            if (antiga != null && !inicial && p.notificacoes) Central.avisar(base(s, n, chave, Tipo.NOTIFICACAO, texto(x, Notification.EXTRA_TITLE).ifEmpty { Imagem.nome(this, s.packageName) }, texto(x, Notification.EXTRA_TEXT), privado).copy(botoes = botoes(n), secreto = secreto))
            return
        }
        if (continuo != null && !cancelado && !(calada && continuo.tipo == Tipo.PROGRESSO)) {
            if (continuo.tipo == Tipo.VIVO || continuo.assunto in Vivos.COM_ETAPA) { fecharPedido("p:" + s.packageName); contados["p:" + s.packageName] = s.postTime } // o app passou a mostrar o pedido ao vivo: vale o dele
            if (continuo.tipo == Tipo.CHAMADA && !resumo) resumos.filter { Central.continuos.value[it]?.pacote == s.packageName }.forEach(Central::tirar)
            // Em ligação, o Android publica a sua cópia da que está chegando por um app: fica uma só, com o aviso dele de que atender encerra a outra.
            val copia = Ligacao.doTelecom(s.packageName); if (copia) dupla = if (continuo.chamando) chave to continuo.texto else null
            if (copia && continuo.chamando) Central.continuos.value.values.firstOrNull(Ligacao::propria)?.let { Central.por(it.copy(texto = continuo.texto), inicial); Central.tirar(chave); return }
            dupla?.takeIf { Ligacao.propria(continuo) }?.let { (k, t) -> Central.por(continuo.copy(texto = t), inicial); Central.tirar(k); return }
            if (antiga == null) conta(IslandService.ativo?.motivo(continuo) ?: Chegadas.ATIVIDADE); Central.por(continuo.copy(secreto = secreto && continuo.tipo != Tipo.CHAMADA && continuo.tipo != Tipo.ALARME), inicial); if (continuo.dito && continuo.base > 0) vencerVelhas(); return
        }
        // Muitos apps terminam trocando a atividade por uma notificação comum, "Pedido entregue": é o fim dela, não um assunto novo.
        val fimT = texto(x, Notification.EXTRA_TITLE); val fimC = texto(x, Notification.EXTRA_TEXT); val viva = antiga
        if ((viva != null && viva.assunto != Assunto.NENHUM || Central.encerrada(chave)) && Vivos.concluiu("$fimT $fimC", viva?.assunto ?: Assunto.NENHUM)) {
            if (viva != null && !viva.concluido) Central.por(viva.copy(titulo = fimT.ifEmpty { viva.titulo }, texto = fimC, concluido = true, abrir = n.contentIntent ?: viva.abrir, privado = privado || viva.privado, secreto = secreto || viva.secreto, publico = publico(n)), inicial)
            return
        }
        val era = viva?.tipo == Tipo.VIVO; if (viva != null) Central.tirar(chave)

        // Lembrete, compromisso ou conversa que o app prende na barra continua sendo um aviso.
        if (fixo && !(n.flags and Notification.FLAG_FOREGROUND_SERVICE == 0 && (n.category in AVISAM || x.containsKey(Notification.EXTRA_MESSAGES)))) { if ((Regras.deMapa(s.packageName) || Regras.deCompra(s.packageName)) && estranhas.size < 200 && estranhas.add(s.key)) conta(Chegadas.SEMFORMATO); Central.tirar(chave); return }
        var titulo = texto(x, Notification.EXTRA_TITLE); var corpo = texto(x, Notification.EXTRA_TEXT).ifEmpty { texto(x, Notification.EXTRA_BIG_TEXT) }.ifEmpty { x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.lastOrNull()?.toString()?.trim().orEmpty() }
        if (titulo.isEmpty() && corpo.isEmpty()) letras(s.key, n).let { titulo = it.getOrElse(0) { "" }; corpo = it.getOrElse(1) { "" } } // só desenho próprio
        if (titulo.isEmpty() && corpo.isEmpty()) { conta(Chegadas.VAZIA); Central.tirar(chave); return }
        var falas = emptyList<Int>(); var ditas = emptyList<Notification.MessagingStyle.Message>(); val ultima = runCatching { androidx.core.os.BundleCompat.getParcelableArray(x, Notification.EXTRA_MESSAGES, android.os.Parcelable::class.java)?.let { Notification.MessagingStyle.Message.getMessagesFromBundleArray(it) } }.getOrNull().orEmpty().let { ditas = it; falas = it.takeLast(50).map { m -> 31 * m.timestamp.hashCode() + m.senderPerson?.name?.toString().hashCode() }; it.lastOrNull() } // a última da lista, como o Android: a hora pode empatar ou vir trocada
        val eu = runCatching { androidx.core.os.BundleCompat.getParcelable(x, Notification.EXTRA_MESSAGING_PERSON, Person::class.java) }.getOrNull(); val quem = ultima?.senderPerson
        val oculta = ultima != null && quem?.name?.isEmpty() == true && eu?.name?.isEmpty() == true
        var vista = Vista((titulo + "\u0000" + corpo).hashCode(), ultima?.timestamp ?: 0, ultima != null && Regras.minha(quem != null, quem?.name?.toString(), quem?.key, eu?.name?.toString(), eu?.key), falas, s.postTime, quando = if (s.packageName in semHora) 0 else n.`when`, oculta = oculta)
        vistas[s.key]?.let { a -> if (Regras.horaParada(a, vista)) { semHora += s.packageName; vista = vista.copy(quando = 0) } else if (Regras.firmou(a, vista, n.flags and 0x00020000 != 0)) vista = vista.copy(firme = true) }
        if (titulo.isEmpty()) titulo = Imagem.nome(this, s.packageName)
        if (vistas.size > 200) vistas.clear()
        // Numa releitura, a que o sistema ainda vai entregar não conta como vista: engoliria a entrega.
        // Já a conversa antiga que o app só repôs nesse meio tempo, com a última mensagem de antes, conta.
        val antes = if (inicial && s.postTime > corte && (vista.certa <= 0 || vista.certa > velhas)) vistas[s.key] else vistas.put(s.key, vista)
        val conversa = x.containsKey(Notification.EXTRA_MESSAGES) || !fixo && (n.category == Notification.CATEGORY_MESSAGE || s.packageName in Regras.DE_CONVERSA)
        // Silenciosa que não é conversa: o celular não toca, então republicada igual não é assunto novo, nem andamento, nem lembrete preso que conta os minutos.
        val quieta = temRk && rk.importance < NotificationManager.IMPORTANCE_DEFAULT && !conversa
        val troca = Regras.soTroca(quieta, x.getInt(Notification.EXTRA_PROGRESS_MAX) > 0, s.packageName, n.category in AVISAM || n.actions.orEmpty().any { !it.remoteInputs.isNullOrEmpty() })
        val fresca = Regras.novidade(antes, vista, n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 || fixo || troca,
            muda(n) || quieta || x.containsKey(Notification.EXTRA_REMOTE_INPUT_HISTORY), conversa) // com resposta anotada, é o app confirmando o que a pessoa respondeu
        val foco = temRk && !rk.matchesInterruptionFilter() && !p.noFoco
        val calado = foco || temRk && (rk.importance < NotificationManager.IMPORTANCE_DEFAULT && !era && (!p.silenciosas || calada || s.packageName in DO_ANDROID) || rk.isSuspended)
        val pc = "p:" + s.packageName; val tinha = pc in pedidos
        if (!calada && !cancelado && pedido(s, n, x, titulo, corpo, privado, secreto, p.notificacoes && !calado && fresca, inicial)) { conta(Chegadas.PEDIDO); Central.tirar(chave); return }
        // O fim ou o cancelamento de um pedido que estava na ilha ainda é parte da atividade.
        val desfecho = era || cancelado && antiga != null || tinha && pc !in pedidos
        if (s.packageName in p.soVivos && !desfecho) { conta(Chegadas.SOVIVOS); Central.tirar(chave); return }
        if (!p.propaganda && !conversa && !fixo && !desfecho && Leitura.propaganda(n.category, n.channelId, if (temRk) rk.channel?.name?.toString() else null)) { conta(Chegadas.PROPAGANDA); Central.tirar(chave); return }
        if (inicial) return
        if (!p.notificacoes || calado) { conta(if (p.notificacoes && foco) Chegadas.FOCO else if (p.notificacoes) Chegadas.CALADA else Chegadas.DESLIGADA); return }
        if (vista.minha) { conta(Chegadas.MINHA); Central.tirar(chave); return } // a pessoa já respondeu
        val novo = era || fresca
        if (!novo && Central.continuos.value[chave] == null && Central.aviso.value?.chave != chave) { conta(if (troca && antes?.marca != vista.marca) Chegadas.TROCOU else Chegadas.repetida(vista.certa, falas.size)); return }
        if (novo) vezes[chave] = android.os.SystemClock.elapsedRealtime() // mensagem nova é assunto novo, mesmo na mesma conversa
        val i = base(s, n, chave, Tipo.NOTIFICACAO, titulo, corpo, privado).copy(botoes = botoes(n), secreto = secreto, some = n.flags and Notification.FLAG_AUTO_CANCEL != 0, limpavel = s.isClearable,
            conversa = conversa(ditas, eu), grupo = if (x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)) texto(x, Notification.EXTRA_CONVERSATION_TITLE).ifEmpty { titulo } else "",
            sugestoes = if (temRk) rk.smartReplies.map { it.toString() }.take(3) else emptyList())
        if (novo && ditas.lastOrNull()?.let(::foto).orEmpty().isNotEmpty()) Fotos.trouxe++
        if (!novo) { if (conversa && antes?.marca != vista.marca) Chegadas.atualizou(chave, s.packageName); Central.refrescar(i); return }
        // A silenciosa e a de teste aparecem, mas não tiram da pílula a conversa que ainda não foi lida.
        conta(Chegadas.PARADA); if (p.guardar && s.packageName != packageName && !(quieta && Central.continuos.value.values.any { it.tipo == Tipo.RECADO && it.chave != chave && (it.pacote in Regras.DE_CONVERSA || it.botoes.any { b -> b.resposta != null }) })) Central.guardar(i)
        if (rajadas.size > 60) rajadas.clear()
        // Grupo agitado: o recado já ficou na pílula e atualiza ali, sem abrir o cartão de novo. Por notificação, e nunca por app: cada compra ou e-mail é um assunto.
        val muitas = p.guardar && !era && Regras.freia(ultima != null || n.category == Notification.CATEGORY_MESSAGE, x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)) &&
            Regras.rajada(rajadas.getOrPut(s.key) { ArrayDeque() }, android.os.SystemClock.elapsedRealtime())
        if (muitas) { Chegadas.muda(chave, Chegadas.FREADA); Central.refrescar(i) } else Central.avisar(i)
    }

    /**
     * iFood, 99 e outros contam o pedido em avisos comuns, cada etapa com outro número: aqui viram uma atividade só, com chave própria por app.
     * Devolve verdadeiro quando o aviso entrou no pedido; falso segue como aviso comum.
     */
    private fun pedido(s: StatusBarNotification, n: Notification, x: Bundle, titulo: String, corpo: String, privado: Boolean, secreto: Boolean, avisa: Boolean, inicial: Boolean): Boolean {
        val p = Ajustes.atual; val ch = "p:" + s.packageName; val frase = "$titulo $corpo"
        if (!p.juntarPedidos || !p.progresso || !Regras.deCompra(s.packageName) || x.containsKey(Notification.EXTRA_MESSAGES) || n.category == Notification.CATEGORY_MESSAGE || n.category == Notification.CATEGORY_PROMO) return false
        val atual = Central.continuos.value[ch]; val d = pedidos[ch]
        if (atual != null && (Leitura.concluiu(frase) || Leitura.avalia(frase)) && s.postTime > (contados[ch] ?: 0L)) {
            contados[ch] = s.postTime
            if (atual.concluido) return true
            // Ninguém está vendo: o "entregue" sumiria em 5 s. Vira notificação comum, que espera.
            if (avisa && (IslandService.ativo?.run { telaLigada && !estado.cheia && !estado.expandida } != true || Central.continuos.value.values.any { it.chamando })) { fecharPedido(ch); return false }
            pedidos -= ch; vezes -= ch; Central.por(atual.copy(titulo = titulo.ifEmpty { atual.titulo }, texto = corpo, concluido = true, abrir = n.contentIntent ?: atual.abrir, privado = privado || atual.privado, secreto = secreto || atual.secreto, publico = publico(n)), inicial)
            if (avisa) Central.continuos.value[ch]?.takeIf { it.concluido }?.let { Central.avisar(it, 8) } // a Central fecha antes, junto com a atividade
            return true
        }
        if (Leitura.cancelou(frase)) { if (d == null || s.postTime >= d.em) { contados[ch] = maxOf(contados[ch] ?: 0L, s.postTime); fecharPedido(ch) }; return false }
        if (!Leitura.avisoDePedido(s.packageName, frase) && !(atual != null && !atual.concluido && Leitura.continua(s.packageName, frase, atual.assunto)) || Central.continuos.value.values.any { it.pacote == s.packageName && (it.tipo == Tipo.VIVO || it.assunto in Vivos.COM_ETAPA) && it.chave != ch }) return false
        if (s.postTime <= (contados[ch] ?: 0L) || d != null && d.em > s.postTime) return inicial // releitura de uma etapa que já passou
        val i = Vivos.completar(base(s, n, ch, Tipo.VIVO, titulo, corpo, privado).copy(botoes = botoes(n), secreto = secreto), n.category, "", emptyList()).let { Vivos.prever(it, s.postTime, atual, System.currentTimeMillis()) }; val ate = s.postTime + Leitura.validade(i.assunto)
        if (ate <= System.currentTimeMillis()) return false
        pedidos[ch] = Pedido(s.key, s.postTime, ate); Central.por(i, inicial); vencerVelhas()
        if (avisa) Central.avisar(Central.continuos.value[ch] ?: i) // a Central completou a etapa que a frase não diz
        return true
    }

    private fun base(s: StatusBarNotification, n: Notification, chave: String, t: Tipo, titulo: String, corpo: String, privado: Boolean): Item {
        val icone = Imagem.app(this, s.packageName); if (vezes.size > 300) vezes.keys.retainAll(Central.continuos.value.keys)
        return Item(chave, t, titulo, corpo, s.packageName, Imagem.nome(this, s.packageName), icone, grande(n)?.let { mesma(it, chave) },
            Imagem.corDoApp(this, s.packageName), abrir = n.contentIntent, privado = privado, publico = publico(n),
            vez = vezes.getOrPut(chave) { Regras.vez(s.postTime, System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime()) })
    }
    private fun conversa(l: List<Notification.MessagingStyle.Message>, eu: Person?) = Conversa.ultimas(l.takeLast(8).map { m -> val q = m.senderPerson
        val minha = Regras.minha(q != null, q?.name?.toString(), q?.key, eu?.name?.toString(), eu?.key)
        Fala(q?.name?.toString().orEmpty(), m.text?.take(400)?.toString().orEmpty(), minha, if (minha) "" else foto(m)) })
    /** Endereço da foto da mensagem. O Android empresta o acesso ao leitor enquanto a notificação existir. */
    private fun foto(m: Notification.MessagingStyle.Message) = m.dataUri?.takeIf { m.dataMimeType?.startsWith("image/") == true && it.scheme == "content" }?.toString().orEmpty()
    /** Foto igual à que já está na ilha: devolve a de lá, para nada redesenhar. */
    private fun mesma(nova: android.graphics.Bitmap, chave: String) = Central.continuos.value[chave]?.capa?.takeIf { it !== nova && runCatching { it.sameAs(nova) }.getOrDefault(false) } ?: nova
    /** O que o app preparou para a tela bloqueada, como "Pedido a caminho" sem o endereço. */
    private fun publico(n: Notification): String = if (n.visibility == Notification.VISIBILITY_SECRET) "" else n.publicVersion?.extras?.let { v -> listOf(texto(v, Notification.EXTRA_TITLE), texto(v, Notification.EXTRA_TEXT)).filter { it.isNotEmpty() }.distinct().joinToString(" · ").take(120) }.orEmpty()

    private fun continuo(s: StatusBarNotification, n: Notification, x: Bundle, chave: String, privado: Boolean): Item? {
        val p = Ajustes.atual
        val nav = n.category == Notification.CATEGORY_NAVIGATION
        // Notificação antiga, só com desenho próprio: sem título nem texto nos dados, lê o que está escrito nela.
        val tela by lazy { if (texto(x, Notification.EXTRA_TITLE).isEmpty() && texto(x, Notification.EXTRA_TEXT).isEmpty()) letras(s.key, n) else emptyList() }
        fun primeiro(vararg k: String) = k.firstNotNullOfOrNull { texto(x, it).ifEmpty { null } }
        val titulo by lazy { primeiro(Notification.EXTRA_TITLE, SAMSUNG + "primaryInfo", SAMSUNG + "nowbarPrimaryInfo") ?: tela.getOrNull(0) ?: Imagem.nome(this, s.packageName) }
        val corpo by lazy { primeiro(Notification.EXTRA_TEXT, SAMSUNG + "secondaryInfo", SAMSUNG + "nowbarSecondaryInfo") ?: tela.getOrNull(1).orEmpty() }
        val fixo = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0
        val conta = x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && n.`when` > 0
        val regressiva = x.getBoolean("android.chronometerCountDown")
        val antes = Central.continuos.value[chave]; val agora = System.currentTimeMillis(); val acoes by lazy { nomes(n) }

        if (ligacao(s, n, x)) {
            if (!p.chamadas) return null // desligada nos ajustes, não volta disfarçada de atividade ao vivo
            val tipo = x.getInt("android.callType", 0)
            // Há telefone que publica a ligação ainda tocando como se já estivesse em curso: o botão de atender é que diz a verdade.
            val toca = pend(x, "android.answerIntent") == null && tipo > 1 && nomes(n).any { Leitura.tom(it) == Tom.SIM }
            val atender = pend(x, "android.answerIntent"); val recusar = pend(x, "android.declineIntent"); val fim = pend(x, "android.hangUpIntent").takeIf { !toca }
            val oficiais = Ligacao.tocando(atender, recusar, fim)
            val lista = when {
                oficiais != null -> oficiais.let { (nao, sim) -> listOfNotNull(nao?.let { Botao(tr("Recusar", "Decline"), it, tom = Tom.NAO) }, sim?.let { Botao(tr("Atender", "Answer"), it, tom = Tom.SIM) }) }
                // Mudo e viva-voz só existem se o app os publicou: o sistema não deixa outro app mexer neles.
                fim != null -> Leitura.arrumar(n.actions.orEmpty().filter { it.title != null && it.actionIntent != null && it.actionIntent != fim && it.remoteInputs.isNullOrEmpty() && Leitura.deVoz(it.title.toString(), it.semanticAction) }
                    .map { Botao(it.title.toString(), it.actionIntent, trancado = it.isAuthenticationRequired) } + Botao(tr("Encerrar", "End"), fim, tom = Tom.NAO))
                else -> Leitura.arrumar(botoes(n, 9).filter { it.resposta == null }.map { it.copy(tom = Leitura.tom(it.texto)) })
            }
            val chamando = Ligacao.chamando(tipo, lista)
            if (!fixo && !chamando) return null // chamada perdida é uma notificação comum
            val pessoa = runCatching { androidx.core.os.BundleCompat.getParcelable(x, "android.callPerson", Person::class.java) }.getOrNull()
            val troca = pessoa?.name == null && corpo.isNotEmpty() && s.packageName in Leitura.FALAM && Leitura.semNome(titulo) // o Telegram põe o nome no texto
            if (antes == null) { tocou?.takeIf { it.first == s.packageName && android.os.SystemClock.elapsedRealtime() - it.second < 3000 }?.let { esperas[chave] = it.third }; tocou = null }
            val calada = Ligacao.calada(if (troca) titulo else corpo); val espera = esperas[chave]
            val inicio = if (chamando) 0L else Ligacao.inicio(s.packageName, calada, if (conta) n.`when` else 0, antes?.takeIf { it.tipo == Tipo.CHAMADA && !it.chamando }?.base ?: 0, espera, s.postTime)
            if (chamando || calada && inicio == 0L) esperas[chave] = Ligacao.Espera(s.postTime, chamando || espera?.recebida == true)
            val i = base(s, n, chave, Tipo.CHAMADA, pessoa?.name?.toString() ?: if (troca) corpo else titulo, if (troca) titulo else corpo, false)
            return i.copy(chamando = chamando, botoes = lista, capa = i.capa ?: runCatching { pessoa?.icon?.let(::abrirIcone)?.let { mesma(it, chave) } }.getOrNull(),
                base = inicio, cor = 0xFF30D158.toInt())
        }
        // Alarme ou timer do Relógio tocando. Sem botão de parar reconhecido não toma a tela: esconderia os botões verdadeiros.
        if ("clock" in s.packageName && (fixo || n.fullScreenIntent != null) && !(conta && regressiva && n.`when` > agora) && Leitura.tocando(n.fullScreenIntent != null, n.category, acoes)) {
            if (!p.alarmes) return null
            return base(s, n, chave, Tipo.ALARME, titulo, corpo, false).copy(chamando = Leitura.cala(acoes), botoes = botoes(n), cor = 0xFFFF9F0A.toInt())
        }
        if (!fixo) return null
        if (Leitura.gravador(s.packageName)) Leitura.gravacao(s.packageName, "$titulo $corpo", acoes, conta)?.let { g ->
            if (!p.gravacoes) return null
            val a = antes?.takeIf { it.tipo == Tipo.GRAVACAO }
            // O desenho da notificação só é montado quando falta o tempo: refazê-lo a cada segundo custaria a gravação inteira.
            val dito = if (conta) null else Leitura.tempoDito("$titulo $corpo"); val inicio = if (conta) n.`when` else if (dito != null || a != null && (a.pausadoEm >= 0) == g.parada) null else contador(n, x)?.first?.let { agora + it.base - android.os.SystemClock.elapsedRealtime() }
            val (zero, parado) = Regras.gravada(a, inicio, dito, g.parada, s.postTime)
            return base(s, n, chave, Tipo.GRAVACAO, Leitura.semTempo(titulo).ifEmpty { if (g.tela) tr("Gravando a tela", "Recording the screen") else tr("Gravando som", "Recording audio") }, Leitura.semTempo(corpo), privado).copy(base = zero, pausadoEm = parado, botoes = botoes(n), cor = 0xFFFF453A.toInt())
        }
        if (Leitura.ponto(s.packageName)) Leitura.roteador(s.packageName, "$titulo $corpo")?.let { ligados ->
            return if (p.roteador) base(s, n, chave, Tipo.REDE, titulo, corpo, false).copy(valor = ligados, curto = if (ligados > 0) "$ligados" else tr("Ligado", "On"), botoes = botoes(n)) else null }
        if (!conta && "clock" in s.packageName && p.cronometros) metrica(x)?.let { m ->
            fun l(k: String) = if (m.containsKey(k)) m.getLong(k) else null
            val desce = m.getBoolean("countDown")
            Regras.metrica(l("zeroElapsedRealtime"), l("pausedDuration"), desce, agora, android.os.SystemClock.elapsedRealtime(), l("zeroTime"))?.let { (z, q) -> val (zero, parado) = Regras.parada(z, q, antes)
                return base(s, n, chave, if (desce) Tipo.TIMER else Tipo.CRONOMETRO, titulo, corpo, privado).copy(base = zero, regressiva = desce, pausadoEm = parado, botoes = botoes(n), cor = 0xFFFF9F0A.toInt()) }
        }
        if (!conta && "clock" in s.packageName && p.cronometros) contador(n, x)?.let { (c, nomesDele) ->
            // O Relógio da Samsung põe a contagem no desenho da notificação, e não nos dados dela.
            val z = agora + c.base - android.os.SystemClock.elapsedRealtime()
            val para = Leitura.parado(acoes.ifEmpty { nomesDele })
            // A base foi fixada quando o app publicou: contar até agora tiraria tempo de um timer parado a cada releitura.
            val (zero, parado) = Regras.parada(z, if (para) kotlin.math.abs(z - s.postTime) else -1, antes)
            return base(s, n, chave, if (c.isCountDown) Tipo.TIMER else Tipo.CRONOMETRO, titulo, corpo, privado).copy(base = zero, regressiva = c.isCountDown, pausadoEm = parado, botoes = botoes(n), cor = 0xFFFF9F0A.toInt())
        }
        val medidas = Medidas.ler(this, x)
        val vivo = n.flags and 0x00040000 != 0 || promovivel(n, x) || estilo(x) > 0 // FLAG_PROMOTED_ONGOING, do Android 16, ou a atividade ao vivo da Samsung
        // Texto vazio é o app pedindo a ficha sem nada escrito; só a falta dele passa para a medida, a contagem e a hora.
        val critico = if (x.containsKey("android.shortCriticalText")) texto(x, "android.shortCriticalText") else null
        val curto = Regras.curto(critico.orEmpty()).ifEmpty { Regras.curto(texto(x, SAMSUNG + "chipExpandedText")) }.ifEmpty { if (critico == null) medidas.curto else "" }
        val rota = vivo || nav || Regras.deMapa(s.packageName) && Regras.navegando("$titulo $corpo ${texto(x, Notification.EXTRA_SUB_TEXT)}", acoes, antes?.assunto == Assunto.ROTA) || medidas.lista.isNotEmpty() || n.category == Notification.CATEGORY_WORKOUT || Regras.deCompra(s.packageName) && Regras.andamento(s.packageName, "$titulo $corpo", antes?.tipo == Tipo.VIVO && antes.assunto in Vivos.COM_ETAPA)
        val relogio = conta && (n.category == Notification.CATEGORY_STOPWATCH || n.category == Notification.CATEGORY_ALARM || "clock" in s.packageName || (regressiva && !rota))
        val daSamsung = x.getInt(Notification.EXTRA_PROGRESS_MAX) == 0 && x.getInt(SAMSUNG + "progressMax", 0) > 0; var max = x.getInt(if (daSamsung) SAMSUNG + "progressMax" else Notification.EXTRA_PROGRESS_MAX); val ind = x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
        if (max == 0 && texto(x, Notification.EXTRA_TEMPLATE).endsWith("ProgressStyle")) {
            max = runCatching { androidx.core.os.BundleCompat.getParcelableArrayList(x, "android.progressSegments", Bundle::class.java)?.sumOf { it.getInt("length") } }.getOrNull()?.takeIf { it > 0 } ?: 100
        }
        // Sem barra, vale o "45%" da frase. Lido só dos dados: montar o desenho de toda notificação fixa custaria caro.
        val dita = if (max > 0 || ind || conta || rota || Regras.deMapa(s.packageName)) null else Leitura.fracaoDita(listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT).joinToString(" ") { texto(x, it) })
        val fr = dita ?: Regras.fracao(x.getInt(if (daSamsung) SAMSUNG + "progress" else Notification.EXTRA_PROGRESS), max, ind)
        // O tipo vem antes de montar o item: nome, ícone e imagem só para o que vai mesmo aparecer.
        val tipo = when {
            relogio -> if (p.cronometros) (if (regressiva) Tipo.TIMER else Tipo.CRONOMETRO) else return null
            !p.progresso -> return null
            rota -> Tipo.VIVO
            // Download que passa a "Instalando" continua na ilha; o que já nasce sem medida não entra.
            fr != null || ind && Central.continuos.value[chave]?.tipo == Tipo.PROGRESSO -> Tipo.PROGRESSO
            else -> return null
        }
        val b = enfeitar(base(s, n, chave, tipo, titulo, corpo, privado).copy(progresso = fr, dito = dita != null, botoes = botoes(n)), n, x, antes)
        // Sem texto curto, a ficha oficial conta até o "when" quando ele está um minuto ou mais à frente.
        val prev = !conta && critico == null && curto.isEmpty() && x.getBoolean(Notification.EXTRA_SHOW_WHEN) && n.`when` - agora >= 60_000
        fun completo(i: Item): Item {
            val trechos = if (texto(x, Notification.EXTRA_TEMPLATE).endsWith("ProgressStyle"))
                runCatching { androidx.core.os.BundleCompat.getParcelableArrayList(x, "android.progressSegments", Bundle::class.java)?.map { it.getInt("length") } }.getOrNull().orEmpty() else emptyList()
            return Vivos.completar(i, n.category, texto(x, Notification.EXTRA_SUB_TEXT), trechos)
        }
        return when (tipo) {
            Tipo.VIVO -> { val m = medidas.principal?.takeIf { it.conta && !conta && critico == null }
                val (zero, parado) = if (m != null) Regras.parada(if (m.parado >= 0) agora else m.base, m.parado, antes) else (if (conta || prev) Regras.firme(n.`when`, antes?.base) else 0L) to -1L
                completo(b.copy(curto = curto, base = zero, regressiva = m?.desce ?: (regressiva || prev), pausadoEm = parado,
                    medidas = medidas.cartao(medidas.lista.isEmpty() || android.text.format.DateFormat.is24HourFormat(this)))).let { if (critico == null) Vivos.prever(it, s.postTime, antes, agora) else it } }
            Tipo.PROGRESSO -> completo(b.copy(curto = curto))
            else -> b.copy(base = n.`when`, regressiva = regressiva, cor = 0xFFFF9F0A.toInt())
        }
    }
    /** Pediu para ser ao vivo e pode, mas o sistema não marcou: aparelho que ainda não promove, ou promoção que chega depois. */
    private fun promovivel(n: Notification, x: Bundle) = android.os.Build.VERSION.SDK_INT >= 36 && n.flags and Notification.FLAG_ONGOING_EVENT != 0 && x.getBoolean("android.requestPromotedOngoing") && runCatching { n.hasPromotableCharacteristics() }.getOrDefault(false)
    /** O estilo da Samsung vem como número ou como texto. */
    @Suppress("DEPRECATION")
    private fun estilo(x: Bundle): Int = when (val v = runCatching { x.get(SAMSUNG + "style") }.getOrNull()) { is Number -> v.toInt(); is String -> v.trim().toIntOrNull() ?: 0; else -> 0 }
    /** Trilha, cores e desenhos que o app mandou. Sem nada disso o item volta como veio. */
    private fun enfeitar(i: Item, n: Notification, x: Bundle, antes: Item?): Item {
        val dp = resources.displayMetrics.density; val oficial = texto(x, Notification.EXTRA_TEMPLATE).endsWith("ProgressStyle")
        fun ic(k: String, lado: Int, a: android.graphics.Bitmap?) = Trilhos.icone(this, x, k, (lado * dp).toInt(), a)
        val (trechos, pontos) = if (oficial) Trilhos.ler(x) else Trilhos.lerSamsung(x) to emptyList()
        val ficha = if (oficial || !x.containsKey(SAMSUNG + "chipIcon")) null else ic(SAMSUNG + "chipIcon", 32, antes?.icone)
        // Trecho em que está, depois a cor da ficha, depois a do app; cinza não diz nada e fica a do ícone.
        val cor = sequenceOf(Trilhos.corEm(trechos, i.progresso), x.getInt(SAMSUNG + "chipBgColor", 0), n.color).filter { it != 0 }.map { c -> Imagem.corViva(IntArray(4) { c or 0xFF000000.toInt() }) }.firstOrNull { it != -1 } ?: i.cor
        return i.copy(cor = cor, trechos = trechos, pontos = pontos, icone = ficha?.takeIf(::colorido) ?: i.icone,
            rastreador = if (oficial) ic("android.progressTrackerIcon", 32, antes?.rastreador) else ic(SAMSUNG + "progressSegments.icon", 32, antes?.rastreador),
            icInicio = if (oficial) ic("android.progressStartIcon", 20, antes?.icInicio) else null, icFim = if (oficial) ic("android.progressEndIcon", 20, antes?.icFim) else null)
    }
    /** Silhueta de uma cor só sumiria no preto no lugar do ícone do app. */
    private fun colorido(b: android.graphics.Bitmap) = runCatching { val px = IntArray(256); android.graphics.Bitmap.createScaledBitmap(b, 16, 16, true).getPixels(px, 0, 16, 0, 0, 16, 16); !Vivos.silhueta(px) }.getOrDefault(false)

    /** Nem todo telefone marca a chamada com a categoria certa. */
    private fun ligacao(s: StatusBarNotification, n: Notification, x: Bundle) = n.category == Notification.CATEGORY_CALL || x.getInt("android.callType", 0) in 1..3 ||
        s.packageName in setOf("com.samsung.android.incallui", "com.samsung.incallui") && n.flags and Notification.FLAG_ONGOING_EVENT != 0 && !n.actions.isNullOrEmpty() ||
        // O Telegram em conversa não manda categoria nem estilo de chamada.
        s.packageName in Leitura.FALAM && n.flags and Notification.FLAG_ONGOING_EVENT != 0 && Leitura.falando(s.packageName, texto(x, Notification.EXTRA_TITLE) + " " + texto(x, Notification.EXTRA_TEXT), nomes(n))
    /** O próprio Android publica muita coisa silenciosa que não é aviso para a pessoa. */
    private val DO_ANDROID = setOf("android", "com.android.systemui", "com.samsung.android.lool", "com.samsung.android.app.cocktailbarservice",
        // Lojas atualizando apps, cópia de segurança, rotinas, tempo de uso, captura de tela e atualização do sistema. Só as silenciosas: as que tocam passam.
        "com.android.vending", "com.google.android.gms", "com.sec.android.app.samsungapps", "com.samsung.android.scloud", "com.samsung.android.app.routines", "com.samsung.android.forest", "com.samsung.android.app.smartcapture", "com.wssyncmldm")
    /** Fixas que a ilha não entendeu: cada uma entra no registro uma vez só, porque um mapa republica a cada segundo. */
    private val estranhas = HashSet<String>()
    private val AVISAM = setOf(Notification.CATEGORY_MESSAGE, Notification.CATEGORY_EMAIL, Notification.CATEGORY_EVENT, Notification.CATEGORY_REMINDER)
    private fun nomes(n: Notification) = n.actions.orEmpty().mapNotNull { it.title?.toString() }
    /** Ligações que ainda não viraram conversa, e a última que saiu tocando: há app que atende com outra notificação. */
    private val esperas = HashMap<String, Ligacao.Espera>(); private var tocou: Triple<String, Long, Ligacao.Espera>? = null
    /** A cópia do Android de uma ligação de app: a chave e o texto dela. */
    private var dupla: Pair<String, String>? = null
    /** Ligações que o app publicou como resumo de grupo. */
    private val resumos = HashSet<String>()
    /** Notificações que já vieram como resumo, mesmo que o Android as tenha soltado do grupo depois. */
    private val foiResumo = HashSet<String>()
    /** O cronômetro do desenho e os botões à vista nele. */
    private fun contador(n: Notification, x: Bundle): Pair<android.widget.Chronometer, List<String>>? {
        @Suppress("DEPRECATION") val telas = listOf(runCatching { androidx.core.os.BundleCompat.getParcelable(x, SAMSUNG + "chronometerRemoteView", android.widget.RemoteViews::class.java) }.getOrNull(), n.contentView, n.bigContentView)
        return telas.firstNotNullOfOrNull { r -> r?.let { runCatching { desenho(it.apply(this, android.widget.FrameLayout(this))) }.getOrNull() } }?.takeIf { it.first.base > 0 }
    }
    /** O tempo do Relógio do Google no Android 17 vem como medida, e não como cronômetro. A escolhida pelo app vale primeiro. */
    private fun metrica(x: Bundle): Bundle? = runCatching { val l = androidx.core.os.BundleCompat.getParcelableArrayList(x, "android.metrics", Bundle::class.java).orEmpty()
        (listOfNotNull(l.getOrNull(x.getInt("android.metrics.criticalIndex", 0))) + l).firstNotNullOfOrNull { m -> m.getBundle("value")?.takeIf { v -> TEMPOS.any(v::containsKey) } } }.getOrNull()
    private val TEMPOS = listOf("zeroTime", "zeroElapsedRealtime", "pausedDuration")
    /**
     * Texto do desenho próprio da notificação. Montar esse desenho é a leitura mais cara daqui e tem de ser na linha principal, que é onde os
     * componentes de outro app esperam nascer: por isso no máximo uma vez por segundo para cada notificação.
     */
    private val letrasDe = HashMap<String, Pair<Long, List<String>>>()
    private fun letras(chave: String, n: Notification): List<String> { val t = android.os.SystemClock.elapsedRealtime()
        letrasDe[chave]?.takeIf { t - it.first < 900 }?.let { return it.second }
        if (letrasDe.size > 40) letrasDe.clear()
        return letras(n).also { letrasDe[chave] = t to it } }
    @Suppress("DEPRECATION")
    private fun letras(n: Notification): List<String> = listOfNotNull(n.contentView, n.bigContentView).firstNotNullOfOrNull { r -> runCatching {
        fun acha(v: android.view.View): List<String> = when { v.visibility != android.view.View.VISIBLE -> emptyList()
            v is android.widget.TextView -> listOf(v.text.toString().trim()); v is android.view.ViewGroup -> (0 until v.childCount).flatMap { acha(v.getChildAt(it)) }; else -> emptyList() }
        acha(r.apply(this, android.widget.FrameLayout(this))).filter { it.length > 1 }.distinct().take(2) }.getOrNull()?.ifEmpty { null } }.orEmpty()
    private fun texto(x: Bundle, k: String) = x.getCharSequence(k)?.let { if (it.length > 1500) it.subSequence(0, 1500) else it }?.toString()?.replace('\u00A0', ' ')?.replace('\u202F', ' ')?.trim().orEmpty()
    private fun pend(x: Bundle, k: String) = runCatching { androidx.core.os.BundleCompat.getParcelable(x, k, PendingIntent::class.java) }.getOrNull()
    private fun grande(n: Notification): android.graphics.Bitmap? = runCatching { n.getLargeIcon()?.let(::abrirIcone) }.getOrNull()
    /** Imagem guardada em outro app travaria a ilha enquanto ele não respondesse. */
    private fun abrirIcone(i: Icon) = if (i.type == Icon.TYPE_URI || i.type == Icon.TYPE_URI_ADAPTIVE_BITMAP) null else i.loadDrawable(this)?.let { d -> Imagem.de(d, 160) }
    private fun botoes(n: Notification, max: Int = 3): List<Botao> = n.actions.orEmpty().filter { !it.title.isNullOrBlank() && it.actionIntent != null }.map { a ->
        val e = a.remoteInputs.orEmpty().toList(); Botao(a.title.toString(), a.actionIntent, e.firstOrNull { it.allowFreeFormInput }, e,
            trancado = a.isAuthenticationRequired)
    }.sortedByDescending { it.resposta != null }.take(max)
}

/** Lê o desenho de um relógio. Ele guarda também as peças escondidas do outro estado: vale o cronômetro à vista e, só na falta dele, o escondido. */
internal fun desenho(v: android.view.View): Pair<android.widget.Chronometer, List<String>>? {
    var visto: android.widget.Chronometer? = null; var oculto: android.widget.Chronometer? = null; val botoes = ArrayList<String>()
    fun anda(v: android.view.View, pai: Boolean) { val a = pai && v.visibility == android.view.View.VISIBLE && v.alpha > 0f
        if (v is android.widget.Chronometer) { if (a) visto = visto ?: v else oculto = oculto ?: v }
        else if (a && v.isClickable) ((v as? android.widget.TextView)?.text?.ifBlank { null } ?: v.contentDescription)?.let { botoes += it.toString() }
        if (v is android.view.ViewGroup) for (k in 0 until v.childCount) anda(v.getChildAt(k), a) }
    anda(v, true); return (visto ?: oculto)?.let { it to botoes }
}

/** Dados que a Samsung acrescenta às notificações ao vivo dela. */
internal const val SAMSUNG = "android.ongoingActivityNoti."
