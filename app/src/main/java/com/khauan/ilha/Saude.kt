package com.khauan.ilha

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.security.advancedprotection.AdvancedProtectionManager
import android.service.notification.NotificationListenerService

/**
 * Mantém a ilha viva. Duas quedas em dois minutos fazem o Android deixar o serviço parado por meia hora: depois de uma queda a ilha volta
 * só com o básico pelo tempo de não cair de novo, e por dez minutos se as quedas se repetem.
 */
object Saude {
    private const val MIN = 60_000L
    private fun sp(c: Context) = c.getSharedPreferences("saude", Context.MODE_PRIVATE)
    /** Até quando vale o básico, no relógio desde o boot. */
    @Volatile private var ate = 0L
    /** A tela acendeu: a espera do Handler para no sono profundo, o prazo não. */
    fun acendeu() { if (ate != 0L && !seguro) { ate = 0L; NotifService.ativo?.reavaliar(); Central.voltou() } }
    val seguro get() = ate != 0L && SystemClock.elapsedRealtime() < ate
    /** Minutos que faltam para a ilha voltar completa; zero fora do modo seguro. */
    val faltam get() = if (seguro) ((ate - SystemClock.elapsedRealtime() + MIN - 1) / MIN).toInt() else 0

    /** Quanto tempo ficar no básico, pelas horas das últimas quedas. */
    fun pausa(quedas: List<Long>, agora: Long): Long {
        val l = quedas.filter { it in agora - 30 * MIN..agora }; val ultima = l.maxOrNull() ?: return 0
        return (ultima + (if (l.size > 1) 10 * MIN else 5 * MIN / 2) - agora).coerceAtLeast(0)
    }
    private val BASICO = setOf(Tipo.CHAMADA, Tipo.ALARME, Tipo.TIMER, Tipo.CRONOMETRO, Tipo.LANTERNA, Tipo.CARGA, Tipo.FRACA, Tipo.SOM, Tipo.FONE, Tipo.FOCO, Tipo.REDE, Tipo.DESBLOQUEIO)
    fun basico(i: Item) = i.tipo in BASICO || i.chave == Relogio.FIM
    /** Depois de uma queda só, a mensagem ainda aparece, sem foto nem botões. Com quedas repetidas, a própria mensagem pode ser a causa: aí ela espera. */
    @Volatile private var repete = false
    fun simples(i: Item) = if (seguro && i.tipo == Tipo.NOTIFICACAO) i.copy(capa = null, botoes = emptyList(), conversa = emptyList()) else i
    fun deixa(i: Item) = !seguro || basico(i) || !repete && (i.tipo == Tipo.NOTIFICACAO || i.tipo == Tipo.RECADO)

    fun quedas(s: String?) = s.orEmpty().split(",").mapNotNull { it.toLongOrNull() }
    /** Só o tipo do erro e o ponto do código. A mensagem fica de fora: pode trazer texto de uma notificação. */
    fun ponto(e: Throwable): String {
        var raiz = e; var n = 0; while (n++ < 8) raiz = raiz.cause ?: break
        val o = raiz.stackTrace.firstOrNull { "com.khauan" in it.className } ?: e.stackTrace.firstOrNull { "com.khauan" in it.className } ?: raiz.stackTrace.firstOrNull()
        return raiz.javaClass.simpleName + (o?.let { tr(" em ${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}", " at ${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}") } ?: "")
    }

    /** Primeira coisa do processo: se a ilha caiu há pouco, o resto já sobe sabendo. */
    fun iniciar(c: Context) {
        runCatching {
            val t = System.currentTimeMillis(); val q = quedas(sp(c).getString("quedas", null)); val falta = pausa(q, t); repete = q.count { it in t - 30 * MIN..t } > 1
            if (falta > 0) { ate = SystemClock.elapsedRealtime() + falta; Handler(Looper.getMainLooper()).postDelayed({ ate = 0L; NotifService.ativo?.reavaliar(); Central.voltou() }, falta) }
        }
        val antes = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            // commit, e não apply: o processo termina logo em seguida.
            runCatching { val p = sp(c); p.edit().putString("quedas", (quedas(p.getString("quedas", null)) + System.currentTimeMillis()).takeLast(5).joinToString(",")).putString("onde", ponto(e)).commit() }
            antes?.uncaughtException(t, e)
        }
    }

    // ---- só com a tela Saúde aberta ----
    /** Da última parada: motivo, hora e, se foi erro da ilha, onde. */
    data class Parada(val motivo: String, val em: Long, val onde: String)
    fun ultimaParada(c: Context): Parada? = runCatching {
        val i = c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(c.packageName, 0, 5).firstOrNull() ?: return null
        Parada(motivo(i.reason, i.description.orEmpty()), i.timestamp, if (i.reason == ApplicationExitInfo.REASON_CRASH) sp(c).getString("onde", null).orEmpty() else "")
    }.getOrNull()
    fun motivo(razao: Int, detalhe: String) = when {
        razao == ApplicationExitInfo.REASON_LOW_MEMORY || razao == 17 || "MemoryLimiter" in detalhe -> tr("Faltou memória no celular", "The phone ran out of memory")
        razao == ApplicationExitInfo.REASON_CRASH || razao == ApplicationExitInfo.REASON_CRASH_NATIVE -> tr("Um erro da ilha", "An island error")
        razao == ApplicationExitInfo.REASON_ANR -> tr("A ilha travou", "The island froze")
        razao == 15 || razao == 16 -> tr("O app foi atualizado ou alterado", "The app was updated or changed") // do Android 14 em diante
        razao == ApplicationExitInfo.REASON_USER_REQUESTED || razao == ApplicationExitInfo.REASON_USER_STOPPED -> tr("Foi fechada à força", "It was force closed")
        razao == ApplicationExitInfo.REASON_PERMISSION_CHANGE -> tr("Uma permissão mudou", "A permission changed")
        else -> tr("O sistema encerrou", "The system closed it")
    }
    /** Quanto esperar para pedir o leitor de volta: zero é agora, nulo é parar. São três pedidos, a um minuto um do outro, e só o primeiro com a tela apagada. */
    fun insistir(agora: Long, ultimo: Long, feitos: Int, tela: Boolean): Long? = if (feitos >= 3 || feitos > 0 && !tela) null else (ultimo + MIN - agora).coerceAtLeast(0)
    /** Do Android 17 em diante ela barra todo serviço de acessibilidade que não seja feito para quem tem deficiência. */
    fun protecaoAvancada(c: Context) = Build.VERSION.SDK_INT >= 37 && runCatching { c.getSystemService(AdvancedProtectionManager::class.java).isAdvancedProtectionEnabled }.getOrDefault(false)
    /**
     * Pedir só para religar não faz nada quando o sistema desistiu do leitor: ele precisa ser solto antes. Isso existe do Android 14 em
     * diante; nos anteriores fica o pedido simples.
     */
    fun religarLeitor(c: Context) {
        val eu = ComponentName(c, NotifService::class.java)
        runCatching { if (Build.VERSION.SDK_INT >= 34) NotificationListenerService.requestUnbind(eu) }
        runCatching { NotificationListenerService.requestRebind(eu) }
    }
}
