package com.khauan.ilha

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

/** Uma versão publicada no GitHub. */
data class Versao(val nome: String, val notas: String, val url: String, val tamanho: Long, val sha256: String)

/** A parte que só faz conta, sem rede nem Android. */
object Versoes {
    private val NUMERO = Regex("\\d{1,6}")
    private fun partes(v: String) = NUMERO.findAll(v.substringBefore('-').substringBefore('+')).map { it.value.toInt() }.toList()
    fun maisNova(a: String, b: String): Boolean {
        val x = partes(a); val y = partes(b); if (x.isEmpty()) return false
        for (k in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(k) { 0 } - y.getOrElse(k) { 0 }; if (d != 0) return d > 0 }
        return false
    }
    /** A resposta de releases/latest. Nulo quando não há um APK deste mesmo repositório nela. */
    fun ler(json: String, repo: String): Versao? = runCatching {
        val o = JSONObject(json); if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val nome = o.getString("tag_name").trim().removePrefix("v"); if (partes(nome).isEmpty()) return null
        val a = o.getJSONArray("assets")
        (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk", true) && doRepo(it.optString("browser_download_url"), repo) && it.optLong("size") in 1..MAXIMO }
            ?.let { Versao(nome.take(20), o.optString("body").takeIf { b -> b != "null" }.orEmpty().take(8000), it.getString("browser_download_url"), it.getLong("size"), it.optString("digest").lowercase().takeIf { d -> d.startsWith("sha256:") }?.removePrefix("sha256:").orEmpty()) }
    }.getOrNull()
    fun doRepo(url: String, repo: String) = url.startsWith("https://github.com/$repo/releases/download/", true) && ".." !in url
    /** As novidades no idioma do app, quando a versão traz "## Português" e "## English"; sem isso, o texto inteiro. Sem os sinais do Markdown. */
    fun notas(corpo: String, ingles: Boolean): String {
        val quer = if (ingles) "english" else "portugu"
        val blocos = corpo.replace("\r", "").split(Regex("(?m)^##? +(?=(?:English|Portugu))"))
        val t = blocos.drop(1).firstOrNull { it.lowercase().startsWith(quer) }?.substringAfter('\n', "") ?: corpo
        return t.lineSequence().map { it.trim().replace(Regex("^#+ *"), "").replace(Regex("^[-*] +"), "• ").replace("**", "").replace("`", "").replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1") }
            .joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim().take(1500)
    }
    const val MAXIMO = 80L * 1024 * 1024; const val DIA = 24 * 3600_000L
    /** Relógio do celular atrasado não pode travar a procura para sempre. */
    fun naHora(agora: Long, ultima: Long) = agora - ultima >= DIA || agora < ultima
}

/**
 * O único lugar do app que usa a internet. Pergunta ao GitHub qual é a última versão e, só com o toque de quem usa, baixa e entrega ao Android para instalar.
 * Nada do que a ilha lê passa por aqui: o pedido não leva nenhum dado do celular.
 */
object Novidades {
    const val REPO = BuildConfig.REPO; const val PAGINA = "https://github.com/$REPO"; const val CANAL = "versao"
    private const val AVISO = 9; private const val TAREFA = 21

    enum class Falha { REDE, ESPERAR, SEM_VERSAO, ARQUIVO, ASSINATURA, INSTALAR, BLOQUEADA }
    sealed interface Estado {
        data object Parado : Estado; data object Procurando : Estado; data object EmDia : Estado
        data class Nova(val v: Versao) : Estado
        data class Baixando(val v: Versao, val pct: Int) : Estado
        data class Instalando(val v: Versao) : Estado
        data class Erro(val f: Falha, val v: Versao? = null) : Estado
    }
    val estado = MutableStateFlow<Estado>(Estado.Parado)
    private val ocupado get() = estado.value.let { it is Estado.Procurando || it is Estado.Baixando || it is Estado.Instalando }
    @Volatile private var parar = false
    private class Erro(val f: Falha) : Exception()

    private fun sp(c: Context) = c.getSharedPreferences("versao", Context.MODE_PRIVATE)
    private fun arquivo(c: Context) = File(c.cacheDir, "nova.apk")
    private fun atual(c: Context) = versao(c)

    /** Uma vez por dia e só na tomada, para não tirar nada da bateria. O Android junta com as outras tarefas dele. */
    fun agendar(c: Context) = runCatching {
        val js = c.getSystemService(JobScheduler::class.java)
        if (!Ajustes.atual.atualizar) js.cancel(TAREFA)
        else if (js.getPendingJob(TAREFA) == null) js.schedule(JobInfo.Builder(TAREFA, ComponentName(c, NovidadesJob::class.java)).setPeriodic(Versoes.DIA).setRequiresCharging(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
    }
    /** Ao abrir os ajustes: mostra o que já se sabe e, se faz mais de um dia, pergunta de novo. */
    fun aoAbrir(c: Context) {
        if (ocupado) return
        sp(c).getString("json", null)?.let { Versoes.ler(it, REPO) }?.takeIf { Versoes.maisNova(it.nome, atual(c)) }?.let { if (estado.value is Estado.Parado) estado.value = Estado.Nova(it) }
        if (Ajustes.atual.atualizar && Versoes.naHora(System.currentTimeMillis(), sp(c).getLong("em", 0))) procurar(c, calada = true)
    }
    fun procurar(ctx: Context, calada: Boolean = false, fim: () -> Unit = {}) {
        if (ocupado) { fim(); return }
        val c = ctx.applicationContext; val antes = estado.value; if (!calada) estado.value = Estado.Procurando
        thread(name = "versao") {
            val r = runCatching { perguntar(c) }
            val novo = r.fold({ v -> if (v == null) Estado.EmDia else Estado.Nova(v) }, { Estado.Erro((it as? Erro)?.f ?: Falha.REDE) })
            // Procurando sozinha, uma falha não é assunto de quem usa: tenta no dia seguinte. E nunca passa por cima de um download que começou nesse meio tempo.
            if (!calada || !ocupado && novo !is Estado.Erro) estado.value = if (calada && novo is Estado.EmDia && antes is Estado.Parado) antes else novo
            fim()
        }
    }
    private fun perguntar(c: Context): Versao? {
        // A hora fica guardada também quando falha: sem isso, uma rede ruim viraria uma pergunta a cada abertura.
        sp(c).edit().putLong("em", System.currentTimeMillis()).apply()
        val json = abrir("https://api.github.com/repos/$REPO/releases/latest", "application/vnd.github+json").let { r -> try {
            when (r.responseCode) { 200 -> {}; 404 -> throw Erro(Falha.SEM_VERSAO); 403, 429 -> throw Erro(Falha.ESPERAR); else -> throw Erro(Falha.REDE) }
            r.inputStream.use { e -> val b = java.io.ByteArrayOutputStream(); val p = ByteArray(8192); while (true) { val n = e.read(p); if (n < 0) break; b.write(p, 0, n); if (b.size() > 512 * 1024) throw Erro(Falha.REDE) }; b.toString("UTF-8") }
        } finally { r.disconnect() } }
        val v = Versoes.ler(json, REPO) ?: throw Erro(Falha.SEM_VERSAO)
        if (!Versoes.maisNova(v.nome, atual(c))) { sp(c).edit().remove("json").apply(); return null }
        sp(c).edit().putString("json", json.takeIf { it.length < 100_000 }).apply(); return v
    }
    private fun abrir(url: String, aceita: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000; readTimeout = 20_000; setRequestProperty("Accept", aceita); setRequestProperty("User-Agent", "Android"); useCaches = false
    }

    fun podeInstalar(c: Context) = c.packageManager.canRequestPackageInstalls()
    fun cancelar() { parar = true }
    /** Só pelo toque de quem usa. O Android ainda mostra a confirmação dele antes de instalar. */
    fun baixar(ctx: Context, v: Versao) {
        if (ocupado) return
        val c = ctx.applicationContext; parar = false; estado.value = Estado.Baixando(v, 0)
        thread(name = "versao") {
            val f = arquivo(c)
            var n = v
            // Pergunta de novo antes de baixar: se a publicação foi corrigida, os dados guardados fariam toda tentativa falhar até o dia seguinte.
            runCatching { n = try { perguntar(c) } catch (e: Erro) { if (e.f == Falha.ESPERAR) v else throw e } ?: run { estado.value = Estado.EmDia; return@thread }
                if (parar) throw InterruptedException(); estado.value = Estado.Baixando(n, 0)
                trazer(n, f); conferir(c, f); if (parar) throw InterruptedException(); estado.value = Estado.Instalando(n); instalar(c, f) }
                .onFailure { f.delete(); estado.value = if (parar) Estado.Nova(n) else Estado.Erro((it as? Erro)?.f ?: Falha.REDE, n) }
        }
    }
    private fun trazer(v: Versao, f: File) {
        if (!Versoes.doRepo(v.url, REPO)) throw Erro(Falha.ARQUIVO)
        val r = abrir(v.url, "application/octet-stream"); val soma = MessageDigest.getInstance("SHA-256"); var lido = 0L
        try {
            if (r.responseCode != 200 || r.url.protocol != "https") throw Erro(Falha.REDE)
            r.inputStream.use { e -> f.outputStream().use { s -> val p = ByteArray(64 * 1024); var pct = 0
                while (true) { if (parar) throw InterruptedException(); val n = e.read(p); if (n < 0) break; lido += n; if (lido > v.tamanho) throw Erro(Falha.ARQUIVO)
                    soma.update(p, 0, n); s.write(p, 0, n); val agora = (lido * 100 / v.tamanho).toInt(); if (agora != pct) { pct = agora; estado.value = Estado.Baixando(v, pct) } } } }
        } finally { r.disconnect() }
        if (lido != v.tamanho || v.sha256.isNotEmpty() && soma.digest().joinToString("") { "%02x".format(it) } != v.sha256) throw Erro(Falha.ARQUIVO)
    }
    /** O Android recusa sozinho um APK de outra chave; conferir antes serve para dizer o motivo. */
    private fun conferir(c: Context, f: File) {
        val pm = c.packageManager; val eu = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val ele = pm.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: throw Erro(Falha.ARQUIVO)
        if (ele.packageName != c.packageName || ele.longVersionCode <= eu.longVersionCode) throw Erro(Falha.ARQUIVO)
        if (chaves(ele).isEmpty() || chaves(ele) != chaves(eu)) throw Erro(Falha.ASSINATURA)
    }
    private fun chaves(p: PackageInfo) = p.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()
    private fun instalar(c: Context, f: File) {
        val pi = c.packageManager.packageInstaller; pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } }
        val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName); setSize(f.length()) })
        try { pi.openSession(id).use { s ->
            s.openWrite("base", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o, 64 * 1024) }; s.fsync(o) }
            s.commit(PendingIntent.getBroadcast(c, 7, Intent(c, NovidadesReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender)
        } } catch (e: Exception) { runCatching { pi.abandonSession(id) }; throw Erro(Falha.INSTALAR) }
        f.delete()
    }
    fun respondeu(c: Context, i: Intent) {
        val v = (estado.value as? Estado.Instalando)?.v
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> { @Suppress("DEPRECATION") val abre = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                runCatching { c.startActivity(abre!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { estado.value = Estado.Erro(Falha.INSTALAR, v) } }
            PackageInstaller.STATUS_SUCCESS -> estado.value = Estado.EmDia
            PackageInstaller.STATUS_FAILURE_ABORTED -> estado.value = if (v != null) Estado.Nova(v) else Estado.Parado
            PackageInstaller.STATUS_FAILURE_BLOCKED -> estado.value = Estado.Erro(Falha.BLOQUEADA, v)
            else -> estado.value = Estado.Erro(Falha.INSTALAR, v)
        }
    }
    /** Um aviso só por versão. Tocar abre a tela de atualizações. */
    fun avisar(c: Context) {
        val v = (estado.value as? Estado.Nova)?.v ?: return
        if (sp(c).getString("avisei", null) == v.nome) return
        sp(c).edit().putString("avisei", v.nome).apply()
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, tr("Atualizações", "Updates"), NotificationManager.IMPORTANCE_LOW))
        val abre = PendingIntent.getActivity(c, 6, Intent(c, MainActivity::class.java).putExtra("tela", Tela.VERSAO.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching { nm.notify(AVISO, android.app.Notification.Builder(c, CANAL).setSmallIcon(R.drawable.ic_ilha).setContentTitle(tr("$NOME ${v.nome} disponível", "$NOME ${v.nome} is available")).setContentText(tr("Toque para ver o que mudou", "Tap to see what's new"))
            .setContentIntent(abre).setLocalOnly(true).setAutoCancel(true).build()) }
    }
    /** Depois de atualizar: some com o arquivo e o aviso que sobraram. */
    fun limpar(c: Context) { if (sp(c).getString("rodou", null) == atual(c)) return
        sp(c).edit().putString("rodou", atual(c)).remove("json").apply(); arquivo(c).delete(); runCatching { c.getSystemService(NotificationManager::class.java).cancel(AVISO) } }
}

class NovidadesJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Ajustes.iniciar(this); if (!Ajustes.atual.atualizar) return false
        Novidades.procurar(this, calada = true) { Novidades.avisar(this); jobFinished(p, false) }
        return true
    }
    override fun onStopJob(p: JobParameters) = false
}
class NovidadesReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Novidades.respondeu(c, i) }
