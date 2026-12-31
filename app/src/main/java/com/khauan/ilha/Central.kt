package com.khauan.ilha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.media.session.MediaController
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Estado único da ilha. Tudo chega por aviso do sistema: não existe consulta periódica em lugar nenhum. */
object Central {
    val continuos = MutableStateFlow<Map<String, Item>>(emptyMap())
    val aviso = MutableStateFlow<Item?>(null)
    val preferida = MutableStateFlow<String?>(null)
    /** Um registro por player: música e vídeo podem conviver na pilha. */
    val musicas = MutableStateFlow<Map<String, Musica>>(emptyMap())
    val controles = HashMap<String, MediaController>()
    fun controle(i: Item?) = controles[i?.chave] ?: Regras.emOrdem(continuos.value.values).firstNotNullOfOrNull { controles[it.chave] }
    private val h = Handler(Looper.getMainLooper())
    private val limpar = Runnable { sumir() }
    /** O que a pessoa está com a mão em cima: nada pode trocar ou apagar isso. */
    val aberta: String? get() = IslandService.ativo?.estado?.run { aberto.takeIf { expandida && it.isNotEmpty() } }
    private var ultimoRecado: String? = null
    /** Avisos que chegaram numa hora ruim e esperam a vez. Quem decide é o [Porteiro]. */
    private var fila = emptyList<Porteiro.Espera>()
        set(nova) { for (e in field) if (nova.none { it.i.chave == e.i.chave }) Chegadas.passou(e.i.chave); field = nova }
    private fun tocando() = continuos.value.values.any { it.chamando && it.chave != IslandService.ativo?.estado?.chamadaMenor }

    /** [quieto]: leitura do que já existia, ao ligar ou mudar um ajuste. Não abre nem acende nada. */
    fun por(novo: Item, quieto: Boolean = false) {
        if (!Saude.deixa(novo)) return
        val m = continuos.value; val antes = m[novo.chave]
        val i = Vivos.herdar(antes, novo)
        if (i.concluido) { concluir(i, quieto); return }
        encerradas -= i.chave // a mesma chave com um pedido novo volta a valer
        if (antes == null && Regras.toma(i, m[preferida.value])) preferida.value = null
        if (antes?.tocando != true && Regras.assume(i, m[preferida.value])) preferida.value = null
        continuos.update { it + (i.chave to i) }
        if (aviso.value.let { it != null && it.chave == i.chave && it.tipo == i.tipo }) aviso.value = i
        if (antes != null && !quieto && Vivos.mudouEtapa(antes, i)) mudou(antes, i)
        if (i.tipo == Tipo.VIVO && !i.concluido) aoVivo(antes, i, quieto)
        if (antes?.chamando == true && !i.chamando) soltar() // atendeu: o que esperava aparece
        if (i.chamando && antes?.chamando != true) aviso.value?.takeIf { it.tipo == Tipo.NOTIFICACAO && it.chave != Relogio.FIM && it.chave != aberta && it.chave != i.chave }?.let { // o telefone cobriu a mensagem: ela volta depois
            fila = Porteiro.juntar(fila, Porteiro.Espera(it, Ajustes.atual.duracao, android.os.SystemClock.elapsedRealtime() + Porteiro.validade(it))); fecharAviso()
        }
    }

    // ---- etapas das atividades ao vivo ----
    /** Uma etapa nova. [n] só cresce: cada uma acende a ilha uma vez. */
    data class Etapa(val chave: String, val n: Int, val em: Long, val fim: Boolean)
    /** O texto de antes, para o cartão que abre mostrar a troca. [para] é o texto novo: escondido na tela de bloqueio ele não confere, e o antigo não aparece. */
    class Troca(val de: Item, val para: String, val em: Long)
    val etapa = MutableStateFlow<Etapa?>(null)
    /** Última etapa que já acendeu a ilha. */
    var acendeu = 0
    /** Até onde cada trilha já foi vista andando: ao abrir o cartão o marcador parte daí. Só a linha principal usa. */
    val vistoAte = HashMap<String, Float>()
    val trocas = HashMap<String, Troca>()
    private val passos = HashMap<String, HashSet<String>>(); private val ultimaTroca = HashMap<String, Long>()
    private val encerradas = LinkedHashSet<String>()
    fun encerrada(chave: String) = chave in encerradas
    fun esquecerFim(chave: String) { encerradas -= chave }

