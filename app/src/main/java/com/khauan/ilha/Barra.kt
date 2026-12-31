package com.khauan.ilha

import kotlin.math.abs

/** Regras puras da medição da barra e da tela cheia: nada aqui toca no Android, para dar para testar sequências inteiras sem aparelho. */
object Barra {
    /** Números para a tela Saúde e para o diagnóstico. Só contagem e tempo, nunca conteúdo. Escrito na linha principal. */
    object Medidas {
        /** Do aviso do sistema até a pílula ter o tamanho novo, em ms, na última vez que ela mudou; zero antes da primeira. */
        @Volatile var adaptacaoMs = 0L; private set
        @Volatile var encolherMs = 0L; private set
        @Volatile var crescerMs = 0L; private set
        @Volatile var leituras = 0; private set
        @Volatile var duracaoMs = 0L; private set
        @Volatile var maiorMs = 0L; private set
        @Volatile var vazias = 0; private set
        /** Avisos que pediram uma leitura e avisos que não diziam nada sobre o espaço livre. */
        @Volatile var uteis = 0; internal set
        @Volatile var inuteis = 0; internal set
        @Volatile var surdez = 0; internal set
        fun leu(ms: Long, vazia: Boolean) { leituras++; duracaoMs = ms; maiorMs = maxOf(maiorMs, ms); if (vazia) vazias++ }
        fun adaptou(ms: Long, encolheu: Boolean) { adaptacaoMs = ms; if (encolheu) encolherMs = ms else crescerMs = ms }
        fun resumo() = "leituras=$leituras vazias=$vazias ultima=${duracaoMs}ms maior=${maiorMs}ms adaptou=${adaptacaoMs}ms encolher=${encolherMs}ms crescer=${crescerMs}ms uteis=$uteis inuteis=$inuteis surdez=$surdez"
    }

