package com.khauan.ilha

import android.app.PendingIntent
import android.app.RemoteInput
import android.graphics.Bitmap

enum class Tipo(val prioridade: Int) {
    CHAMADA(100), ALARME(95), TIMER(80), CRONOMETRO(75), VIVO(70), GRAVACAO(65), PROGRESSO(60), MUSICA(50), LANTERNA(20), RECADO(10),
    NOTIFICACAO(0), CARGA(0), FRACA(0), FONE(0), SOM(0), DESBLOQUEIO(0), APARELHO(0), FOCO(0), REDE(0)
}

data class Botao(val texto: String, val intent: PendingIntent?, val resposta: RemoteInput? = null, val entradas: List<RemoteInput> = emptyList(),
    val tom: Tom = Tom.NEUTRO,
    /** O app pede confirmação: com o celular bloqueado, só depois da senha. */
    val trancado: Boolean = false)
enum class Tom { NEUTRO, SIM, NAO }

/** O que uma atividade ao vivo acompanha. Decide o cartão; NENHUM usa o cartão comum. */
enum class Assunto { NENHUM, ENTREGA, ENCOMENDA, CORRIDA, ROTA, DOWNLOAD }

/** Um pedaço colorido da trilha, de 0 a 1. Cor zero usa a cor da atividade. */
data class Trecho(val ini: Float, val fim: Float, val cor: Int = 0)
/** Um número que o app quer mostrar: "Ritmo" "5:12 /km". */
data class Medida(val rotulo: String, val valor: String)

data class Item(
    val chave: String, val tipo: Tipo, val titulo: String = "", val texto: String = "", val pacote: String = "", val nomeApp: String = "",
    val icone: Bitmap? = null, val capa: Bitmap? = null, val cor: Int = 0xFFFFFFFF.toInt(),
    val curto: String = "",
    /** Relógio de parede (ms) em que a contagem começou, ou termina quando [regressiva]. */
    val base: Long = 0, val regressiva: Boolean = false, val pausadoEm: Long = -1, val total: Long = 0,
    val progresso: Float? = null, val valor: Int = 0, val tocando: Boolean = false,
    val botoes: List<Botao> = emptyList(), val abrir: PendingIntent? = null, val chamando: Boolean = false, val privado: Boolean = false,
    /** O app pediu para nem aparecer com a tela bloqueada. */
    val secreto: Boolean = false,
    /** Some da barra quando é aberta, como o app pediu. */
    val some: Boolean = false,
    /** Qual animação 3D mostrar quando o aviso é de um aparelho que conectou. */
    val modelo: String = "",
    val assunto: Assunto = Assunto.NENHUM,
    /** Etapa atual, a partir de 0, de um total de [etapas]. -1 quando o texto do app não diz. */
    val etapa: Int = -1, val etapas: Int = 0,
    /** Onde a trilha é cortada, de 0 a 1, quando o app informa os trechos. */
    val marcos: List<Float> = emptyList(),
    /** Linha de chegada da navegação: hora, tempo e distância que faltam. */
    val chegada: String = "",
    val concluido: Boolean = false,
    /** Trilha de verdade, quando o app a informa: trechos com cor, pontos de parada e o desenho que anda sobre ela. */
    val trechos: List<Trecho> = emptyList(), val pontos: List<Trecho> = emptyList(), val rastreador: Bitmap? = null,
    val icInicio: Bitmap? = null, val icFim: Bitmap? = null,
    val medidas: List<Medida> = emptyList(),
    /** Quando a atividade começou a valer (relógio desde o boot). Entre iguais, a mais nova vem primeiro; não muda a cada atualização. */
    val vez: Long = 0,
    /** Identidade da faixa: o título pode mudar no meio da música, em rádio e em player com letra. */
    val faixa: String = "",
    /** Texto que o próprio app liberou para a tela bloqueada. */
    val publico: String = "",
    /** O entregador ou o motorista já está esperando a pessoa. */
    val naPorta: Boolean = false,
    /** A previsão ou o andamento saiu da frase, e não dos dados: some junto com ela na tela bloqueada, e a previsão vence. */
    val dito: Boolean = false,
    /** Música: carregando, sem som saindo. O botão continua sendo o de pausar. */
    val espera: Boolean = false,
    /** As últimas mensagens, para o cartão que a pessoa abre; [grupo] é o nome da conversa quando há mais gente nela. */
    val conversa: List<Fala> = emptyList(), val grupo: String = "",
    /** Respostas que o Android sugeriu. */
    val sugestoes: List<String> = emptyList(),
    /** A barra deixa tirar esta notificação. */
    val limpavel: Boolean = false,
) {
    val soa get() = tocando && !espera
    /** Versão para a tela bloqueada: diz qual é o app e, do conteúdo, só o que ele mesmo liberou. Chamadas e música não são privadas. */
    fun visto(): Item = if (!privado) this else copy(titulo = nomeApp, texto = publico.ifEmpty { if (tipo == Tipo.NOTIFICACAO || tipo == Tipo.RECADO) tr("Nova notificação", "New notification") else tr("Em andamento", "In progress") },
        capa = null, curto = "", chegada = "", botoes = emptyList(), medidas = emptyList(), rastreador = null, icInicio = null, icFim = null,
        base = if (dito) 0 else base, progresso = if (dito) null else progresso,
        conversa = emptyList(), grupo = "", sugestoes = emptyList())
}