    /** Quando cada app publicou pela última vez ao vivo, e a rota que já avisou da próxima curva. */
    private val publicou = HashMap<String, Long>(); private val avisadas = HashMap<String, Boolean>()
    /** A atividade que começa abre uma vez; a rota abre de novo perto de cada curva. Com o próprio app na tela, ou tirada da frente com o dedo, só a pílula anda. */
    private fun aoVivo(antes: Item?, i: Item, quieto: Boolean) {
        val t = android.os.SystemClock.elapsedRealtime(); val faz = publicou.put(i.pacote, t)?.let { t - it }
        // Republicada com outro número não é começo: há app que troca de notificação a cada etapa.
        val comeca = antes == null && (faz == null || faz > 120_000) && i.assunto != Assunto.NENHUM
        val (perto, curva) = if (i.assunto == Assunto.ROTA) Vivos.curva(antes?.titulo, i, avisadas[i.pacote] ?: false) else false to false
        if (i.assunto == Assunto.ROTA) avisadas[i.pacote] = perto
        if (quieto || !comeca && !curva) return
        if (IslandService.ativo?.frente == i.pacote || Escondidas.fora(i, Escondidas.marcas.value)) return
        anunciar(null, i, 5)
    }
    private fun mudou(antes: Item, i: Item) {
        val t = android.os.SystemClock.elapsedRealtime(); val vistos = passos.getOrPut(i.chave) { HashSet() }
        vistos += Vivos.passo(antes); if (vistos.size > 40) vistos.clear()
        if (!vistos.add(Vivos.passo(i))) return // o app foi e voltou no mesmo assunto
        if (i.etapa < 0 && t - (ultimaTroca[i.chave] ?: -20_000L) < 20_000) return // sem etapa conhecida, textos que mudam muito não piscam
        ultimaTroca[i.chave] = t; anunciar(antes, i, 4)
    }
    private fun anunciar(antes: Item?, i: Item, segundos: Int) {
        val t = android.os.SystemClock.elapsedRealtime()
        if (antes != null) { trocas[i.chave] = Troca(antes, i.titulo + "\n" + i.texto, t); Vivos.posicao(antes)?.let { onde -> vistoAte.getOrPut(i.chave) { onde } } }
        etapa.value = Etapa(i.chave, (etapa.value?.n ?: 0) + 1, t, i.concluido)
        val e = IslandService.ativo?.estado ?: return; val p = Ajustes.atual
        val esconde = e.bloqueado && (i.secreto || i.privado && p.esconderTexto) // abriria um cartão sem nada para ler
        val livre = aviso.value == null && !e.expandida && !e.deitado && !e.cheia && continuos.value.values.none { it.chamando }
        if (p.abrirEtapa && livre && !esconde) avisar(i, segundos)
    }
    /** Mostra o certo por 5 segundos e tira a atividade da ilha, mesmo que o app deixe a notificação lá. */
    private fun concluir(i: Item, quieto: Boolean) {
        if (i.chave in encerradas) return
        encerradas += i.chave; if (encerradas.size > 60) encerradas.remove(encerradas.first())
        val antes = continuos.value[i.chave]
        if (quieto) { tirar(i.chave); return }
        val fim = i.copy(curto = "", base = 0, progresso = if ((antes ?: i).progresso != null) 1f else null, botoes = emptyList())
        continuos.update { it + (i.chave to fim) }
        if (aviso.value?.chave == i.chave) aviso.value = fim
        anunciar(antes, fim, 8) // quem fecha é o [encerrar], de uma vez, sem passar pela pílula
        h.postDelayed({ encerrar(i.chave) }, 5000)
    }
    private fun encerrar(ch: String) {
        if (continuos.value[ch]?.concluido != true) return
        if (aberta == ch) h.postDelayed({ encerrar(ch) }, 5000) else tirar(ch)
    }

