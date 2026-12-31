package com.khauan.ilha

/** Lê o texto de cada app. Só funções puras: roda uma vez por notificação e cabe em teste unitário. */
object Leitura {
    /** Botões de um cronômetro ou timer parado. */
    fun parado(botoes: List<String>) = botoes.any { b -> listOf("retomar", "continuar", "resume").any { it in b.lowercase() } }
    private val ACENTO = Regex("\\p{Mn}+"); private val VAO = Regex("[\\s\\u00A0\\u202F]+")
    /** Sem acento, minúsculo e curto: a etapa está sempre no começo, e um texto enorme não pode segurar a linha principal. */
    fun limpo(s: String) = VAO.replace(ACENTO.replace(java.text.Normalizer.normalize(s.take(600), java.text.Normalizer.Form.NFD), ""), " ").lowercase().trim()
    private fun String.tem(r: Regex) = r.containsMatchIn(this)

    // 1. Fim e cancelamento
    private val FEITO = Regex("\\b(?:pedido|encomenda|pacote|compra|objeto|envio|order|package|parcel|paquete)\\b.{0,60}\\b(?:entregue|delivered|entregado)\\b|^(?:foi )?(?:entregue|delivered|entregado)\\b(?! (?:o|a|seu|sua|your|el|tu) )|\\b(?:entregue|delivered|entregado)(?= ?(?:[!.:]|$)| as \\d| com sucesso| at \\d)|" +
        "\\b(?:entrega|pedido|download|viagem|corrida|envio) (?:foi )?(?:concluid|finalizad|completad|encerrad)|\\b(?:entrega|viagem|corrida) (?:foi )?realizada\\b(?! pel| por)|\\bvoce chegou\\b|\\bchegou ao (?:seu )?destino|\\b(?:trip|ride|order|download|delivery) (?:is )?complete|\\bviaje (?:finalizad|terminad)|\\bbom apetite|\\benjoy your (?:meal|order)")
    private val AINDA_NAO = Regex("\\b(?:nao|sera|ser|seja|sendo|for|quando|apos|assim que|not|be|when|once|ate|para|sin|cuando) (?:(?:o |seu )?pedido )?(?:foi |ser |for |e )?(?:entregue|delivered|entregado)|\\bentregue (?:ate|em breve|amanha|hoje ate|entre|o codigo|seu codigo)|\\bfor entregue|\\bentregue (?:ao? |para (?:o |a )?)(?:entregador|motoboy|transportadora|correios)|\\bquase entregue|\\b(?:being|yet been|n.t been|almost) delivered|\\b(?:when|once) .{0,30}delivered")
    private val MORREU = Regex("\\b(?:pedido|entrega|viagem|corrida|compra|order|trip|ride|viaje)\\b.{0,40}\\b(?:cancelad[ao]|cancell?ed)\\b|\\bcancelamos (?:seu|sua)|\\bcancelou (?:a|o|sua|seu) (?:corrida|viagem|pedido)")
    fun concluiu(s: String): Boolean { val t = limpo(s); return t.tem(FEITO) && !t.tem(AINDA_NAO) }
    private val VIVE = Regex("\\b(?:nao|pode|podera|not|can) (?:foi |pode |podera |mais |ser |sera |be )*(?:cancelad|cancell?ed)|\\b(?:se|caso) .{0,40}\\b(?:for|seja) cancelad")
    /** Pedir nota é o fim: o app não conta mais nada deste pedido. */
    private val NOTA = Regex("\\bavalie\\b|\\bcomo foi (?:a |o )?(?:sua|seu)\\b|\\brate your\\b|\\bhow was your\\b")
    fun avalia(s: String) = limpo(s).tem(NOTA)
    fun cancelou(s: String): Boolean { val t = limpo(s); return t.tem(MORREU) && !t.tem(VIVE) }

    /** Download acaba quando o app fala do download: "Trabalho entregue.pdf" é só o nome do arquivo. */
    private val BAIXOU = Regex("\\b(?:download|envio|upload|instalacao|transferencia) (?:foi |is )?(?:conclui|finaliz|complet)|\\barquivos? (?:baixado|enviado|recebido)")
    fun baixou(s: String) = limpo(s).tem(BAIXOU)

