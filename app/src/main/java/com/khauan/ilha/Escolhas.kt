package com.khauan.ilha

/** O que cada app mostra na ilha. [semAviso][Prefs.semAviso] é o "nada" de sempre; um app nunca fica nas duas listas ao mesmo tempo. */
enum class Mostra(private val pt: String, private val en: String, private val curtoPt: String, private val curtoEn: String) {
    TUDO("Tudo", "Everything", "", ""), VIVOS("Só atividades, sem recados", "Only activities, no messages", "Atividades", "Activities"), NADA("Nada, só chamadas", "Nothing, only calls", "Nada", "Nothing");
    val nome get() = tr(pt, en); val curto get() = tr(curtoPt, curtoEn)
}
fun Prefs.mostra(pacote: String) = if (pacote in semAviso) Mostra.NADA else if (pacote in soVivos) Mostra.VIVOS else Mostra.TUDO
fun Prefs.mostrar(pacote: String, m: Mostra) = copy(semAviso = if (m == Mostra.NADA) semAviso + pacote else semAviso - pacote, soVivos = if (m == Mostra.VIVOS) soVivos + pacote else soVivos - pacote)

/** Tudo de fábrica, menos o que a pessoa montou à mão: as listas de apps, os modelos dos aparelhos e as respostas. */
fun Prefs.padrao() = Prefs(favoritos = favoritos, semAviso = semAviso, soVivos = soVivos, semIlha = semIlha, modelos = modelos, respostas = respostas)

/** A câmera sempre cabe dentro da ilha: abaixo disto o ajuste não muda nada. A mesma conta do desenho, com um ponto de folga para a régua ter para onde andar. */
fun alturaMinima(camera: Float) = (camera + 5f).toInt().coerceIn(22, 47)

const val MAX_RESPOSTAS = 6; const val LETRAS_RESPOSTA = 40
fun respostasLimpas(l: List<String>) = l.map { it.trim().take(LETRAS_RESPOSTA) }.filter { it.isNotEmpty() }.distinct().take(MAX_RESPOSTAS)

private val ACENTOS = Regex("\\p{Mn}+")
fun semAcento(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(ACENTOS, "").lowercase()

/** Por que um teste não apareceria agora; nulo quando a ilha está pronta. */
fun impede(viva: Boolean, liberada: Boolean, ligada: Boolean) = when {
    !viva && liberada -> tr("A ilha parou. Veja Saúde da ilha", "The island stopped. See Island health")
    !viva -> tr("Libere a ilha primeiro", "Allow the island first")
    !ligada -> tr("Ligue Mostrar a ilha primeiro", "Turn on Show the island first")
    else -> null
}

/** O que um toque no botão do painel rápido faz. Sem [pode], desligar de vez custaria uma volta pela acessibilidade: só esconde. */
enum class Bloco { MOSTRAR, ESCONDER, DESLIGAR, RELIGAR, LIBERAR }
fun toqueNoBloco(viva: Boolean, ligada: Boolean, pode: Boolean) = when {
    !viva -> if (pode) Bloco.RELIGAR else Bloco.LIBERAR
    !ligada -> Bloco.MOSTRAR
    pode -> Bloco.DESLIGAR
    else -> Bloco.ESCONDER
}

/** O ajuste que faz a próxima aparecer. Nulo quando não há um só, ou quando ele já está assim e a causa é outra. */
fun conserto(fim: String, pacote: String, p: Prefs): Pair<String, (Prefs) -> Prefs>? = when (fim) {
    Chegadas.FORA -> tr("Voltar a mostrar", "Show again") to { x: Prefs -> x.mostrar(pacote, Mostra.TUDO) }
    Chegadas.SOVIVOS -> tr("Mostrar tudo", "Show everything") to { x: Prefs -> x.mostrar(pacote, Mostra.TUDO) }
    Chegadas.PROPAGANDA -> tr("Mostrar propaganda", "Show ads") to { x: Prefs -> x.copy(propaganda = true) }
    Chegadas.FOCO -> tr("Mostrar assim mesmo", "Show anyway") to { x: Prefs -> x.copy(noFoco = true) }
    Chegadas.CALADA -> tr("Mostrar silenciosas", "Show silent ones") to { x: Prefs -> x.copy(silenciosas = true) }
    Chegadas.DESLIGADA -> tr("Ligar", "Turn on") to { x: Prefs -> x.copy(notificacoes = true) }
    Chegadas.ESCONDIDA -> tr("Mostrar", "Show") to { x: Prefs -> x.copy(ligada = true) }
    else -> null
}?.takeIf { it.second(p) != p }

/** Uma notificação de verdade, que passa pelo Android como a de qualquer app: prova o leitor, o Não perturbe e o desenho de uma vez. */
object Teste {
    const val CANAL = "teste"; private const val ID = 8
    /** Falso quando o celular está com as notificações da Ilha desligadas. */
    fun enviar(c: android.content.Context): Boolean {
        val nm = c.getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel(CANAL, tr("Teste da ilha", "Island test"), android.app.NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) })
        if (!nm.areNotificationsEnabled() || nm.getNotificationChannel(CANAL)?.importance == android.app.NotificationManager.IMPORTANCE_NONE) return false
        // A hora muda o texto: igual, contaria como repetição. Só neste aparelho, para não chamar no relógio.
        val hora = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
        return runCatching { nm.notify(ID, android.app.Notification.Builder(c, CANAL).setSmallIcon(R.drawable.ic_ilha).setContentTitle(tr("Teste da ilha", "Island test")).setContentText(tr("Enviado às $hora", "Sent at $hora"))
            .setLocalOnly(true).setAutoCancel(true).setTimeoutAfter(15_000).build()) }.isSuccess
    }
    /** Só quem saiu por este canal fura a regra de ignorar o próprio app. */
    fun eDaqui(pacote: String, eu: String, canal: String?) = pacote == eu && (canal == CANAL || canal == Novidades.CANAL)
    fun resultado(v: Chegadas.Vez?, leitor: Boolean) = when {
        v == null && !leitor -> tr("A leitura de notificações está parada. Toque em Religar, aqui embaixo, e teste de novo.", "Notification reading is stopped. Tap Restart below and test again.")
        v == null -> tr("O Android não entregou para a ilha. Toque em Religar, aqui embaixo, e teste de novo.", "Android didn't deliver it to the island. Tap Restart below and test again.")
        v.viu -> tr("Funcionou: o Android entregou e ela apareceu na ilha.", "It worked: Android delivered it and it showed on the island.")
        else -> tr("O Android entregou, mas ela não apareceu. ", "Android delivered it, but it didn't show. ") + v.fim
    }
}