    /** Só a notificação mais recente fica na pilha, além da que estiver aberta. */
    fun guardar(novo: Item) { val i = Saude.simples(novo); if (!Saude.deixa(i)) return; ultimoRecado = i.chave; continuos.update { Regras.ficam(it, null, aberta, rascunhos()) + (i.chave to i.copy(tipo = Tipo.RECADO)) } }
    private fun rascunhos(): Set<String> = IslandService.ativo?.estado?.rascunhos?.keys?.toSet().orEmpty()
    /** O app corrigiu ou completou uma notificação que já está na ilha. */
    fun refrescar(novo: Item) { val i = Saude.simples(novo)
        if (continuos.value[i.chave]?.tipo == Tipo.RECADO) continuos.update { it + (i.chave to i.copy(tipo = Tipo.RECADO)) }
        if (aviso.value?.chave == i.chave) aviso.value = i
        fila = fila.map { if (it.i.chave == i.chave) it.copy(i = i) else it }
    }
    /** Saiu da barra: se o app a republicou com outro número, a escolha e o cartão aberto passam para a nova. */
    fun sair(chave: String, novas: Set<String>) {
        Regras.herdeiro(continuos.value, chave, novas)?.let { n -> if (preferida.value == chave) preferida.value = n; if (aberta == chave) IslandService.ativo?.let { it.estado.aberto = n } }
        tirar(chave)
    }
    fun tirar(chave: String) {
        vistoAte -= chave; trocas -= chave; passos -= chave; ultimaTroca -= chave; Escondidas.esquecer(chave); Entradas.esquecer(chave)
        val tocava = continuos.value[chave]?.chamando == true; continuos.update { if (chave in it) it - chave else it }
        if (preferida.value == chave) preferida.value = null; if (retida?.chave == chave) retida = null
        if (tocava) IslandService.ativo?.estado?.let { if (it.chamadaMenor == chave) it.chamadaMenor = null } // a próxima com o mesmo número toca grande, mesmo com a tela apagada
        if (fila.isNotEmpty()) fila = fila.filter { it.i.chave != chave }
        if (aviso.value?.chave == chave) fecharAviso() else if (tocava) soltar()
    }
    fun avisar(novo: Item, segundos: Int = Ajustes.atual.duracao) {
        val i = Saude.simples(novo)
        if (!Saude.deixa(i)) { if (i.tipo == Tipo.NOTIFICACAO && i.chave.startsWith("n:")) { retida = i; Chegadas.muda(i.chave, Chegadas.SEGURO) }; return }
        val s = IslandService.ativo ?: return; val e = s.estado
        val ocupada = e.expandida && e.aberto != i.chave; val t = android.os.SystemClock.elapsedRealtime()
        when (Porteiro.decidir(i, aviso.value, t - surgiu, ocupada, tocando())) {
            Porteiro.Vez.FORA -> return
            Porteiro.Vez.ESPERA -> { fila = Porteiro.juntar(fila, Porteiro.Espera(i, segundos, t + Porteiro.validade(i))); Chegadas.muda(i.chave, Chegadas.ESPERA); return }
            Porteiro.Vez.ENTRA -> {}
        }
        fila = fila.filter { it.i.chave != i.chave } // a versão antiga não volta depois desta
        if (aviso.value?.chave != i.chave) surgiu = t
        h.removeCallbacks(limpar); aviso.value = i; vence = t + segundos * 1000L
        if (i.chave == Relogio.FIM && ocupada) s.recolher() // o alarme está tocando: tem de aparecer; com ele já no lugar, quem espera continua na fila
        if (i.chave != aberta) h.postDelayed(limpar, segundos * 1000L)
        if (Porteiro.mensagem(i)) s.conferirAviso(i.chave)
    }
    private var vence = 0L; private var surgiu = 0L
    /** A última mensagem que chegou no modo seguro: aparece quando ele acaba, em vez de se perder. */
    var retida: Item? = null; private set
    fun voltou() { val i = retida ?: return; retida = null; val p = Ajustes.atual; if (!p.notificacoes || i.pacote in p.semAviso || i.pacote in p.soVivos) return; if (p.guardar) guardar(i); avisar(i) }
    /** A pessoa apertou um botão para ver agora: o que estava na ilha e o que esperava dão lugar. Só uma chamada ou um despertador tocando continua na frente. */
    private fun darVez() { if (tocando()) return; fila = emptyList(); IslandService.ativo?.recolher(); if (aviso.value != null) fecharAviso() }
    /** Aviso pedido por um botão do app: aparece na hora, no lugar do anterior, sem passar pela fila. */
    fun testar(i: Item, segundos: Int = Ajustes.atual.duracao) { darVez(); avisar(i, segundos) }
    /** O mesmo para uma atividade contínua, que já existe ou vai nascer em seguida: vem para a frente, mesmo que estivesse escondida ou atrás de outra. */
    fun trazer(chave: String) { darVez(); Escondidas.esquecer(chave); preferida.value = chave }
    /** O contador de cima para com o celular dormindo: ao acender, carga ou som de horas atrás não vale mais. Mensagem continua valendo. */
    fun vencer() { val a = aviso.value ?: return
        // Chegou com a tela apagada e ninguém viu: conta o tempo de novo, senão o cartão fecharia assim que a tela acende.
        if (!Chegadas.vista(a.chave)) { if (a.chave != aberta) { vence = android.os.SystemClock.elapsedRealtime() + Ajustes.atual.duracao * 1000L; largarAviso() }; IslandService.ativo?.conferirAviso(a.chave) }
        else if (a.tipo != Tipo.NOTIFICACAO && a.chave != aberta && android.os.SystemClock.elapsedRealtime() > vence) sumir() }
    fun segurarAviso() = h.removeCallbacks(limpar)
    /** O dedo saiu do aviso sem abrir: o tempo dele continua, com pelo menos um segundo. */
    fun largarAviso() { val a = aviso.value ?: return; if (a.chave == aberta) return; h.removeCallbacks(limpar); h.postDelayed(limpar, (vence - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(1_000)) }
    private fun sumir() { h.removeCallbacks(limpar); val a = aviso.value; aviso.value = null; if (a?.chave == Relogio.FIM) { IslandService.ativo?.let(Relogio::calar) }; soltar() }
    /** O próximo da fila, se a ilha estiver livre. Chamado quando um aviso, um cartão ou uma chamada termina. */
    fun soltar() {
        if (fila.isEmpty() || aviso.value != null || IslandService.ativo?.estado?.expandida != false || tocando()) return
        val (e, resto) = Porteiro.proximo(fila, android.os.SystemClock.elapsedRealtime()); fila = resto; if (e != null) avisar(e.i, e.segundos)
    }
    fun esquecerFila() { fila = emptyList() }
    /** A tela apagou: sinal do sistema não interessa mais, mensagem que ninguém viu sim. */
    fun soMensagens() { fila = fila.filter { Porteiro.mensagem(it.i) } }
    fun fecharAviso() = sumir()
    /** Ao fechar o cartão: sobra só o último recado, e o aviso que esperou a vez aparece. */
    fun arrumar(fechou: String) {
        fila = fila.filter { it.i.chave != fechou } // acabou de ser lida
        if (aviso.value?.chave == fechou) sumir()
        if (continuos.value.values.count { it.tipo == Tipo.RECADO } > 1) continuos.update { Regras.ficam(it, ultimoRecado, null, rascunhos()) }
        soltar()
    }
    /** Um recado escolhido com o dedo vale até a tela apagar. */
    fun esquecerEscolha() { if (continuos.value[preferida.value].let { it == null || it.tipo == Tipo.RECADO }) preferida.value = null } // nulo: outra mensagem já tomou o lugar dele
}

object Imagem {
    fun de(d: Drawable?, lado: Int = 128): Bitmap? = d?.let {
        runCatching { Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888).also { b -> it.setBounds(0, 0, lado, lado); it.draw(Canvas(b)) } }.getOrNull()
    }
    fun reduzir(b: Bitmap?, lado: Int = 256): Bitmap? = b?.let {
        runCatching {
            val soft = if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
            val f = lado.toFloat() / maxOf(soft.width, soft.height)
            if (f >= 1f) soft else Bitmap.createScaledBitmap(soft, (soft.width * f).toInt().coerceAtLeast(1), (soft.height * f).toInt().coerceAtLeast(1), true)
        }.getOrNull()
    }
    private val icones = object : android.util.LruCache<String, Bitmap>(40) {}
    /** A tela de ajustes enche a memória de ícones; ao sair ficam só os últimos usados. */
    fun aliviar() = icones.trimToSize(8)
    fun app(c: Context, pacote: String): Bitmap? = icones.get(pacote) ?: runCatching { de(c.packageManager.getApplicationIcon(pacote)) }.getOrNull()?.also { icones.put(pacote, it) }
    private val nomes = android.util.LruCache<String, String>(80); private val cores = android.util.LruCache<String, Int>(80)
    fun nome(c: Context, pacote: String): String = nomes.get(pacote) ?: runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(pacote, 0)).toString() } }.getOrDefault("").also { if (it.isNotEmpty()) nomes.put(pacote, it) }
    fun corDoApp(c: Context, pacote: String): Int = cores.get(pacote) ?: cor(app(c, pacote)).also { cores.put(pacote, it) }

    /** Cor mais viva da imagem, clareada até ficar legível sobre o preto. */
    fun cor(b: Bitmap?): Int {
        if (b == null) return Color.WHITE
        val p = runCatching { Bitmap.createScaledBitmap(b, 16, 16, true) }.getOrNull() ?: return Color.WHITE
        val px = IntArray(256); p.getPixels(px, 0, 16, 0, 0, 16, 16)
        return corViva(px)
    }
    fun corViva(px: IntArray): Int {
        val hsv = FloatArray(3); val peso = FloatArray(12); val soma = Array(12) { FloatArray(3) }
        for (c in px) {
            if (Color.alpha(c) < 128) continue
            Color.colorToHSV(c, hsv)
            val w = hsv[1] * hsv[1] * hsv[2]; val k = (hsv[0] / 30f).toInt().coerceIn(0, 11)
            peso[k] += w; for (j in 0..2) soma[k][j] += hsv[j] * w
        }
        val k = peso.indices.maxBy { peso[it] }
        if (peso[k] < 2f) return Color.WHITE
        return Trilhos.legivel(Color.HSVToColor(floatArrayOf(soma[k][0] / peso[k], (soma[k][1] / peso[k]).coerceAtMost(.75f), (soma[k][2] / peso[k]).coerceAtLeast(.85f))), .175) // o azul é escuro mesmo com brilho alto
    }
}