    // 2. O 99 leva gente e comida no mesmo pacote
    private val DE_COMIDA = Regex("\\b(?:pedido|restaurante|loja|entregador[a]?|entrega|comida|order|courier|repartidor)\\b")
    private val DE_CORRIDA = Regex("\\b(?:corrida|viagem|motorista|passageiro|embarque|ride|trip|driver|viaje|conductor)\\b")
    fun doisEmUm(pacote: String, s: String): Assunto? { if (pacote !in setOf("com.taxis99", "com.didiglobal.passenger", "com.ubercab")) return null
        val t = limpo(s); return if (t.tem(DE_COMIDA) && !t.tem(DE_CORRIDA)) Assunto.ENTREGA else Assunto.CORRIDA }

    // 3. Etapas: a frase mais avançada ganha; o nome do restaurante sozinho não diz nada
    private val ATE_LOJA = Regex("(?:a caminho|indo|chegando|chegou|proximo|perto|on the way|heading) (?:do |da |ao |a |no |na |ate o |ate a |to the )?(?:restaurante|loja|mercado|estabelecimento|restaurant|store)|chegou para (?:retirar|coletar|buscar|pegar)")
    private val RUA = Regex("saiu para|a caminho|chegando|chegou|em rota|retirou|coletou|pegou (?:o |seu )?pedido|esta indo|out for delivery|on (?:the|its|their) way|picked up|arriving|arrived|nearby|en camino|va en camino|llegando|llego|recogio|" +
        "pedido saiu|retirado pel[oa] (?:entregador|motoboy|parceir)|(?:entregador[a]?|motoboy) .{0,20}com (?:o )?seu pedido|(?:entregador[a]?|motoboy|pedido) (?:ja )?(?:esta )?(?:bem |muito )?(?:proximo|perto)\\b")
    private val COZINHA = Regex("prepar(?!e )|cozinha|separando|em separacao|pronto|\\bcoletar\\b|\\bna loja\\b|esta no restaurante|ready|cooking|cocina|(?:buscando|procurando|aguardando) (?:um )?entregador|looking for a (?:courier|driver)")
    private val ACEITO = Regex("confirmad|confirmou|recebemos|recebid|aceit|aguardando (?:a |o )?(?:confirmacao|aprovacao|pagamento|aceite|restaurante|loja)|realizado|confirmed|received|accepted|placed|aceptad|recibid")
    private val VIAJA = Regex("viagem (?:iniciada|em andamento|comecou)|em viagem|(?:do|ao|para o) (?:seu )?destino|boa viagem|on trip|heading to|enjoy your ride|en viaje|hacia (?:tu|el) destino")
    private val VEM = Regex("a caminho|chega em|chegando|chegou|esperando|aguardando voce|encontre|aceit|motorista (?:encontrado|definido|confirmado)|on (?:the|their) way|arriving|arrives|arrived|waiting|meet your|\\d+ min(?:utes)? away|\\d+ ?min(?:utos?)? de distancia|en camino|llegando|llega en|llego")
    private val PROCURA = Regex("procurando|buscando|encontrando|solicitad|finding|looking for|requesting")
    private val PORTA = Regex("saiu para|rota de entrega|chega hoje|aguardando retirada|disponivel para retirada|out for delivery|arriving today|llega hoy|en reparto")
    private val ESTRADA = Regex("em transito|a caminho|transferencia|encaminhad|enviado|in transit|shipped|on the way|en camino|en transito")
    private val POSTADO = Regex("postad|prepar|confirmad|recebemos|etiqueta|confirmed|label created")
    fun etapa(a: Assunto, s: String): Int { val t = limpo(s)
        if (a == Assunto.ENTREGA || a == Assunto.ENCOMENDA || a == Assunto.CORRIDA) { if (cancelou(s)) return -1; if (concluiu(s)) return 3 }
        return when (a) {
            Assunto.ENTREGA -> when { t.tem(ATE_LOJA) -> 1; t.tem(RUA) -> 2; t.tem(COZINHA) -> 1; t.tem(ACEITO) -> 0; else -> -1 }
            Assunto.ENCOMENDA -> when {
                t.tem(PORTA) -> 2
                t.tem(ESTRADA) -> 1
                t.tem(POSTADO) -> 0; else -> -1 }
            Assunto.CORRIDA -> when { t.tem(VIAJA) -> 2; t.tem(VEM) -> 1; t.tem(PROCURA) -> 0; else -> -1 }
            else -> -1 } }

