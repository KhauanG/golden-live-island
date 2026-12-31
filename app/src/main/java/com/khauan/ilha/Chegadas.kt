package com.khauan.ilha

/**
 * O que aconteceu com as últimas notificações: apareceu na ilha, ou por que não. Fica só na memória e nunca guarda título nem texto. Sem isto,
 * uma notificação que não aparece não deixa rastro nenhum, e a causa vira adivinhação.
 */
object Chegadas {
    private const val MAX = 15
    class Vez(val chave: String, val pacote: String, val em: Long, var fim: String, var viu: Boolean = false)
    private val vezes = ArrayDeque<Vez>()
    fun lista(): List<Vez> = vezes.reversed()
    fun limpar() = vezes.clear()
    /** Chegou e, por enquanto, terminou assim. A mesma notificação que repete o mesmo resultado não ocupa outra linha. */
    fun por(chave: String, pacote: String, fim: String, em: Long = System.currentTimeMillis()) {
        // O WhatsApp republica todas as conversas não lidas a cada mudança: cada conversa repetida ocupa uma linha só, ou a lista perde o que interessa.
        UMA.firstOrNull { fim.startsWith(it) }?.let { u -> vezes.removeAll { it.chave == chave && it.fim.startsWith(u) } }
            ?: vezes.lastOrNull()?.takeIf { it.chave == chave && it.fim == fim && !it.viu }?.let { vezes.remove(it) }
        vezes.addLast(Vez(chave, pacote, em, fim)); if (vezes.size > MAX) vezes.removeFirst()
    }
    /** Mudou só o texto na pílula. A que ainda não foi vista continua com a linha dela, à espera do desenho. */
    fun atualizou(chave: String, pacote: String) { if (vista(chave)) { por(chave, pacote, ATUALIZOU); vezes.last().viu = true } }
    private fun ultima(chave: String) = vezes.lastOrNull { it.chave == chave }
    fun muda(chave: String, fim: String) { ultima(chave)?.takeIf { !it.viu }?.fim = fim }
    /** Quem chama é o próprio desenho, com o cartão ou a pílula já do tamanho de ser vista. */
    fun viu(chave: String) { ultima(chave)?.takeIf { !it.viu }?.let { it.viu = true; it.fim = APARECEU } }
    /** Saiu da fila sem abrir. Se ela abriu em seguida, o que vem depois corrige. */
    fun passou(chave: String) { ultima(chave)?.takeIf { it.fim == ESPERA }?.fim = PASSOU }
    fun vista(chave: String) = ultima(chave)?.viu != false // sem registro não há o que conferir

    /** Com a hora da última mensagem dá para saber se a ilha errou, sem guardar o que ela dizia. */
    fun repetida(hora: Long, quantas: Int) = if (hora <= 0) REPETIDA else tr("$REPETIDA. Última mensagem desta conversa: ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date(hora))}, $quantas na lista", "$REPETIDA. Last message in this chat: ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date(hora))}, $quantas in the list")

    val ATIVIDADE get() = tr("Entrou na ilha como atividade", "Joined the island as an activity")
    val SEMFORMATO get() = tr("Fixa na barra, em um formato que a ilha não conhece", "Pinned to the bar, in a format the island doesn't know")
    val APARECEU get() = tr("Apareceu na ilha", "Shown on the island")
    val ESPERA get() = tr("Esperando: outro cartão aberto ou chamada tocando", "Waiting: another card is open or a call is ringing")
    val SEGURO get() = tr("Modo seguro: aparece quando ele acabar", "Safe mode: shows when it ends")
    val PARADA get() = tr("A ilha na tela estava desligada", "The on-screen island was off")
    val FOCO get() = tr("O Não perturbe está ligado e os ajustes da ilha pedem para respeitar", "Do Not Disturb is on and the island is set to respect it")
    val CALADA get() = tr("O app ou o celular mandou como silenciosa", "The app or the phone sent it as silent")
    val DESLIGADA get() = tr("Notificações desligadas nos ajustes da ilha", "Notifications are off in the island settings")
    val FORA get() = tr("App tirado da ilha nos ajustes", "App removed from the island in settings")
    val PROPAGANDA get() = tr("Propaganda: o app mandou no canal de promoções", "Ad: the app sent it on its promotions channel")
    val SOVIVOS get() = tr("Este app só entra com atividade ao vivo, como você escolheu", "This app only shows live activities, as you chose")
    val RESUMO get() = tr("Só o resumo do grupo, sem mensagem nova dentro", "Only the group summary, with no new message inside")
    val ACHADA get() = tr("O Android não entregou: a ilha buscou na barra", "Android didn't deliver it: the island fetched it from the shade")
    val MINHA get() = tr("Era a sua própria mensagem", "It was your own message")
    val REPETIDA get() = tr("Repetição de uma que já tinha chegado", "Repeat of one that had already arrived")
    val ATUALIZOU get() = tr("Atualizou na pílula, sem abrir", "Updated in the pill, without opening")
    val TROCOU get() = tr("Silenciosa que só trocou o texto: abre só na primeira vez", "Silent and only the text changed: opens only the first time")
    val PEDIDO get() = tr("Entrou no pedido que já está na ilha", "Added to the order already on the island")
    val VAZIA get() = tr("Veio sem título e sem texto", "Came with no title and no text")
    val ERRO get() = tr("Erro ao ler: ", "Error reading: ")
    val APAGADA get() = tr("Chegou com a tela apagada: ficou na ilha para quando acender", "Arrived with the screen off: kept on the island for when it turns on")
    val CHEIA get() = tr("Tela cheia: a ilha estava escondida. Muda em Onde aparece > Quando sumir", "Full screen: the island was hidden. Change it in Where it shows > When to hide")
    val VIDEO get() = tr("App de vídeo ou jogo: a ilha some neles. Muda em Onde aparece > Quando sumir", "Video app or game: the island hides there. Change it in Where it shows > When to hide")
    val ESCONDIDA get() = tr("\"Mostrar a ilha\" está desligado", "\"Show the island\" is off")
    val EMAPP get() = tr("A ilha some no app que estava aberto. Muda em Onde aparece > Em apps escolhidos", "The island hides in the app that was open. Change it in Where it shows > In chosen apps")
    val DEITADA get() = tr("Celular deitado: os ajustes pedem para não mostrar. Muda em Onde aparece", "Phone in landscape: settings say not to show. Change it in Where it shows")
    val BLOQUEADA get() = tr("Tela de bloqueio: a ilha está oculta nela. Muda em Onde aparece", "Lock screen: the island is hidden there. Change it in Where it shows")
    val SECRETA get() = tr("Tela de bloqueio: o app pediu para não mostrar nela", "Lock screen: the app asked not to be shown there")
    val SEMDESENHO get() = tr("Chegou, mas o desenho não saiu", "Arrived, but wasn't drawn")
    val PASSOU get() = tr("Esperou a vez e não abriu: chegou outra, passou de 1 minuto ou já foi lida", "Waited its turn and didn't open: another arrived, over 1 minute passed or it was already read")
    val FREADA get() = tr("Muitas seguidas do mesmo lugar: atualizou na ilha sem abrir de novo", "Many in a row from the same place: updated on the island without reopening")
    val TROCADA get() = tr("Foi trocada por outra, ou retirada, antes de aparecer", "Replaced by another, or removed, before showing")
    /** Resultados que se repetem o dia todo: um por notificação. */
    private val UMA = listOf(REPETIDA, ATUALIZOU, TROCOU, RESUMO)
}