    /** Uma peça vista na barra: só tipo, posição em dp e, no diagnóstico, o nome técnico dela. */
    data class Peca(val tipo: String, val e: Int, val d: Int, val oculta: Boolean = false, val id: String = "")
    fun texto(l: List<Peca>) = l.joinToString("  ") { "${it.tipo}${if (it.id.isEmpty()) "" else "#" + it.id} ${it.e}-${it.d}${if (it.oculta) " oculto" else ""}" }
    /** O nome de uma ficha pode ser a chave da notificação, que traz dado da pessoa: esses ficam de fora. */
    fun nomeTecnico(id: String?) = id?.substringAfterLast('/')?.takeIf { n -> n.length <= 48 && n.all { it.isLetterOrDigit() && it.code < 128 || it == '_' } }.orEmpty()

    /** Janela do sistema larga e perto do topo que não é a barra: aviso flutuante ou cortina. Com ela, a barra parece mais vazia do que é. */
    fun cobre(topo: Int, largura: Int, altura: Int, tela: Int, faixa: Int) = topo < faixa * 2 && altura > faixa && largura >= tela * .48f

    /**
     * A barra na lista de janelas do sistema, cada uma com topo, largura e altura. Nulo quando não dá para saber: um aviso flutuante de ponta a
     * ponta cobre a barra, e o Android tira da lista o que está todo coberto. Isso não é tela cheia.
     */
    fun naLista(js: List<Triple<Int, Int, Int>>, tela: Int, faixa: Int): Boolean? =
        if (js.any { (t, l, a) -> Regras.ehBarra(t, l, a, tela, faixa) }) true else if (js.any { (t, l, a) -> t <= 0 && l >= tela && a > faixa }) null else false

    /** O que há do sistema por cima do topo da tela, cada janela com topo, largura, altura e se tem o foco. */
    enum class Capa { NADA, AVISO, CORTINA, CORTINA_EM_USO }
    fun capa(js: List<Pair<Triple<Int, Int, Int>, Boolean>>, tela: Int, alto: Int, faixa: Int) = js.maxOfOrNull { (j, foco) -> val (t, l, a) = j
        if (l >= tela && a > alto / 2) (if (foco) Capa.CORTINA_EM_USO else Capa.CORTINA) else if (cobre(t, l, a, tela, faixa)) Capa.AVISO else Capa.NADA } ?: Capa.NADA
}

/**
 * Decide se a ilha some em tela cheia. Uma regra e um relógio:
 * some só com prova (o app escondeu a barra E ela saiu da lista de janelas, ou é app de vídeo e jogo); volta quando a barra está mesmo à vista;
 * e, com a barra na lista ou o sistema dizendo que ela está à vista, fica escondida por no máximo [LIMITE] sem prova. A exceção é a cortina em uso.
 */
class Sumico {
    private var desde = -1L; private var visto = 0L; private var era = false
    /** Em quantos ms vale perguntar de novo; zero quando os avisos do sistema bastam. */
    var espera = 0L; private set
    /**
     * Verdadeiro para sumir, falso para aparecer, nulo para ficar como está. [barra] é o que o app da frente pediu: puxar a barra no meio do jogo
     * continua valendo como escondida. [lista] é o que as janelas mostram, nulo quando algo cobre a barra. [video] nulo: ainda não se sabe que app é.
     */
    fun avaliar(agora: Long, ja: Boolean, barra: Boolean, sumir: Boolean, emVideos: Boolean, bloqueado: Boolean, lista: () -> Boolean?, capa: () -> Barra.Capa, video: () -> Boolean?): Boolean? {
        espera = 0L; if (ja != era) { era = ja; desde = -1L }
        if (!barra && sumir) return when {
            bloqueado && capa() >= Barra.Capa.CORTINA -> prova(false) // é a própria tela de bloqueio; só vale um app aberto por cima, como a câmera
            else -> when (lista()) { false -> prova(true); null -> ja; true -> duvida(agora, ja) } // na lista: barra puxada, ou ainda saindo
        }
        val v = if (!bloqueado && emVideos) video() else false
        if (v == true) return prova(true)
        if (!ja || bloqueado) return v
        // Cortina e aviso flutuante fazem o sistema mostrar a barra, mas o jogo continua embaixo.
        return when (capa()) { Barra.Capa.CORTINA_EM_USO -> prova(null); Barra.Capa.NADA -> if (v == null) duvida(agora, true) else prova(false); else -> duvida(agora, true) }
    }
    private fun prova(r: Boolean?): Boolean? { desde = -1L; return r }
    private fun duvida(agora: Long, ja: Boolean): Boolean? {
        if (desde < 0 || agora - visto > LIMITE + 2000) desde = agora
        visto = agora; val foi = agora - desde
        // À vista, o aviso de que a barra saiu da lista resolve; as duas perguntas são só para o caso de ele não vir.
        espera = if (ja) (LIMITE - foi).coerceAtLeast(0) else if (foi < 500) 600L - foi else if (foi < 2500) 3000L - foi else if (foi < 7500) LIMITE - foi else 0L
        return if (!ja) false else if (foi >= LIMITE) false else null
    }
    companion object { const val LIMITE = 8_000L }
}

/** Uma borda livre da barra: aperta na hora; só afrouxa se o mesmo espaço continuar livre por um tempo. */
class Borda(private val esquerda: Boolean) {
    private var cand = Float.NaN; private var desde = 0L; private var cresceuEm = -100_000L; private var teima = 0; private var exige = NORMAL
    val pendente get() = !cand.isNaN()
    fun zerar() { cand = Float.NaN }
    /** Quanto falta, em ms, para o espaço em observação valer. */
    fun falta(agora: Long) = if (pendente) (desde + exige - agora).coerceAtLeast(0) else 0L
    fun quer(atual: Float, lido: Float) = (if (esquerda) atual - lido else lido - atual) > 4f
    /** [vazio]: não achou nada desse lado, o que quase sempre é a barra pela metade; espera mais. [segura]: por enquanto não cresce. */
    fun avaliar(atual: Float, lido: Float, agora: Long, primeira: Boolean, vazio: Boolean, segura: Boolean = false): Float {
        if (primeira) { zerar(); return lido }
        val aperto = if (esquerda) lido - atual else atual - lido
        if (aperto > 1f) {
            // Cresceu e logo teve de voltar, várias vezes: é uma contagem mudando de largura. Cada vez exige mais calma antes de crescer.
            val t = agora - cresceuEm; teima = if (t < 3000) minOf(teima + 1, 5) else if (t > 15_000) 0 else teima
            zerar(); return lido
        }
        if (segura || !quer(atual, lido)) { zerar(); return atual }
        val espera = (if (vazio) VAZIO else NORMAL) + 1000L * (teima - 1).coerceAtLeast(0)
        // Uma observação interrompida (tela cheia, app sem ilha) não prova que o espaço ficou livre esse tempo todo.
        if (!pendente || abs(lido - cand) > 1.5f || agora - desde > exige + 2000) { cand = lido; desde = agora; exige = espera; return atual }
        cand = if (esquerda) maxOf(cand, lido) else minOf(cand, lido); exige = maxOf(exige, espera)
        return if (agora - desde < exige) atual else cand.also { zerar(); cresceuEm = agora }
    }
    companion object { const val NORMAL = 350L; const val VAZIO = 1200L }
}

/** Uma leitura pronta para decidir: bordas livres em dp, lados em que nada apareceu e se há algo do sistema por cima da barra. */
data class Lida(val esq: Float, val dir: Float, val vazioE: Boolean = false, val vazioD: Boolean = false, val coberta: Boolean = false)

/** [espera] é em quantos ms vale ler de novo; zero quando está tudo resolvido. */
data class Decisao(val esq: Float, val dir: Float, val valeu: Boolean, val espera: Long)

/** Decide o tamanho a partir das leituras: encolher é na hora, crescer é com calma. */
class Medidor {
    private val esq = Borda(true); private val dir = Borda(false)
    private var anterior: Lida? = null; private var seguraAte = 0L; private var cobertaDesde = -1L; private var cobertaVista = 0L
    fun zerar() { esq.zerar(); dir.zerar(); anterior = null; cobertaDesde = -1L }
    /** Por [ms] a barra pode estar vazia só de passagem: aviso flutuante, carregador, ficha de microfone. Encolher continua valendo. */
    fun segurar(agora: Long, ms: Long) { seguraAte = maxOf(seguraAte, agora + ms) }
    /** [primeira]: ainda não há medida desta barra. [trava]: na tela de bloqueio, depois da primeira medida, só aperta. */
    fun avaliar(l: Lida, e: Float, d: Float, agora: Long, primeira: Boolean, trava: Boolean): Decisao {
        if (!l.coberta) cobertaDesde = -1L else { if (cobertaDesde < 0 || agora - cobertaVista > COBERTA + 2000) cobertaDesde = agora; cobertaVista = agora }
        var v = l
        if (primeira && (trava || l.vazioE || l.vazioD || l.coberta)) {
            val a = anterior
            if (a == null || abs(a.esq - l.esq) > 3f || abs(a.dir - l.dir) > 3f) { anterior = l; return Decisao(e, d, false, 120) }
            v = l.copy(esq = maxOf(a.esq, l.esq), dir = minOf(a.dir, l.dir))
        }
        anterior = null
        // Uma janela do sistema esquecida no topo não pode prender a ilha pequena para sempre: depois de 10 s ela deixa de contar.
        val coberta = l.coberta && agora - cobertaDesde < COBERTA; val segura = trava || coberta || agora < seguraAte
        val ne = esq.avaliar(e, v.esq, agora, primeira, v.vazioE, segura); val nd = dir.avaliar(d, v.dir, agora, primeira, v.vazioD, segura)
        val falta = maxOf(esq.falta(agora), dir.falta(agora))
        val espera = when {
            trava -> 0L
            // No meio do caminho lê mais uma vez: a barra anda sem avisar em algumas animações.
            esq.pendente || dir.pendente -> (if (falta > 200) falta / 2 else falta) + 5
            segura && !primeira && (esq.quer(ne, v.esq) || dir.quer(nd, v.dir)) -> maxOf(seguraAte, if (coberta) cobertaDesde + COBERTA else 0L) - agora + 30
            else -> 0L
        }
        return Decisao(ne, nd, true, espera)
    }
    private companion object { const val COBERTA = 10_000L }
}

/** Guarda só o último pedido. A linha principal pede; quem grava lê [alvo] na hora de gravar, e por isso nunca põe um pedido velho por cima de um novo. */
class Ultimo<T : Any> {
    @Volatile var alvo: T? = null; private set
    /** Verdadeiro quando há o que gravar. */
    fun pede(novo: T): Boolean { if (novo == alvo) return false; alvo = novo; return true }
    /** Não deu: o mesmo pedido volta a valer como novo. Se já veio outro, a falha do antigo não importa. */
    fun falhou(a: T) { if (alvo === a) alvo = null }
}

/** O freio da escuta: algo que se mexe sem parar na barra não vira leitura sem parar. */
class Freio {
    private var iguais = 0; private var inuteis = 0; private var desde = 0L
    /** Leituras seguidas que não mudaram nada; muitas, em pouco tempo, espaçam as próximas. */
    val cansado get() = iguais > 15
    fun leu(mudou: Boolean) { iguais = if (mudou) 0 else iguais + 1 }
    fun soltar() { iguais = 0 }
    /** Quanto esperar antes da próxima leitura. */
    fun falta(agora: Long, lidaEm: Long): Long { if (agora - lidaEm > 10_000) iguais = 0; return ((if (iguais > 45) 2500L else if (cansado) 1500L else 30L) - (agora - lidaEm)).coerceAtLeast(0) }
    /** Conta um aviso que não serviu; verdadeiro quando foram tantos que vale parar de ouvir por uns segundos. */
    fun inutil(agora: Long): Boolean {
        if (agora - desde > 5_000) { desde = agora; inuteis = 0 }
        return (++inuteis > 40).also { if (it) inuteis = 0 }
    }
}