/** O que já foi mostrado de uma notificação. [hora] é a da última mensagem, quando o app informa a conversa. */
data class Vista(val marca: Int, val hora: Long = 0, val minha: Boolean = false,
    /** Uma marca por mensagem da conversa (hora e quem), na ordem do app. */ val falas: List<Int> = emptyList(),
    /** Quando o app publicou. */ val em: Long = 0,
    /** Saiu da barra: se voltar, o Android a trata como nova. */ val saiu: Boolean = false,
    /** Hora que o app escreveu na notificação ("when"); sobrevive à censura do Android. Zero quando não serve para comparar. */ val quando: Long = 0,
    /** O Android trocou o conteúdo por um aviso: a [hora] é a da troca, refeita a cada entrega, e não a da mensagem. */ val oculta: Boolean = false,
    /** Este app já repôs a notificação sem mexer em [quando]: hora diferente é mensagem nova. */ val firme: Boolean = false) {
    /** A hora da mensagem que dá para confiar, ou zero. */
    val certa get() = if (oculta) quando else hora
}

data class Musica(val posicao: Long = 0, val duracao: Long = 0, val em: Long = 0, val vel: Float = 1f, val tocando: Boolean = false, val podeBuscar: Boolean = false,
    /** Ações do player (bits de PlaybackState). */ val acoes: Long = 0,
    /** Muda quando as ações próprias do player mudam, como ao curtir. */ val marca: String = "",
    /** Volume do aparelho remoto, de 0 a 1; negativo quando o som é local. */ val volume: Float = -1f,
    /** Lugares que o player quer vazios: 1 anterior, 2 próxima. */ val guarda: Int = 0) {
    fun agora(elapsed: Long): Long {
        val p = if (tocando && em > 0) posicao + ((elapsed - em) * vel).toLong() else posicao
        return if (duracao > 0) p.coerceIn(0, duracao) else p.coerceAtLeast(0)
    }
}

/** A pilha: quem está na ilha e quem vem de cada lado ao deslizar. Com duas atividades, só existe a próxima. */
data class Arranjo(val principal: Item?, val anterior: Item?, val proxima: Item?, val ordem: List<Item>)

