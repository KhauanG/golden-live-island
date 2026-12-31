package com.khauan.ilha

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager

class App : Application() {
    override fun onCreate() {
        super.onCreate(); Saude.iniciar(this); Idioma.conferir(resources.configuration.locales[0])
        Ajustes.iniciar(this)
        val som = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("timer", tr("Fim do timer", "Timer finished"), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(som, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); enableVibration(true)
            })
        Relogio.restaurar(this); Novidades.limpar(this); Novidades.agendar(this)
    }
    override fun onConfigurationChanged(n: android.content.res.Configuration) { super.onConfigurationChanged(n); Idioma.conferir(n.locales[0]) }
}

/** Timer e cronômetro próprios. O fim do timer usa o alarme do sistema, então toca mesmo com a tela apagada. */
object Relogio {
    const val TIMER = "ilha.timer"; const val CRONO = "ilha.crono"; const val FIM = "ilha.fim"
    private fun sp(c: Context) = c.getSharedPreferences("relogio", Context.MODE_PRIVATE)
    private fun pi(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(c, TimerReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    /** Começa outro timer direto do aviso de fim. */
    private fun outra(c: Context, k: Int, ms: Long) = PendingIntent.getBroadcast(c, k, Intent(c, TimerReceiver::class.java).setAction(DE_NOVO).putExtra("ms", ms).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    const val DE_NOVO = "de novo"
    fun deNovo(c: Context, ms: Long) { if (ms <= 0) return; calar(c); if (Central.aviso.value?.chave == FIM) Central.fecharAviso(); iniciar(c, ms) }
    private const val TOCA = 45
    private val LARANJA = 0xFFFF9F0A.toInt()

    private fun salvar(c: Context, i: Item?, chave: String) {
        val e = sp(c).edit()
        if (i == null) { e.remove(chave); Central.tirar(chave) } else { e.putString(chave, "${i.base};${i.pausadoEm};${i.total}"); Central.por(i) }
        e.apply()
    }
    private fun itemTimer(base: Long, pausado: Long, total: Long) = Item(TIMER, Tipo.TIMER, "Timer", cor = LARANJA, base = base, regressiva = true, pausadoEm = pausado, total = total)
    private fun itemCrono(base: Long, pausado: Long) = Item(CRONO, Tipo.CRONOMETRO, tr("Cronômetro", "Stopwatch"), cor = LARANJA, base = base, pausadoEm = pausado)

    fun iniciar(c: Context, ms: Long, total: Long = ms, avisa: Boolean = true) {
        val fim = System.currentTimeMillis() + ms
        salvar(c, itemTimer(fim, -1, total), TIMER)
        runCatching { c.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(fim, null), pi(c)) }.onFailure { android.util.Log.w("Ilha", "alarme", it) }
        val nm = c.getSystemService(NotificationManager::class.java)
        if (avisa && (!nm.areNotificationsEnabled() || nm.getNotificationChannel("timer")?.importance == NotificationManager.IMPORTANCE_NONE))
            android.widget.Toast.makeText(c, tr("Sem permissão de notificação, o timer não vai tocar", "Without notification permission the timer won't ring"), android.widget.Toast.LENGTH_LONG).show()
    }
    /** Com um timer correndo, os botões do painel somam tempo em vez de apagar o que está contando. */
    fun somar(c: Context, ms: Long) {
        val i = Central.continuos.value[TIMER] ?: return iniciar(c, ms)
        if (i.pausadoEm >= 0) salvar(c, i.copy(pausadoEm = i.pausadoEm + ms, total = i.total + ms), TIMER)
        else iniciar(c, (i.base - System.currentTimeMillis()).coerceAtLeast(0) + ms, i.total + ms)
    }
    fun podeTocar(c: Context) = c.getSystemService(NotificationManager::class.java).let { it.areNotificationsEnabled() && (it.getNotificationChannel("timer")?.importance ?: 0) >= NotificationManager.IMPORTANCE_DEFAULT }
    fun calar(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(7)
    fun cancelar(c: Context) { c.getSystemService(AlarmManager::class.java).cancel(pi(c)); salvar(c, null, TIMER) }
    fun cronometro(c: Context) = salvar(c, itemCrono(System.currentTimeMillis(), -1), CRONO)
    fun zerarCrono(c: Context) = salvar(c, null, CRONO)
    fun alternar(c: Context, i: Item) {
        val agora = System.currentTimeMillis()
        if (i.chave == TIMER) {
            if (i.pausadoEm >= 0) iniciar(c, i.pausadoEm, i.total)
            else { c.getSystemService(AlarmManager::class.java).cancel(pi(c)); salvar(c, i.copy(pausadoEm = (i.base - agora).coerceAtLeast(0)), TIMER) }
        } else salvar(c, if (i.pausadoEm >= 0) i.copy(base = agora - i.pausadoEm, pausadoEm = -1) else i.copy(pausadoEm = agora - i.base), CRONO)
    }
    fun restaurar(c: Context) {
        fun ler(k: String) = sp(c).getString(k, null)?.split(";")?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 3 }
        ler(TIMER)?.let { (b, p, t) ->
            val falta = b - System.currentTimeMillis()
            if (p >= 0) Central.por(itemTimer(b, p, t)) else if (falta > 0) iniciar(c, falta, t, false)
            else if (falta > -12 * 3_600_000L) terminou(c) else sp(c).edit().remove(TIMER).apply() // acabou com o celular desligado: avisa ao ligar
        }
        ler(CRONO)?.let { (b, p, _) -> Central.por(itemCrono(b, p)) }
    }
    fun terminou(c: Context) {
        // Já avisado ao abrir o processo, ou pausado e esticado no último instante, com o alarme antigo a caminho.
        val v = sp(c).getString(TIMER, null)?.split(";")?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 3 } ?: return
        if (v[1] >= 0 || v[0] > System.currentTimeMillis() + 500) return
        val total = v[2].coerceAtLeast(1_000); salvar(c, null, TIMER)
        val abrir = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(NotificationManager::class.java).notify(7, android.app.Notification.Builder(c, "timer").setSmallIcon(R.drawable.ic_ilha)
            .setContentTitle(tr("Timer encerrado", "Timer finished")).setContentText(tr("O tempo acabou", "Time's up")).setCategory(android.app.Notification.CATEGORY_ALARM)
            .setContentIntent(abrir).setAutoCancel(true).setTimeoutAfter(TOCA * 1000L).build().apply { flags = flags or android.app.Notification.FLAG_INSISTENT }) // repete o som até dispensar
        Central.avisar(Item(FIM, Tipo.NOTIFICACAO, tr("Timer encerrado", "Timer finished"), tr("O tempo acabou", "Time's up"), nomeApp = NOME, icone = Imagem.app(c, c.packageName), cor = LARANJA,
            botoes = listOf(Botao(tr("Repetir", "Repeat") + if (total % 60_000 == 0L) " ${total / 60_000} min" else "", outra(c, 3, total)), Botao("+1 min", outra(c, 4, 60_000)))), TOCA)
    }
}

class TimerReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = if (i.action == Relogio.DE_NOVO) Relogio.deNovo(c, i.getLongExtra("ms", 0)) else Relogio.terminou(c) }