    // 3b. Na porta: o entregador ou o motorista chegou até a pessoa, e não ao restaurante
    private val NA_PORTA = Regex("\\b(?:chegou|esta (?:ja )?(?:na portaria|na porta|no local|no ponto|te esperando|te aguardando)|(?:esperando|aguardando) (?:por )?voce(?! [a-z]{3,}r\\b)|(?:is|has|have) (?:here|arrived)|is waiting|llego)\\b")
    private val NAO_PORTA = Regex("(?:chegou|chegar|llego|arrived) (?:ao?|na|no|ate o|ate a|al|a la|at|at the) (?:restaurante?|loja|mercado|estabelecimento|cozinha|parceiro|destino|tienda|store|destination)\\b|chegou para |chegou (?:a hora|(?:um |uma |o |a |seu |sua )?(?:cupom|oferta|promo|vez|novidade))|voce chegou|" +
        "\\b(?:nao|quase|quando|assim que|se|when|once|not) .{0,25}(?:cheg|arriv|here)|de (?:retirada|coleta)\\b|\\bbalcao\\b|\\bpronto\\b|\\bna loja\\b|\\bno restaurante\\b")
    fun naPorta(s: String): Boolean { val t = limpo(s); return t.tem(NA_PORTA) && !t.tem(NAO_PORTA) && !concluiu(s) && !cancelou(s) }

    // 3c. Previsão escrita na frase. Só com palavra de chegada, e nada na dúvida: um número errado é pior que o anel
    private val FALA_CHEGA = Regex("cheg|previs|a caminho|distancia|arriv|away|llega|\\bfalta")
    private val NAO_PREV = Regex("\\bha \\d+ ?min|min(?:utos?)? (?:atras|de atraso|gratis|para (?:cancelar|avaliar|pedir))|\\bespera\\b.{0,20}\\bmin|atrasad|cancel")
    private val MINUTOS = Regex("(?<![\\d:.,/#])(?:(\\d{1,2}) ?h(?:oras?)? ?(?:e )?)?(?:\\d{1,3} ?(?:-|–|a|e) ?)?(\\d{1,3}) ?min(?:utos?|utes|s)?\\b")
    private val EM_HORAS = Regex("\\b(?:em|faltam?|in) (\\d{1,2})h(\\d{2})\\b")
    private val RELOGIO = Regex("(?<![\\d:])([01]?\\d|2[0-3])(?::|h)([0-5]\\d)(?![\\d:])"); private val FAIXA = Regex(" ?(?:-|–|a|e|ate|and|to) ?(?:as )?")
    /** Minutos que faltam (o maior da faixa) ou a hora de chegada (a última da faixa). */
    data class Previsao(val min: Int = 0, val hora: String = "")
    fun previsao(s: String): Previsao? { val t = limpo(s); if (!t.tem(FALA_CHEGA) || t.tem(NAO_PREV) || concluiu(s)) return null
        (MINUTOS.find(t) ?: EM_HORAS.find(t))?.let { m -> return ((m.groupValues[1].toIntOrNull() ?: 0) * 60 + m.groupValues[2].toInt()).takeIf { it in 1..180 }?.let { Previsao(it) } }
        val h = RELOGIO.findAll(t).toList() // duas horas soltas: uma pode ser a do pedido
        if (h.isEmpty() || h.size > 2 || h.size == 2 && !FAIXA.matches(t.substring(h[0].range.last + 1, h[1].range.first))) return null
        return Previsao(hora = h.last().run { "${groupValues[1]}:${groupValues[2]}" }) }