object Regras {
    /** Câmera perto do meio, em dp a partir dele. Em alguns celulares ela fica no canto, onde está o relógio. */
    fun noMeio(x: Float, largura: Float) = kotlin.math.abs(x) <= largura * .2f
    /** Prioridade da pilha; entre dois players, o que está tocando vem antes do pausado. */
    fun emOrdem(itens: Collection<Item>) = itens.sortedWith(compareByDescending<Item> { it.tipo.prioridade * 4 + (if (it.chamando) 2 else 0) + if (it.tocando) 1 else 0 }.thenByDescending { it.vez }.thenBy { it.chave })
    /** Os riscos à direita da pílula: as próximas atividades, na ordem em que o deslize leva até elas, sem passar de [cabe]. */
    fun riscos(ordem: List<Item>, atual: String?, cabe: Int): List<Item> {
        val k = ordem.indexOfFirst { it.chave == atual }
        return if (k < 0) emptyList() else List(minOf(ordem.size - 1, cabe).coerceAtLeast(0)) { ordem[(k + 1 + it) % ordem.size] }
    }
    /** Bordas livres da barra de status em volta de [centro]: onde acaba o que está à esquerda e onde começa o que está à direita. */
    fun livre(icones: List<Pair<Int, Int>>, centro: Int, tela: Int): Pair<Int, Int> {
        val uteis = icones.filter { (e, d) -> d > e && d - e < tela * .48f && (d <= centro || e >= centro) }
        return (uteis.filter { it.second <= centro }.maxOfOrNull { it.second } ?: 0) to (uteis.filter { it.first >= centro }.minOfOrNull { it.first } ?: tela)
    }
    /**
     * Encaixa a pílula entre [esq] e [dir], os espaços livres de cada lado da câmera, com os [riscos] pendurados à direita. Devolve a
     * largura e quanto o centro dela sai da câmera. Esse desvio depende só da barra, nunca do que está na ilha: trocar de atividade,
     * tocar ou receber um aviso muda a largura por igual dos dois lados, e a pílula não anda. [minimo] é a menor metade que serve a todos.
     */
    fun encaixe(esq: Float, dir: Float, natural: Float, minimo: Float, riscos: Float): Pair<Float, Float> {
        val c = desvio(esq, dir, minimo)
        if (esq + dir < MENOR) return (esq + dir).coerceAtLeast(28f) to c // barra lotada dos dois lados: só o contorno da câmera
        return minOf(natural, 2 * minOf(esq + c, maxOf(dir - riscos - c, MENOR / 2))).coerceAtLeast(MENOR) to c
    }
    private const val MENOR = 60f
    /** Com pouco espaço de um lado, a pílula vai para o outro só o necessário; sem espaço dos dois, fica no meio do vão. */
    fun desvio(esq: Float, dir: Float, minimo: Float) = when {
        esq + dir < MENOR -> (dir - esq) / 2
        dir < minimo && esq > dir -> -maxOf((minOf(minimo, esq) - dir) / 2, MENOR / 2 - dir)
        esq < minimo -> (minOf(minimo, dir) - esq).coerceAtLeast(0f).div(2).coerceAtLeast(MENOR / 2 - esq)
        else -> 0f
    }
    /** Duas leituras seguidas da barra que contam a mesma coisa, sem ligar para os números de uma contagem mudando de largura; vale a mais apertada. */
    fun confirma(a: Pair<Int, Int>?, b: Pair<Int, Int>?, folga: Int): Pair<Int, Int>? =
        if (a == null || b == null || kotlin.math.abs(a.first - b.first) > folga || kotlin.math.abs(a.second - b.second) > folga) null else maxOf(a.first, b.first) to minOf(a.second, b.second)
    /** Um recado só fica na pilha se for o último, se estiver aberto ou se tiver resposta começada. */
    fun ficam(m: Map<String, Item>, ultimo: String?, aberto: String?, rascunhos: Set<String>) = m.filterValues { it.tipo != Tipo.RECADO || it.chave == ultimo || it.chave == aberto || it.chave in rascunhos }
    /** Escolhe quem ocupa a ilha: prioridade da atividade, salvo quando a pessoa trocou com o dedo. Chamada tocando sempre vence. */
    fun arranjar(itens: Collection<Item>, preferida: String?): Arranjo {
        val ordem = emOrdem(itens)
        val topo = ordem.firstOrNull() ?: return Arranjo(null, null, null, ordem)
        val p = if (topo.chamando) topo else ordem.firstOrNull { it.chave == preferida } ?: topo
        val k = ordem.indexOf(p); val n = ordem.size
        return Arranjo(p, if (n > 2) ordem[(k - 1).mod(n)] else null, if (n > 1) ordem[(k + 1) % n] else null, ordem)
    }
    /** O que vale a pena mostrar com o celular deitado. Atividade ao vivo de app fica de fora: dura horas e atrapalha. */
    private val importantes = setOf(Tipo.CHAMADA, Tipo.ALARME, Tipo.TIMER, Tipo.CRONOMETRO)
    /** O que fica na ilha com o celular deitado. A rota entra: no suporte do carro ele fica deitado. */
    fun importa(i: Item) = i.tipo in importantes || i.chamando || i.assunto == Assunto.ROTA
    /** Altura de uma janela que só pode ser a barra de status, e não um aviso flutuante nem a cortina. */
    /** Streaming e vídeo curto que não se declaram como app de vídeo, ou que mantêm a barra de status com o celular em pé. */
    val DE_VIDEO = setOf("com.google.android.youtube", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.kwai.video", "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient",
        "com.disney.disneyplus", "com.globo.globotv", "com.wbd.stream", "com.hbo.hbonow", "tv.twitch.android.app", "com.apple.atve.androidtv.appletv", "com.crunchyroll.crunchyroid", "com.cbs.ca", "com.plexapp.android", "org.videolan.vlc", "com.supercell.brawlstars")
    fun ehBarra(topo: Int, largura: Int, altura: Int, tela: Int, faixa: Int) = topo <= 0 && largura >= tela && altura in 1..faixa
    fun vizinha(itens: Collection<Item>, atual: String?, passo: Int): String? {
        val ordem = emOrdem(itens)
        if (ordem.isEmpty()) return null
        val i = ordem.indexOfFirst { it.chave == atual }.coerceAtLeast(0)
        return ordem[(i + passo).mod(ordem.size)].chave
    }
    /** Decide se uma notificação que chegou é assunto novo ou só o app mexendo na mesma. */
    fun novidade(antes: Vista?, agora: Vista, avisaUmaVez: Boolean, muda: Boolean = false, conversa: Boolean = false): Boolean = when {
        agora.minha -> false
        antes == null -> true
        // Censurada: vale a hora do app. Diferente, para mais ou para menos (chegou atrasada), é mensagem nova; só a mesma hora é a mesma mensagem.
        (antes.oculta || agora.oculta) && antes.quando > 0 && agora.quando > 0 -> agora.quando != antes.quando || !agora.oculta && agora.hora / 1000 > antes.quando / 1000
        agora.hora > 0 && antes.hora > 0 -> agora.hora > antes.hora || trouxeOutra(antes, agora) || (!avisaUmaVez || antes.saiu) && chegouOutra(antes, agora)
        conversa && antes.marca != agora.marca -> true // app de conversa sem a lista de mensagens: texto diferente é mensagem, mesmo pedindo para tocar só uma vez
        conversa && antes.firme && agora.quando > 0 && agora.quando != antes.quando -> true // "ok" e "ok" sem a lista: o app só muda a hora quando chega outra
        avisaUmaVez && !antes.saiu -> false
        else -> antes.marca != agora.marca || !avisaUmaVez && !muda && antes.em > 0 && agora.em - antes.em >= REPETE && // "ok" e "ok": o celular toca de novo
            (conversa || antes.saiu || antes.quando <= 0 || antes.quando != agora.quando) // a mesma hora é o app repondo a mesma; em conversa, na dúvida, abre
    }
    /** O app repôs a notificação e guardou a hora dela. A reposição calada que o próprio Android faz ao agrupar não prova nada sobre o app. */
    fun firmou(antes: Vista, agora: Vista, doAndroid: Boolean) = antes.firme || !doAndroid && antes.quando > 0 && antes.quando == agora.quando && agora.em - antes.em > 2000
    /** Chegou mensagem mais nova e a hora da notificação ficou a mesma: neste app ela não serve para dizer o que é novo. */
    fun horaParada(antes: Vista, agora: Vista) = !antes.oculta && !agora.oculta && !agora.minha && antes.quando > 0 && antes.quando == agora.quando && antes.hora > 0 && agora.hora / 1000 > antes.hora / 1000
    /** Silenciosa que troca o texto no mesmo lugar, como clima e notícia: abre só na primeira. Pedido, e-mail, lembrete e o que dá para responder seguem abrindo. */
    fun soTroca(quieta: Boolean, barra: Boolean, pacote: String, pessoal: Boolean) = quieta && (barra || !pessoal && !deCompra(pacote))
    /** Chaves que o Android diz estarem na barra e que nunca foram entregues. */
    fun faltam(naBarra: Array<String>?, recebidas: Set<String>, buscadas: Set<String>) = naBarra.orEmpty().filter { "n:$it" !in recebidas && it !in buscadas }
    private val CONTAGEM = Regex("^\\d+ (?:nov[ao]s? |new |unread )?(?:mensage(?:m|ns)|mensajes?|messages?|conversas|chats)(?![a-z])[^:]*$")
    /** "WhatsApp | 3 mensagens de 2 conversas": não diz de quem nem o quê. */
    fun soConta(titulo: String, corpo: String, app: String) = (titulo.isEmpty() || titulo == app) && CONTAGEM.matches(Leitura.limpo(corpo))
    val DE_CONVERSA = setOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thunderdog.challegram", "com.instagram.android", "com.facebook.orca", "org.thoughtcrime.securesms", "com.discord",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.Slack", "com.microsoft.teams")
    private val MAPAS = listOf("apps.maps", "waze", "here.app", "sygic", "osmand")
    fun deMapa(p: String) = MAPAS.any { it in p }
    // Tudo sobre o texto sem acento: no Android \w e \b contam letra acentuada, no Java dos testes não.
    private val METROS = Regex("(?<![a-z\\d])\\d+(?:[.,]\\d+)? ?(?:km|m|mi|ft)(?![a-z\\d])")
    /** Só um mapa guiando escreve isto. */
    private val CURVA = Regex("(?<![a-z])(?:vire (?:a|na|no|para|levemente)|mantenha-se|mantenha (?:a|na)|faca (?:o|um) retorno|rotatoria|recalculando|turn (?:left|right)|keep (?:left|right)|rerouting)(?![a-z])")
    /** Pode ser rota ou o app parado: sozinha não basta. */
    private val PALAVRA = Regex("(?<![a-z])(?:vire|siga|continue (?:em|na|no|pela|pelo|por|reto|on|onto|straight)|mantenha|curva|retorno|saida|destino|chegada|navega[a-z]*|turn|head|arrive|arrival)(?![a-z])")
    private val SEM_ROTA = Regex("sem destino|no destination|(?:defina|escolha|informe|digite|set|choose) (?:um |o |seu |a |your )?destin")
    private val OUTRA = Regex("compartilh|sharing|baixando|download|offline|avali|review")
    private val SAIR_ROTA = Regex("^(?:sair|encerrar|parar|exit|stop|end)(?![a-z]).*(?:navega|rota|trajeto|navigation)"); private val SAIR_SO = Regex("^(?:sair|exit)$")
    /** Rota em andamento num app de mapa que não marcou a notificação como navegação nem como ao vivo. [era]: já estava na ilha como rota. */
    fun navegando(texto: String, botoes: List<String>, era: Boolean = false): Boolean { val t = Leitura.limpo(texto); val b = botoes.map(Leitura::limpo)
        if (OUTRA.containsMatchIn(t)) return false
        if (METROS.containsMatchIn(t) || CURVA.containsMatchIn(t) || b.any { SAIR_ROTA.containsMatchIn(it) }) return true
        return listOf(era, b.any { SAIR_SO.matches(it) }, PALAVRA.containsMatchIn(t) && !SEM_ROTA.containsMatchIn(t)).count { it } >= 2 }
    /**
     * A última mensagem da conversa não existia na leitura anterior: é nova, diga o app o que disser sobre tocar. Com hora menor só vale se a última
     * de antes continua na lista (chegou atrasada) ou era da própria pessoa (relógio do celular adiantado); senão aquela foi apagada.
     */
    private fun trouxeOutra(antes: Vista, agora: Vista) = antes.falas.isNotEmpty() && agora.falas.lastOrNull().let { it != null && it !in antes.falas } &&
        (agora.hora >= antes.hora || antes.minha || antes.falas.last() in agora.falas)
    private const val REPETE = 5_000L
    /**
     * Mensagem a mais sem hora maior: duas no mesmo segundo, uma atrasada, ou o relógio de quem respondeu adiantado. A última de antes tem de
     * continuar na lista; se sumiu, foi apagada, e a que sobrou não é nova.
     */
    private fun chegouOutra(antes: Vista, agora: Vista): Boolean { if (!antes.minha && antes.falas.lastOrNull().let { it == null || it !in agora.falas }) return false
        // Mais antiga que todas as conhecidas é a lista do app que andou para trás, como ao apagar uma do meio.
        val tinha = antes.falas.groupingBy { it }.eachCount(); return agora.falas.dropWhile { it !in tinha }.ifEmpty { agora.falas }.groupingBy { it }.eachCount().any { (f, k) -> k > (tinha[f] ?: 0) } }
    /** Escrita pela própria pessoa. O Android esconde a mensagem com código trocando os dois nomes por vazio: essa não é dela. */
    fun minha(temAutor: Boolean, autor: String?, chaveAutor: String?, eu: String?, chaveEu: String?) = !temAutor || !eu.isNullOrEmpty() && autor == eu && chaveAutor == chaveEu
    /** Quem continua a atividade ao vivo que saiu, quando o app a republicou com outro número. [novas] são as que acabaram de nascer. */
    fun herdeiro(m: Map<String, Item>, saiu: String, novas: Set<String>): String? { val v = m[saiu]?.takeIf { it.tipo == Tipo.VIVO } ?: return null
        return m.values.filter { it.chave != saiu && it.chave in novas && it.tipo == Tipo.VIVO && it.pacote == v.pacote }.maxByOrNull { it.chave }?.chave }
    /** A previsão passou e o app ainda não disse nada: 0:00 parado parece defeito. */
    fun passou(i: Item, agora: Long) = i.tipo == Tipo.VIVO && i.regressiva && i.pausadoEm < 0 && i.base in 1..agora
    /** Andamento abandonado pelo app: [parada] é há quanto tempo ele não atualiza. Treino e gravação contam sozinhos e não vencem. */
    fun velha(i: Item, parada: Long, agora: Long) = i.tipo in setOf(Tipo.VIVO, Tipo.PROGRESSO, Tipo.TIMER) && i.pausadoEm < 0 && (i.base == 0L || i.regressiva && i.base < agora) && parada > 6 * 3_600_000L
    /** Intervalo entre pulsos: vivo no começo, raro depois de meio minuto. Entrega e rota duram horas. */
    fun respiro(ha: Long) = if (ha < 30_000) 3_600L else 15_000L
    /** Intervalo mínimo entre leituras da mesma notificação: o anel fechado anda devagar, o resto a cada segundo. */
    fun ritmo(t: Tipo?, aberta: Boolean) = if (t == Tipo.PROGRESSO && !aberta) 3_000L else 1_000L
    /** Teclado, cortina e a própria ilha abrem janela sem tirar o app da frente: a ficha ao vivo não muda por isso. */
    fun trocaDeApp(p: String?, ultimo: String?, eu: String) = p == null || p != ultimo && p != eu && p != "com.android.systemui" && "inputmethod" !in p && "honeyboard" !in p && p != "com.khauan.kboard"
    /** Na pílula, rota e download não mostram detalhe, imagem de entrega nem botões: mudança só nisso não redesenha nada. */
    fun mesmaPilula(a: Map<String, Item>, b: Map<String, Item>): Boolean {
        fun Item.seco() = if (tipo == Tipo.VIVO || tipo == Tipo.PROGRESSO || tipo == Tipo.GRAVACAO) copy(texto = "", chegada = "", capa = if (assunto == Assunto.ROTA) capa else null, botoes = emptyList(),
            trechos = emptyList(), pontos = emptyList(), rastreador = null, icInicio = null, icFim = null, medidas = emptyList(), publico = "") else this
        return a.size == b.size && a.all { (k, v) -> b[k]?.let { it.seco() == v.seco() && (v.assunto !in Vivos.COM_ETAPA || Vivos.passo(it) == Vivos.passo(v)) } == true }
    }
    private val DADO = Regex("""\d{1,2}:\d{2}|\d{1,2}h\d{2}\b|\d+\s?h(?:\s?\d+\s?min(?:utos?)?)?\b|\d+(?:-\d+)?\s?min(?:utos?)?\b|\d+(?:[.,]\d+)?\s?(?:km|m)\b|\d+\s?%|\d+\s?[x×]\s?\d+""", RegexOption.IGNORE_CASE)
    private val POR_EXTENSO = Regex("minutos?", RegexOption.IGNORE_CASE)
    /** Texto da pílula: inteiro quando cabe; senão só o número que interessa; senão nada, melhor que palavra cortada. */
    fun curto(s: String): String { val t = s.trim().replace(Regex("""\s*[-–]\s*"""), "-")
        return if (t.length <= 9) t else DADO.find(t)?.value?.replace(POR_EXTENSO, "min")?.let { if (it.length > 9) it.replace(" ", "") else it }?.takeIf { it.length <= 9 }.orEmpty() }
    private val PEDIDOS = listOf("ifood", "rappi", "zedelivery", "cerveceriamodelo", "sankuai.sailor", "99food", "taxis99", "didi", "ubercab", "indriver", "mercadolibre", "mercadolivre")
    private val ANDA = Regex("""a caminho|chega|prepar|saiu para|em rota|em andamento|viagem iniciada|trip in progress|previs|entregador|motorista|\d+\s?min\b|on (?:the|its) way|arriv|out for delivery|courier|driver|en camino|llega|repartidor|conductor""", RegexOption.IGNORE_CASE)
    private val ACABOU = Regex("""finalizad|conclu[ií]d|avalie|online|rate your""", RegexOption.IGNORE_CASE)
    fun deCompra(pacote: String) = pacote.lowercase().let { p -> PEDIDOS.any { it in p } }
    /** Pedido ou corrida em curso num app que não se declara ao vivo. */
    fun andamento(pacote: String, texto: String, segue: Boolean = false) = deCompra(pacote) && (segue || ANDA.containsMatchIn(texto)) && !ACABOU.containsMatchIn(texto) && !Leitura.concluiu(texto) && !Leitura.cancelou(texto)
    /** Métrica de tempo do Android 17, contada desde que o celular ligou. Devolve a base no relógio de parede e o tempo parado, ou -1. */
    fun metrica(zero: Long?, parado: Long?, desce: Boolean, agora: Long, ligado: Long, parede: Long? = null): Pair<Long, Long>? = when {
        parado != null -> agora + (if (desce) parado else -parado) to parado
        parede != null -> parede to -1L
        zero != null -> zero - ligado + agora to -1L
        else -> null
    }
    /** A mesma contagem relida difere em milissegundos: sem isto a ilha redesenha à toa. */
    fun firme(nova: Long, antes: Long?, folga: Long = 500) = if (antes != null && antes > 0 && kotlin.math.abs(nova - antes) < folga) antes else nova
    /** Contagem parada: a base só serve para dizer que há tempo, então a de antes fica enquanto o valor parado for o mesmo. */
    fun parada(base: Long, parado: Long, antes: Item?): Pair<Long, Long> = if (parado < 0) firme(base, antes?.takeIf { it.pausadoEm < 0 }?.base) to -1L
        else if (antes != null && antes.base > 0 && antes.pausadoEm >= 0 && kotlin.math.abs(antes.pausadoEm - parado) < 500) antes.base to antes.pausadoEm else base to parado
    /**
     * Tempo de uma gravação: [inicio] quando o app dá um cronômetro, [dito] quando só escreve "01:23". Sem nenhum dos dois, segue de onde estava.
     * [post] é a hora em que o app publicou, e não agora: reler a mesma notificação não pode somar tempo.
     */
    fun gravada(antes: Item?, inicio: Long?, dito: Long?, parada: Boolean, post: Long): Pair<Long, Long> {
        val a = antes?.takeIf { it.base > 0 }; val base = inicio ?: dito?.let { firme(post - it, a?.takeIf { v -> v.pausadoEm < 0 }?.base, 1500) }
        return if (parada) (if (a != null && a.pausadoEm >= 0 && dito == null) a.base to a.pausadoEm else (base ?: a?.base)?.let { it to (dito ?: (post - it)).coerceAtLeast(0) } ?: (0L to -1L))
            else (base ?: a?.let { if (it.pausadoEm >= 0) post - it.pausadoEm else it.base } ?: 0L) to -1L
    }
    /** Hora de nascer no relógio desde o boot, a partir da hora em que o app publicou. */
    fun vez(post: Long, agora: Long, ligado: Long) = (ligado - (agora - post).coerceAtLeast(0)).coerceAtLeast(1)
    /** Freio: a mesma notificação abre o cartão no máximo três vezes em 30 segundos. Só conta as que abriram: um grupo que não para continua aparecendo. */
    fun rajada(l: ArrayDeque<Long>, agora: Long): Boolean { while (l.isNotEmpty() && agora - l.first() > 30_000) l.removeFirst(); if (l.size >= 3) return true; l.addLast(agora); return false }
    /** Quem pode ser freado: grupo, ou app que fica mexendo no mesmo aviso. Mensagem de uma pessoa abre sempre. */
    fun freia(conversa: Boolean, grupo: Boolean) = !conversa || grupo
    /** Uma atividade nova e mais importante toma a pílula de volta de quem foi escolhido com o dedo. */
    fun toma(nova: Item, escolhida: Item?) = escolhida != null && nova.tipo.prioridade > escolhida.tipo.prioridade
    /** Outra música começou a tocar e a escolhida está pausada: a que toca aparece. */
    fun assume(nova: Item, escolhida: Item?) = escolhida != null && nova.chave != escolhida.chave && nova.tipo == Tipo.MUSICA && nova.tocando && escolhida.tipo == Tipo.MUSICA && !escolhida.tocando
    /** Na pílula, de uma hora em diante os segundos dão lugar às horas. */
    fun tempoCurto(ms: Long): String { val m = (ms / 60_000).coerceAtLeast(0); return if (m >= 60) "${m / 60}h${(m % 60).toString().padStart(2, '0')}" else tempo(ms) }
    fun tempo(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0); val h = s / 3600; val m = s % 3600 / 60; val r = (s % 60).toString().padStart(2, '0')
        return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$r" else "$m:$r"
    }
    fun contagem(i: Item, agora: Long): Long = when {
        i.pausadoEm >= 0 -> if (i.regressiva) i.pausadoEm + 999 else i.pausadoEm // mesmo arredondamento de quando corre
        i.regressiva -> (i.base - agora + 999).coerceAtLeast(0)
        else -> (agora - i.base).coerceAtLeast(0)
    }
    /** Fração concluída, ou nulo quando o app não informou um total. */
    fun fracao(atual: Int, max: Int, indeterminado: Boolean): Float? = if (max <= 0 || indeterminado) null else (atual.toFloat() / max).coerceIn(0f, 1f)
}

