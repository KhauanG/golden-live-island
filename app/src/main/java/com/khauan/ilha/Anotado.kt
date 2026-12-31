package com.khauan.ilha

import android.app.Notification
import android.service.notification.StatusBarNotification

/**
 * Formato das notificações ao vivo que chegaram, para conferir uma regra no próprio celular. Desligado de fábrica, só na memória, até 40 linhas.
 * Texto só de apps de pedido, mapa, relógio, gravador e do sistema, com os números trocados por 9; de qualquer outro app fica só o tamanho.
 */
object Anotado {
    private const val MAX = 40
    private val linhas = ArrayDeque<String>()
    fun lista(): List<String> = synchronized(linhas) { linhas.toList() }
    fun limpar() = synchronized(linhas) { linhas.clear() }

    private val NUMERO = Regex("\\d"); private val ALVOS = listOf("ifood", "rappi", "taxis99", "99food", "ubercab", "modelonow", "didi", "mercadolibre", "apps.maps", "waze", "clock", "voicenote", "apps.recorder", "smartcapture", "screenrecorder", "tethering", "com.android.systemui", "shealth", "strava")
    fun conhecido(pacote: String) = ALVOS.any { it in pacote }
    /** Endereço, telefone e código viram 9; fora dos apps conhecidos nem as palavras ficam. */
    fun mascara(s: String?, mostra: Boolean): String = if (s.isNullOrEmpty()) "" else if (mostra) NUMERO.replace(s.take(120).replace('\n', ' '), "9") else "(${s.length})"
    /** A mesma linha não entra duas vezes: um download repetiria tudo a cada segundo. */
    fun guardar(l: String) = synchronized(linhas) { if (l !in linhas) { linhas.addLast(l); if (linhas.size > MAX) linhas.removeFirst() } }

    /** Só o jeito da ligação, sem nome nem texto. [ha]: segundos entre o relógio do app e a publicação, de 5 em 5 para a mesma ligação não encher a lista. */
    fun ligacao(tipo: Int, oficiais: List<String>, calada: Boolean, ha: Long) = " | ligacao tipo=$tipo oficiais=$oficiais ${if (calada) "chamando" else "falando"} relogio=${(ha / 5 * 5).coerceIn(-5, 60)}s"

    fun por(s: StatusBarNotification, virou: Tipo?) {
        val n = s.notification; val x = n.extras; val alvo = conhecido(s.packageName)
        val viva = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or 0x00040000) != 0 || x.keySet().any { it.startsWith(SAMSUNG) }
        val chama = n.category == Notification.CATEGORY_CALL || x.containsKey("android.callType")
        if (!viva && !alvo && !chama || x.containsKey(Notification.EXTRA_MESSAGES) || n.category == Notification.CATEGORY_MESSAGE) return // conversa nunca é anotada
        val texto = alvo && n.category != Notification.CATEGORY_CALL
        fun t(k: String) = mascara(x.getCharSequence(k)?.toString(), texto)
        val chaves = x.keySet().filter { it.startsWith(SAMSUNG) || it.startsWith("android.progress") || it.startsWith("android.metrics") }.map { it.removePrefix(SAMSUNG) }.sorted()
        guardar("${s.packageName} → ${virou ?: "nada"} | canal=${mascara(n.channelId, alvo)} cat=${n.category} flags=${Integer.toHexString(n.flags)} modelo=${x.getCharSequence(Notification.EXTRA_TEMPLATE)?.toString()?.substringAfterLast('$').orEmpty()}" +
            " tit=[${t(Notification.EXTRA_TITLE)}] txt=[${t(Notification.EXTRA_TEXT)}] sub=[${t(Notification.EXTRA_SUB_TEXT)}] curto=[${t("android.shortCriticalText")}] conta=${x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)} barra=${x.getInt(Notification.EXTRA_PROGRESS_MAX) > 0}" +
            " telaCheia=${n.fullScreenIntent != null} botoes=${n.actions.orEmpty().map { mascara(it.title?.toString(), texto) }} chaves=$chaves" + if (chama) ligacao(x.getInt("android.callType", 0), listOf("answer", "decline", "hangUp").filter { x.containsKey("android.${it}Intent") }, Ligacao.calada(x.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()), (s.postTime - n.`when`) / 1000) else "")
    }
}