    // 3d. Andamento só no texto: "Enviando… 45%", "Baixando 3 de 10". "Carregando" fica de fora: é a bateria
    private val ANDANDO = Regex("baixando|enviando|instalando|exportando|processando|sincronizando|downloading|uploading|exporting|installing")
    private val PORCENTO = Regex("(?<![\\d.,])(\\d{1,3})(?:[.,]\\d+)? ?%"); private val DE_TANTOS = Regex("(?<![\\d.,/])(\\d{1,4}) (?:de|of) (\\d{1,4})(?![\\d.,/]*\\d)")
    fun fracaoDita(s: String): Float? { val t = limpo(s); if (!t.tem(ANDANDO)) return null
        PORCENTO.find(t)?.let { return it.groupValues[1].toInt().takeIf { v -> v <= 100 }?.div(100f) }
        return DE_TANTOS.find(t)?.let { val a = it.groupValues[1].toFloat(); val b = it.groupValues[2].toFloat(); if (b >= 2 && a <= b) a / b else null } }

    // 4. Aviso comum (sem "ongoing") que conta uma etapa de pedido
    private val COMPRAS = setOf("br.com.brainweb.ifood", "com.taxis99", "com.grability.rappi", "com.cerveceriamodelo.modelonow", "com.ubercab.eats", "com.ubercab")
    private val PROPAGANDA = Regex("cupom|desconto|\\bpromo|oferta|gratis|cashback|\\d+ ?% ?(?:off|de)|\\boff\\b|r\\$ ?\\d|clube|aproveit|bateu a fome|que tal|avalie|como foi|carrinho|sacola|\\?|\\bfaca\\b|\\bpeca\\b|\\bpedir\\b|favorit|preferid|repetid|\\bnovidade|mais barat|na sua cidade|\\bmensagem\\b|coupon|discount|\\bfree\\b|\\bdeals?\\b")
    private val CANAL = Regex("\\bpromo|\\bofertas?\\b|marketing|publicidade|\\bcupo(?:m|ns)\\b|\\bdescontos?\\b|newsletter|\\bdeals?\\b")
    private val UTIL = Regex("pedido|entrega|corrida|viage|compra|pagamento|conta\\b|seguranca|transac|conversa|\\bchat\\b|\\border")
    /** O app, ou o Android, separou este aviso como propaganda. Canal que mistura oferta com assunto útil não conta. */
    fun propaganda(categoria: String?, canal: String?, nome: String?): Boolean { if (categoria == "promo" || categoria == "recommendation" || canal == "android.app.promotions" || canal == "android.app.recs") return true
        val t = limpo(nome.orEmpty()); return t.tem(CANAL) && !t.tem(UTIL) }
    private val MEU = Regex("\\b(?:seu|sua|your|tu|o|a) (?:pedido|entregador[a]?|entrega|motorista|corrida|viagem|order|courier|driver|ride)\\b|^(?:pedido|entregador[a]?|motorista|order) ")
    fun avisoDePedido(pacote: String, s: String): Boolean { val t = limpo(s)
        if (pacote !in COMPRAS || t.tem(PROPAGANDA) || !t.tem(MEU) || concluiu(s) || cancelou(s)) return false
        return etapa(doisEmUm(pacote, s) ?: Assunto.ENTREGA, s) >= 0 }
    /** Já existe um pedido [aberto] deste app: basta a frase falar dele, mesmo sem dizer a etapa. */
    fun continua(pacote: String, s: String, aberto: Assunto): Boolean { val t = limpo(s)
        return pacote in COMPRAS && t.tem(MEU) && !t.tem(PROPAGANDA) && !concluiu(s) && !cancelou(s) && (doisEmUm(pacote, s) ?: aberto) == aberto }
    fun validade(a: Assunto) = if (a == Assunto.CORRIDA) 30 * 60_000L else 90 * 60_000L

