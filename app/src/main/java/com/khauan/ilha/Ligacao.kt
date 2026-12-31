package com.khauan.ilha

/** O que uma notificação de ligação quer dizer. Só funções puras: cada app conta a mesma ligação de um jeito. */
object Ligacao {
    private val CALADA = Regex("(?:^|[·•:|-] ?)(?:chamando|ligando|tocando|discando|conectando|calling|ringing|dialing|connecting|llamando|sonando)\\b|\\bsem resposta\\b|\\bnao atend|\\b(?:ocupad|recusad|encerrad|indisponivel)|\\b(?:no answer|busy|declined|unavailable|call ended)\\b")
    /** O texto diz que ninguém está falando: ainda chama, ou já acabou. "Reconectando" fica de fora: a conversa segue. */
    fun calada(s: String) = CALADA.containsMatchIn(Leitura.limpo(s))

    private const val TELECOM = "com.android.server.telecom"
    /** O próprio Android, que repete a ligação de um app quando atender encerra outra em curso. */
    fun doTelecom(pacote: String) = pacote == TELECOM
    fun telefone(pacote: String) = doTelecom(pacote) || pacote == "com.android.phone" || "incallui" in pacote || "dialer" in pacote
    /** Tocando, publicada pelo app que recebeu a ligação: vale mais que a cópia do Android. */
    fun propria(i: Item) = i.tipo == Tipo.CHAMADA && i.chamando && !telefone(i.pacote)

    /** Recusar e atender, dos botões oficiais; nulo quando nada ali é de ligação tocando. Na triagem o Android só dá atender e desligar: desligar é recusar. */
    fun <T : Any> tocando(atender: T?, recusar: T?, fim: T?): Pair<T?, T?>? = if (atender == null && recusar == null) null else (recusar ?: fim) to atender
    /** O botão de atender só existe enquanto toca, diga o app o que disser do tipo. */
    fun chamando(tipo: Int, botoes: List<Botao>) = tipo == 1 || botoes.any { it.tom == Tom.SIM }

    /** O que se viu antes de a conversa começar: a última hora em que ainda não havia ninguém na linha, e se era alguém ligando para a pessoa. */
    data class Espera(val ate: Long, val recebida: Boolean)
    /**
     * Quando a conversa começou, ou zero para não contar. [quando] é o cronômetro do app, zero sem ele; [antes], o que a ilha já contava; [post], a hora em que o app publicou.
     * Sem cronômetro só conta quem foi vista tocando e depois atendida: numa ligação feita pela pessoa, "em curso" não prova que o outro lado atendeu.
     */
    fun inicio(pacote: String, calada: Boolean, quando: Long, antes: Long, espera: Espera?, post: Long): Long = when {
        telefone(pacote) -> quando // quem liga de verdade sabe a hora, e tira o tempo de propósito em espera
        antes > 0 && espera != null -> antes
        calada -> 0
        quando <= 0 -> if (antes > 0) antes else if (espera?.recebida == true) post else 0
        espera != null && quando <= espera.ate -> post // o cronômetro ainda é o do toque
        else -> Regras.firme(quando, antes)
    }
}
