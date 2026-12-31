package com.khauan.ilha

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRoute2Info
import android.media.MediaRouter2
import android.media.RouteDiscoveryPreference
import android.media.session.MediaSession
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings

/** Por onde o som sai. Só existe com o cartão de música aberto: fechado, nenhum ouvinte fica ligado. */
object Rotas {
    private val h = Handler(Looper.getMainLooper()); private val linha = linhaUnica()
    private var ctx: Context? = null

    // ---- nome da saída atual ----
    private val ouvinte = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(l: Array<AudioDeviceInfo>?) = Som.lerSaida()
        override fun onAudioDevicesRemoved(l: Array<AudioDeviceInfo>?) = Som.lerSaida()
    }
    fun ligar(c: Context) {
        if (ctx == null) { ctx = c.applicationContext; runCatching { c.getSystemService(AudioManager::class.java).registerAudioDeviceCallback(ouvinte, h) } }
        Som.lerSaida()
    }
    fun desligar() {
        val c = ctx ?: return; ctx = null; runCatching { c.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(ouvinte) }
        Som.saidas.value = emptyList(); linha.execute(::parar)
    }
    fun lerSaida(remota: Boolean) {
        val c = ctx ?: return
        linha.execute { val n = if (remota) tr("Outro aparelho", "Another device") else runCatching { val a = c.getSystemService(AudioManager::class.java)
            val d = if (Build.VERSION.SDK_INT >= 33) a.getAudioDevicesForAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()).firstOrNull()
                else a.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { fone(it.type) }
            nome(d?.type, d?.productName?.toString(), Build.MODEL) }.getOrDefault(tr("Este celular", "This phone")); h.post { Som.saida.value = n; Som.lerCarga() } }
    }
    fun nome(tipo: Int?, produto: String?, celular: String): String = when (tipo) {
        null, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> tr("Este celular", "This phone")
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> tr("Fone com fio", "Wired headphones")
        AudioDeviceInfo.TYPE_REMOTE_SUBMIX -> tr("Outro aparelho", "Another device")
        else -> produto?.trim()?.take(60)?.takeIf { it.isNotEmpty() && it != celular }?.let(Aparelhos::limpo) ?: if (tipo == AudioDeviceInfo.TYPE_HDMI || tipo == AudioDeviceInfo.TYPE_HDMI_ARC || tipo == AudioDeviceInfo.TYPE_HDMI_EARC) "TV" else tr("Fone", "Headphones")
    }
    private fun fone(t: Int) = t in setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER)

    // ---- trocar a saída (tudo na [linha]) ----
    /** O Android 17 só mostra e troca as saídas do sistema para quem tem as duas permissões de aparelhos por perto. A ilha não procura nada com elas. */
    private fun pode(c: Context) = Aparelhos.pode(c) && c.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    /** Quem já liberou os aparelhos por perto não vê pergunta: as duas permissões são do mesmo grupo. */
    fun liberar(a: Activity) { runCatching { if (!tentou && Aparelhos.pode(a) && !pode(a) && !a.shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_SCAN)) { tentou = true; a.requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_SCAN), 9) } } }
    private var tentou = false // uma vez por processo: negada, a tela voltaria sem parar
    private var r: MediaRouter2? = null
    private val rotas = object : MediaRouter2.RouteCallback() {
        override fun onRoutesUpdated(l: List<MediaRoute2Info>) = ler()
        @Deprecated("Só antes do Android 14") override fun onRoutesAdded(l: List<MediaRoute2Info>) { if (Build.VERSION.SDK_INT < 34) ler() }
        @Deprecated("Só antes do Android 14") override fun onRoutesRemoved(l: List<MediaRoute2Info>) { if (Build.VERSION.SDK_INT < 34) ler() }
    }
    private val controle = object : MediaRouter2.ControllerCallback() { override fun onControllerUpdated(k: MediaRouter2.RoutingController) { ler(); h.post(Som::lerSaida) } }
    /** Recusada pelo sistema: o seletor dele resolve. */
    private val recusa = object : MediaRouter2.TransferCallback() { override fun onTransferFailure(x: MediaRoute2Info) { h.post { Som.aberto?.let(Som::abrirSaida) } } }

    fun procurar(c: Context) { val a = c.applicationContext; linha.execute { runCatching {
        if (r != null) { ler(); return@runCatching }
        if (ctx == null || !pode(a)) return@runCatching
        val m = MediaRouter2.getInstance(a); r = m
        m.registerControllerCallback(linha, controle); m.registerTransferCallback(linha, recusa)
        m.registerRouteCallback(linha, rotas, RouteDiscoveryPreference.Builder(listOf(MediaRoute2Info.FEATURE_LIVE_AUDIO), false).build()) // falso: sem busca ativa
        ler()
    }.onFailure { android.util.Log.w("Ilha", "saídas", it); parar() } } }
    private fun parar() { val m = r ?: return; r = null; runCatching { m.unregisterRouteCallback(rotas) }; runCatching { m.unregisterControllerCallback(controle) }; runCatching { m.unregisterTransferCallback(recusa) } }
    private fun todas(m: MediaRouter2) = (m.systemController.selectedRoutes + (if (Build.VERSION.SDK_INT >= 35) m.systemController.transferableRoutes else m.routes).filter { it.isSystemRoute }).distinctBy { it.id }
    private fun ler() { runCatching {
        val m = r ?: return; val tocam = m.systemController.selectedRoutes.map { it.id }.toSet()
        val l = todas(m).map { x -> val t = if (Build.VERSION.SDK_INT >= 34) x.type else -1; Saida(x.id, if (t == MediaRoute2Info.TYPE_BUILTIN_SPEAKER) tr("Este celular", "This phone") else Aparelhos.limpo(x.name.toString()).take(60), x.id in tocam, t != -1 && t != MediaRoute2Info.TYPE_BUILTIN_SPEAKER && fone(t)) }
        h.post { if (ctx != null) Som.saidas.value = if (l.size < 2) emptyList() else l }
    } }
    /** O cartão só muda quando o sistema confirma, pelo [controle]. */
    fun mudar(id: String) { linha.execute { runCatching { val m = r ?: return@runCatching; todas(m).firstOrNull { it.id == id && m.systemController.selectedRoutes.none { s -> s.id == id } }?.let(m::transferTo) }.onFailure { h.post { Som.aberto?.let(Som::abrirSaida) } } } }

    // ---- seletor do sistema ----
    private var pediu = -60_000L
    /** O aviso não diz se o painel abriu. Pedir de novo em seguida quer dizer que não abriu: vai direto para a reserva. */
    fun seletor(s: IslandService, ch: String, sinal: MediaSession.Token?) { s.recolher(); s.destravar {
        val t = SystemClock.elapsedRealtime(); val insiste = t - pediu < 8000; pediu = t
        val n = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").setPackage("com.android.systemui").putExtra("package_name", ch.removePrefix("musica:"))
            .putExtra("user_handle", android.os.Process.myUserHandle()).putExtra("key_media_session_token", sinal)
        val foi = !insiste && runCatching { s.packageManager.queryBroadcastReceivers(n, 0).isNotEmpty().also { if (it) s.sendBroadcast(n) } }.getOrDefault(false)
        if (!foi) for (a in listOf(Settings.Panel.ACTION_VOLUME, Settings.ACTION_BLUETOOTH_SETTINGS)) if (runCatching { s.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) break
    } }
}