    // 5. Gravação
    data class Gravacao(val tela: Boolean, val parada: Boolean)
    private val DE_VOZ = setOf("com.sec.android.app.voicenote", "com.google.android.apps.recorder")
    private val DE_TELA = setOf("com.samsung.android.app.smartcapture", "com.samsung.android.app.screenrecorder", "com.android.systemui")
    private val GRAVANDO = Regex("\\bgravando\\b|gravacao (?:de tela |de voz )?em andamento|\\brecording\\b|\\bgrabando\\b")
    private val SALVOU = Regex("\\bsalv[ao]\\b|processando|\\berro\\b|\\bsaved|saving|processing|error|guardad|procesando")
    private val PAROU = Regex("pausad|paused|en pausa|em pausa")
    private val TOCA = Regex("\\breproduz|\\btocando|\\bplaying|playback")
    fun gravador(pacote: String) = pacote in DE_VOZ || pacote in DE_TELA
    fun gravacao(pacote: String, s: String, acoes: List<String>, conta: Boolean): Gravacao? {
        val t = limpo(s); val b = acoes.map(::limpo); val voz = pacote in DE_VOZ; val tela = pacote in DE_TELA
        if (!voz && !tela || t.tem(SALVOU) || t.tem(TOCA)) return null
        val retoma = b.any { it.startsWith("retomar") || it.startsWith("continuar") || it.startsWith("resume") || it.startsWith("reanudar") }
        val para = b.any { it.startsWith("parar") || it.startsWith("stop") || it.startsWith("detener") || it.startsWith("concluir") || it.startsWith("salvar") || it.startsWith("save") || it.startsWith("pausar") || it.startsWith("pause") }
        if (!(t.tem(GRAVANDO) || t.tem(PAROU) || voz && (conta || retoma || para))) return null
        return Gravacao(tela, t.tem(PAROU) || retoma) }

    // 6. Chamada sem categoria: o Telegram em conversa
    private val FALANDO = Regex("ongoing (?:telegram|voice|video|conference)|(?:chamada|ligacao)(?: de (?:voz|video)| do telegram)? em (?:andamento|curso)|(?:llamada).{0,20}en curso|telegram (?:video )?call")
    private val DESLIGA = Regex("encerrar|desligar|end call|hang up|finalizar|colgar|terminar|\\bleave\\b|\\bsair\\b")
    private val OUTRA = Regex("localizacao|location|\\bweb\\b|backup|mensagem de voz|voice message")
    val FALAM = setOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram", "com.whatsapp", "com.whatsapp.w4b")
    fun falando(pacote: String, s: String, acoes: List<String>) = pacote in FALAM &&
        acoes.any { limpo(it).tem(DESLIGA) } && (limpo(s).let { it.tem(FALANDO) || acoes.size == 1 && !it.tem(OUTRA) })

    // 7. Roteador
    private val PONTO = Regex("ponto de acesso|roteador|\\bhotspot\\b|\\btethering\\b|ancoragem|punto de acceso|conexion compartida")
    private val DESLIGOU = Regex("desativad|disabled|inhabilitad")
    private val LIGADOS = Regex("(\\d{1,2}) (?:dispositivos?|aparelhos?|devices?) (?:conectad|connected)")
    fun ponto(pacote: String) = pacote == "android" || pacote == "com.android.systemui" || pacote == "com.android.settings" || "tethering" in pacote
    /** Aparelhos ligados; 0 quando o sistema não diz quantos; nulo quando não é roteador. */
    fun roteador(pacote: String, s: String): Int? { val t = limpo(s)
        if (!ponto(pacote) || !t.tem(PONTO) || t.tem(DESLIGOU)) return null
        return LIGADOS.find(t)?.groupValues?.get(1)?.toInt() ?: 0 }