/** Lê o que uma atividade ao vivo quer dizer. Tudo aqui roda uma vez por notificação, nunca durante o desenho de um quadro. */
object Vivos {
    private val ACENTO = Regex("\\p{Mn}+")
    private fun limpo(s: String) = ACENTO.replace(java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD), "").lowercase()
    private val CONTA = Regex("\\d+(?:[.,:h]\\d+)*\\s*(?:min(?:uto)?s?|h(?:ora)?s?|seg(?:undo)?s?|metros?|km|s|m|%)?(?![a-z])")
    private val ESPACO = Regex("\\s+")
    private val DISTANCIA = Regex("^(?:em |daqui a |a |in )?(\\d+(?:[.,]\\d+)?)\\s?(km|metros|m|mi|ft|yd)(?!\\p{L})\\s*[-–—·:,|]?\\s*", RegexOption.IGNORE_CASE)
    private val ENTREGAS = listOf("ifood", "ubercab.eats", "rappi", "zedelivery", "aiqfome", "doordash", "deliveroo", "glovo", "99food", "didi.food", "sankuai.sailor", "cerveceriamodelo")
    private val CORRIDAS = listOf("ubercab", "taxis99", "indriver", "lyft", "taxify", "cabify", "mtakso")
    private val PACOTES = listOf("correios", "mercadolivre", "mercadolibre", "amazon.mshop", "shopee", "aliexpress", "luizalabs", "jadlog", "loggi")
    private val MAPAS = listOf("apps.maps", "waze", "here.app", "sygic", "osmand")

    fun assunto(pacote: String, categoria: String?, tipo: Tipo, texto: String): Assunto {
        val p = pacote.lowercase(); val t = limpo(texto)
        fun ha(l: List<String>) = l.any { it in p }
        fun diz(vararg l: String) = l.any { it in t }
        return when {
            tipo == Tipo.PROGRESSO && (categoria == "progress" && diz("%") || diz("baixando", "download", "enviando", "upload", "instalando", "atualizando")) -> Assunto.DOWNLOAD
            tipo != Tipo.PROGRESSO && Leitura.doisEmUm(p, texto) == Assunto.ENTREGA -> Assunto.ENTREGA // o 99 e a Uber levam gente e comida no mesmo app
            ha(ENTREGAS) -> Assunto.ENTREGA
            ha(CORRIDAS) -> Assunto.CORRIDA
            categoria == "navigation" || ha(MAPAS) -> if (tipo == Tipo.PROGRESSO) Assunto.DOWNLOAD else Assunto.ROTA // mapa offline baixando não é rota
            ha(PACOTES) -> Assunto.ENCOMENDA
            tipo == Tipo.PROGRESSO -> Assunto.DOWNLOAD // fora dos apps de pedido, "pedido.pdf" é nome de arquivo
            diz("encomenda", "seu pacote", "objeto postado") -> Assunto.ENCOMENDA
            diz("pedido", "entregador", "entrega") -> Assunto.ENTREGA
            diz("motorista") -> Assunto.CORRIDA // "corrida" sozinho também é treino
            else -> Assunto.NENHUM
        }
    }
    fun concluiu(texto: String, a: Assunto = Assunto.NENHUM) = if (a == Assunto.DOWNLOAD) Leitura.baixou(texto) else Leitura.concluiu(texto)
    /** Etapa dita no texto, de 0 a 3; -1 quando não dá para saber. Nunca inventa. */
    fun etapa(a: Assunto, texto: String) = Leitura.etapa(a, texto)
    /** O texto sem números: "Chega em 8 min" e "Chega em 7 min" são a mesma frase. */
    fun frase(i: Item): String = ESPACO.replace(CONTA.replace(limpo(if (i.titulo.isBlank() || i.titulo == i.nomeApp) i.texto else i.titulo), ""), " ").trim()
    /** Identidade da etapa: o número dela quando se sabe, ou a frase. */
    fun passo(i: Item): String = if (i.concluido) "fim" else if (i.etapa >= 0) "e${i.etapa}" + (if (i.naPorta) "p" else "") else frase(i)
    fun mudouEtapa(antes: Item, agora: Item) = agora.assunto in COM_ETAPA && (if (antes.etapa >= 0 && agora.etapa >= 0) antes.etapa != agora.etapa || agora.naPorta && !antes.naPorta else frase(antes) != frase(agora))
    val COM_ETAPA = setOf(Assunto.ENTREGA, Assunto.ENCOMENDA, Assunto.CORRIDA)
    private val CHEGOU get() = tr("Chegou", "Arrived")
    /** Completa o texto novo com o que já se sabia da mesma atividade. */
    fun herdar(antes: Item?, novo: Item): Item {
        if (antes == null || novo.assunto !in COM_ETAPA || antes.assunto != novo.assunto || novo.concluido || antes.concluido || antes.etapa < 0) return novo
        // "Chega em 12 min" no meio da viagem não traz o motorista de volta. Procurar outro (0) recomeça.
        if (novo.assunto == Assunto.CORRIDA && novo.etapa == 1 && antes.etapa == 2 && !novo.naPorta) return novo.copy(etapa = 2, etapas = antes.etapas)
        if (novo.etapa >= 0) return novo
        // "Chega em 8 min" não diz a etapa: vale a que já se sabia, e a trilha não some. Uma previsão nova desfaz o "Chegou".
        val porta = antes.naPorta && novo.curto.isEmpty() && novo.base == 0L
        return novo.copy(etapa = antes.etapa, etapas = antes.etapas, naPorta = porta, curto = if (porta) CHEGOU else novo.curto)
    }
    /** Depois disto a previsão escrita na frase não vale mais: "agora" por meia hora seria mentira. */
    const val VENCE = 3 * 60_000L
    fun venceu(i: Item, agora: Long) = i.dito && i.base in 1..agora - VENCE
    /** Entrega ou corrida sem número nos dados: usa o que a frase diz. [post] é quando o app publicou, para uma releitura não somar tempo. */
    fun prever(i: Item, post: Long, antes: Item?, agora: Long): Item {
        if (i.curto.isNotEmpty() || i.base > 0 || i.concluido || i.assunto != Assunto.ENTREGA && i.assunto != Assunto.CORRIDA) return i
        val v = Leitura.previsao(i.titulo + " " + i.texto) ?: return i
        if (v.hora.isNotEmpty()) return i.copy(curto = v.hora)
        val n = i.copy(base = Regras.firme(post + v.min * 60_000L, antes?.takeIf { it.dito }?.base, 90_000), regressiva = true, dito = true)
        return if (venceu(n, agora)) i else n
    }

    /** Onde o marcador fica: o andamento que o app informou ou, sem ele, o fim da etapa atual. */
    fun posicao(i: Item): Float? = when {
        i.progresso == null && (i.etapa < 0 || i.etapas < 2) -> null
        i.concluido -> 1f
        i.progresso != null -> i.progresso.coerceIn(0f, 1f)
        else -> ((i.etapa + 1f) / i.etapas).coerceIn(0f, 1f)
    }
    /** Cortes internos da trilha, de 0 a 1, a partir do comprimento de cada trecho. */
    fun marcos(trechos: List<Int>): List<Float> {
        val soma = trechos.sum(); if (trechos.size !in 2..8 || soma <= 0 || trechos.any { it <= 0 }) return emptyList()
        var a = 0; return trechos.dropLast(1).map { a += it; a.toFloat() / soma }
    }
    /** Separa "200 m · Vire à direita" em distância e instrução, venha no título ou no texto. */
    fun rota(i: Item): Item {
        fun d(m: MatchResult) = m.groupValues[1] + " " + m.groupValues[2].lowercase().replace("metros", "m")
        fun maiuscula(s: String) = s.replaceFirstChar { it.uppercase() }
        val sobra = i.curto.takeIf { it.isNotEmpty() && DISTANCIA.find(it) == null }.orEmpty() // o app mandou a hora de chegada no lugar da distância
        val chega = i.chegada.ifEmpty { sobra }
        DISTANCIA.find(i.titulo)?.let { m ->
            val r = i.titulo.substring(m.range.last + 1).trim()
            return i.copy(curto = d(m), chegada = chega, titulo = maiuscula(r.ifEmpty { i.texto }.ifEmpty { i.nomeApp }), texto = if (r.isEmpty()) "" else i.texto)
        }
        DISTANCIA.find(i.texto)?.let { m -> return i.copy(curto = d(m), chegada = chega, texto = maiuscula(i.texto.substring(m.range.last + 1).trim())) }
        return i
    }
    /** "290 m", "1,2 km", "500 ft" em metros. */
    fun metros(s: String): Float? = DISTANCIA.find(s)?.let { m -> val v = m.groupValues[1].replace(',', '.').toFloatOrNull() ?: return null
        when (m.groupValues[2].lowercase()) { "km" -> v * 1000; "mi" -> v * 1609; "yd" -> v * .914f; "ft" -> v * .305f; else -> v } }
    private const val PERTO = 300f
    /** Se a curva já foi avisada e se é hora de avisar: uma vez por curva, ao entrar nos últimos [PERTO] metros. [rua] é a instrução da leitura anterior. */
    fun curva(rua: String?, i: Item, avisada: Boolean): Pair<Boolean, Boolean> {
        val m = metros(i.curto) ?: return avisada to false
        if (m > PERTO) return false to false
        return true to (!avisada || rua != null && rua != i.titulo)
    }
    fun completar(i: Item, categoria: String?, sub: String, trechos: List<Int>): Item {
        val t = i.titulo + " " + i.texto; val a = assunto(i.pacote, categoria, i.tipo, t)
        if (a == Assunto.NENHUM) return i
        val b = i.copy(assunto = a, chegada = sub.take(60), marcos = marcos(trechos), concluido = !(a == Assunto.DOWNLOAD && i.progresso != null && i.progresso < 1f) && concluiu(t, a) || a in COM_ETAPA && Leitura.avalia(t))
        if (a == Assunto.ROTA) { // "12 min · 5,2 km · 15:52": a hora primeiro, que é o que mais se procura
            fun linha(s: String) = Leitura.chegada(s)?.let { c -> listOf(c.hora, c.falta, c.distancia).filter { it.isNotEmpty() }.joinToString(" · ") }
            val daSub = linha(sub); val doTexto = if (sub.isBlank()) linha(i.texto) else null
            return rota(if (doTexto != null) b.copy(chegada = doTexto, texto = "") else b.copy(chegada = daSub ?: b.chegada))
        }
        if (!b.concluido && (a == Assunto.ENTREGA || a == Assunto.CORRIDA) && Leitura.naPorta(t))
            return b.copy(etapa = if (a == Assunto.CORRIDA) 1 else 2, etapas = 4, naPorta = true).let { if (it.curto.isEmpty()) it.copy(curto = CHEGOU, base = 0, regressiva = false) else it }
        val e = etapa(a, t); return if (e >= 0) b.copy(etapa = e, etapas = 4) else b
    }
    /** Minutos inteiros, como o iPhone mostra numa entrega: muda uma vez por minuto. */
    fun minutos(ms: Long, falta: Boolean): String {
        val m = if (falta) (ms + 59_000) / 60_000 else ms / 60_000
        return if (ms < 1000 || m <= 0) tr("agora", "now") else if (m < 60) "$m min" else "${m / 60}h${(m % 60).toString().padStart(2, '0')}"
    }
    /** Desenho de uma cor só sobre fundo vazado: dá para pintar com a cor do texto e ler em qualquer fundo. */
    fun silhueta(px: IntArray): Boolean {
        val cheios = px.filter { it ushr 24 > 200 }; val vazios = px.count { it ushr 24 < 40 }
        if (cheios.isEmpty() || vazios < px.size * .3f) return false
        return listOf(16, 8, 0).all { d -> cheios.maxOf { it shr d and 255 } - cheios.minOf { it shr d and 255 } <= 48 }
    }
}