    // 8. Linha de chegada do mapa: "12 min · 5,2 km · 15:52", em qualquer ordem
    data class Chegada(val falta: String, val distancia: String, val hora: String)
    private val SEPARA = Regex("\\s+[·•\\-–—|]\\s+"); private val HORA = Regex("\\b\\d{1,2}:\\d{2}(?: ?[AaPp][Mm])?\\b")
    private val FALTA = Regex("^(?:\\d+ ?h(?:r|rs|oras?)? ?)?(?:\\d+ ?min)?$"); private val LONGE = Regex("^\\d+(?:[.,]\\d+)? ?(?:km|m|mi|ft)$", RegexOption.IGNORE_CASE)
    fun chegada(sub: String): Chegada? { val p = SEPARA.split(VAO.replace(sub, " ").trim()).filter { it.isNotBlank() }
        val f = p.firstOrNull { it.any(Char::isDigit) && FALTA.matches(it.lowercase()) }.orEmpty(); val d = p.firstOrNull { LONGE.matches(it) }.orEmpty(); val h = p.firstNotNullOfOrNull { HORA.find(it)?.value }.orEmpty()
        return if (listOf(f, d, h).count { it.isNotEmpty() } >= 2) Chegada(f, d, h) else null }

    // 9. Botões de chamada: palavra inteira, para "Suspender" não virar "End" nem "Responder com mensagem" virar atender
    private val NAO = Regex("\\b(?:recusar|rejeitar|encerrar|desligar|finalizar|decline|reject|hang ?up|end|leave|rechazar|colgar)\\b")
    private val SIM = Regex("\\b(?:atender|aceitar|answer|accept|contestar|aceptar)\\b|^responder$")
    private val MIC = Regex("\\b(?:mudo|silenciar|mute|unmute|microfone|microphone|ativar som|silencio)\\b")
    private val ALTO = Regex("viva[- ]?voz|alto[- ]?falante|speaker|altavoz")
    fun tom(s: String): Tom { val t = limpo(s); return if (t.tem(NAO)) Tom.NAO else if (t.tem(SIM)) Tom.SIM else Tom.NEUTRO }
    /** Mudo ou viva-voz. [sentido] 6 e 7 são o "mudo" e o "ativar som" do próprio Android. */
    fun deVoz(s: String, sentido: Int): Boolean { val t = limpo(s); return sentido == 6 || sentido == 7 || t.tem(MIC) || t.tem(ALTO) }
    /** Três botões cabem no cartão: encerrar e atender nunca podem ser os cortados. */
    fun arrumar(l: List<Botao>): List<Botao> { val nao = l.filter { it.tom == Tom.NAO }.take(1); val sim = l.filter { it.tom == Tom.SIM }.take(1)
        return l.filter { it.tom == Tom.NEUTRO }.take(3 - nao.size - sim.size) + nao + sim }
    /** "Ongoing Telegram call": o título não diz com quem é, o nome está no texto. */
    fun semNome(titulo: String) = limpo(titulo).tem(FALANDO)

    // 10. Relógio tocando
    private val CALA = Regex("\\b(?:parar|stop|dispensar|dismiss|descartar|encerrar|detener|desligar|desativar|silenciar|silence|ignorar)\\b")
    private val SONECA = Regex("\\b(?:soneca|adiar|snooze|posponer|repetir)\\b")
    private val CORRE = Regex("\\b(?:pausar|pause|retomar|continuar|resume|reanudar|volta|lap)\\b")
    /** Alarme ou timer tocando agora. "Próximo alarme" só tem Dispensar e não abre tela; timer correndo tem Pausar. */
    fun tocando(telaCheia: Boolean, categoria: String?, acoes: List<String>): Boolean { val b = acoes.map(::limpo)
        return b.none { it.tem(CORRE) } && (telaCheia || categoria == "alarm" && b.any { it.tem(SONECA) } && b.any { it.tem(CALA) }) }
    fun cala(acoes: List<String>) = acoes.any { limpo(it).let { t -> t.tem(CALA) || t.tem(SONECA) } }

    // 11. Tempo escrito no texto, em ms: "Gravando 01:23"
    private val ESCRITO = Regex("(?<![\\d:])(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})(?![\\d:])")
    fun tempoDito(s: String): Long? = ESCRITO.find(s)?.destructured?.let { (h, m, seg) -> if (seg.toInt() > 59) null else ((h.toLongOrNull() ?: 0) * 3600 + m.toLong() * 60 + seg.toLong()) * 1000 }
    fun semTempo(s: String) = VAO.replace(ESCRITO.replace(s, ""), " ").trim(' ', '-', '·', '•', '|', ':')
}
