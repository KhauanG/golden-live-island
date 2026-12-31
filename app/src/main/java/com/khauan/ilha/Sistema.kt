package com.khauan.ilha

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.TetheringInterface
import android.net.TetheringManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import androidx.annotation.RequiresApi
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

/**
 * O que o próprio Android conta: energia, Não perturbe, roteador, modo avião e a força da lanterna. Tudo chega por aviso; sem nada
 * mudando, o gasto é zero. Avisos FOCO e REDE dizem no [Item.modelo] qual ícone usar (lua, roteador, aviao) e no valor 1 ou 0, ligado ou não.
 */
object Sistema {
    private var escuta: Escuta? = null
    fun ligar(s: IslandService) { escuta?.soltar(); escuta = Escuta(s) }
    /** Se o sistema já ligou outra instância da ilha, o fim da antiga não desliga a nova. */
    fun desligar(s: IslandService) { if (escuta?.s === s) { escuta?.soltar(); escuta = null } }
    fun ligouNaTomada() { escuta?.tomada() }
    /** Vem do leitor de notificações, que já recebe isso sem permissão nem receptor. */
    fun filtro(f: Int) { escuta?.filtro(f) }

    // ---- lanterna ----
    private val _forca = MutableStateFlow(-1f)
    /** Força da lanterna, de 0 a 1; negativa apagada ou quando o aparelho só sabe ligar e desligar. */
    val forca: StateFlow<Float> = _forca
    /** Pode ser chamada a cada passo do dedo: só manda quando o nível muda, e só o último pedido. */
    fun mudarForca(f: Float) { if (Build.VERSION.SDK_INT >= 33 && _forca.value >= 0f) escuta?.luz?.mudar(f) }
    /** Nível de 1 a [max] para uma posição da régua. Zero apagaria, e para isso existe o botão. */
    fun nivel(f: Float, max: Int) = if (f.isNaN()) 1 else (f * max).roundToInt().coerceIn(1, max.coerceAtLeast(1))

    /** Palavra que cabe na pílula; o ícone diz do que se trata. */
    fun nomeDoFiltro(f: Int) = when (f) {
        NotificationListenerService.INTERRUPTION_FILTER_ALL -> tr("Desligado", "Off"); NotificationListenerService.INTERRUPTION_FILTER_ALARMS -> tr("Só alarmes", "Alarms only")
        NotificationListenerService.INTERRUPTION_FILTER_NONE -> tr("Silêncio", "Silence"); else -> tr("Ligado", "On") }

    private class Escuta(val s: IslandService) {
        private val h = Handler(Looper.getMainLooper())
        private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, e -> android.util.Log.w("Ilha", "sistema", e) })
        private var filtro = runCatching { s.getSystemService(NotificationManager::class.java).currentInterruptionFilter }.getOrDefault(0)
        private var rede: Rede? = null
        /** Nulo até a primeira notícia, que conta como o roteador já estava. */
        private var roteador: Boolean? = null
        val luz: Luz? = if (Build.VERSION.SDK_INT >= 33) Luz(s, escopo) else null

        private val receptor = object : BroadcastReceiver() {
            override fun onReceive(c: Context, n: Intent) { runCatching {
                when (n.action) {
                    Intent.ACTION_POWER_DISCONNECTED -> { h.removeCallbacks(avisaCarga); Central.tirar(CARGA) }
                    Intent.ACTION_AIRPLANE_MODE_CHANGED -> if (Ajustes.atual.aviao) n.getBooleanExtra("state", false).let { sinal("s:aviao", Tipo.REDE, if (it) tr("Ligado", "On") else tr("Desligado", "Off"), tr("Modo avião", "Airplane mode"), "aviao", it, 0xFFFF9F0A) }
                    ROTEADOR -> { val e = n.getIntExtra("wifi_state", 0) // 13 ligado e 11 desligado, no WifiManager; o resto é passagem
                        if (isInitialStickyBroadcast) roteador = e == 13 else if (e == 13 || e == 11) roteador(e == 13) }
                }
            } }
        }
        /** O fone de fio e o USB somem da lista ao sair. O Bluetooth tem aviso próprio: lá, sair do som não é desconectar. */
        private val som = object : AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(l: Array<AudioDeviceInfo>) { if (l.any { it.isSink && it.type in DE_FIO }) Central.tirar("s:fone") }
        }
        init {
            runCatching { s.registerReceiver(receptor, IntentFilter().apply {
                addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED); if (Build.VERSION.SDK_INT < 36) addAction(ROTEADOR)
            }, Context.RECEIVER_EXPORTED) } // só avisos protegidos: nenhum outro app consegue mandar estes
            runCatching { s.getSystemService(AudioManager::class.java).registerAudioDeviceCallback(som, h) }
            if (Build.VERSION.SDK_INT >= 33) luz?.ligar()
            if (Build.VERSION.SDK_INT >= 36) escopo.launch { Ajustes.fluxo.map { it.roteador }.distinctUntilChanged().collect { quer ->
                rede?.desligar(); rede = null; roteador = null
                if (quer) rede = runCatching { Rede(s, ::roteador) }.getOrNull()
            } }
            // Estes ajustes mudam o que já está na ilha: a leitura é refeita na hora.
        }
        fun soltar() {
            h.removeCallbacksAndMessages(null); escopo.cancel(); runCatching { s.unregisterReceiver(receptor) }
            runCatching { s.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(som) }
            if (Build.VERSION.SDK_INT >= 36) rede?.desligar(); rede = null
            if (Build.VERSION.SDK_INT >= 33) luz?.soltar()
        }

        private val avisaCarga = Runnable {
            val v = runCatching { s.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }.getOrDefault(0)
            Central.avisar(Item(CARGA, Tipo.CARGA, tr("Carregando", "Charging"), valor = v, cor = 0xFF30D158.toInt()), 3)
        }
        /** Espera um instante: a tela acende junto, e um cabo mal encaixado liga e desliga. */
        fun tomada() { h.removeCallbacks(avisaCarga); Central.tirar("s:fraca"); if (Ajustes.atual.carregador) h.postDelayed(avisaCarga, 300) }
        fun filtro(f: Int) {
            val antes = filtro; filtro = f; if (antes <= 0 || f <= 0 || antes == f || !Ajustes.atual.foco) return
            val on = f != NotificationListenerService.INTERRUPTION_FILTER_ALL; sinal("s:foco", Tipo.FOCO, nomeDoFiltro(f), tr("Não perturbe", "Do Not Disturb"), "lua", on, 0xFFBF5AF2)
        }
        private fun roteador(on: Boolean) {
            val antes = roteador; roteador = on
            if (antes == null && Build.VERSION.SDK_INT >= 36 || antes == on || !Ajustes.atual.roteador) return // o aviso novo começa contando como já estava; o antigo só fala quando muda
            sinal("s:roteador", Tipo.REDE, if (on) tr("Ligado", "On") else tr("Desligado", "Off"), tr("Roteador", "Hotspot"), "roteador", on, 0xFF30D158)
        }
        /** Com a tela apagada ou em tela cheia ninguém veria, e depois já não é novidade. */
        private fun sinal(chave: String, t: Tipo, nome: String, assunto: String, icone: String, on: Boolean, cor: Long) {
            if (!s.telaLigada || s.estado.cheia) return
            Central.avisar(Item(chave, t, nome, assunto, curto = nome, valor = if (on) 1 else 0, modelo = icone, cor = if (on) cor.toInt() else -1), 2)
        }
    }

    /** Do Android 16 em diante o estado do roteador é público, sem localização. Classe à parte: nos anteriores ela nem é carregada. */
    @RequiresApi(36)
    private class Rede(c: Context, private val mudou: (Boolean) -> Unit) : TetheringManager.TetheringEventCallback {
        private val m = c.getSystemService(TetheringManager::class.java); private var vale = true
        init { m.registerTetheringEventCallback(c.mainExecutor, this) }
        override fun onTetheredInterfacesChanged(l: Set<TetheringInterface>) { if (vale) mudou(l.any { it.type == TetheringManager.TETHERING_WIFI }) }
        fun desligar() { vale = false; runCatching { m.unregisterTetheringEventCallback(this) } }
    }

    /** Força do flash. As perguntas à câmera saem da linha principal, uma de cada vez. */
    @RequiresApi(33)
    private class Luz(s: IslandService, private val escopo: CoroutineScope) : CameraManager.TorchCallback() {
        private val cameras = s.getSystemService(CameraManager::class.java)
        @OptIn(ExperimentalCoroutinesApi::class) private val fila = Dispatchers.Default.limitedParallelism(1)
        private val niveis = HashMap<String, Int>() // só a fila mexe
        @Volatile private var acesa: String? = null; @Volatile private var max = 1; @Volatile private var alvo = 0; private var posto = 0
        fun ligar() { runCatching { cameras.registerTorchCallback(this, Handler(Looper.getMainLooper())) } }
        fun soltar() { runCatching { cameras.unregisterTorchCallback(this) }; _forca.value = -1f }

        override fun onTorchModeUnavailable(id: String) = apagou(id)
        override fun onTorchModeChanged(id: String, on: Boolean) {
            if (!on) { apagou(id); return }
            acesa = id
            escopo.launch(fila) {
                val m = niveis.getOrPut(id) { runCatching { cameras.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) }.getOrNull() ?: 1 }
                if (m < 2) return@launch
                val n = runCatching { cameras.getTorchStrengthLevel(id) }.getOrDefault(1); withContext(Dispatchers.Main.immediate) { if (acesa == id) { max = m; mostrar(n) } }
            }
        }
        /** O painel rápido também muda a força. No meio do arraste vale o dedo, não a resposta atrasada da câmera. */
        override fun onTorchStrengthLevelChanged(id: String, n: Int) { if (id == acesa && max > 1 && posto == alvo) mostrar(n) }
        private fun apagou(id: String) { if (id == acesa) { acesa = null; _forca.value = -1f } }
        private fun mostrar(n: Int) { alvo = n; posto = n; _forca.value = (n.toFloat() / max).coerceIn(0f, 1f) }
        fun mudar(f: Float) {
            val id = acesa ?: return; val n = nivel(f, max); if (n == alvo) return
            alvo = n; _forca.value = n.toFloat() / max
            escopo.launch(fila) { if (alvo != n || acesa != id) return@launch // o dedo já passou adiante, ou apagaram no meio
                runCatching { cameras.turnOnTorchWithStrengthLevel(id, n) }; withContext(Dispatchers.Main.immediate) { posto = n } }
        }
    }

    private const val CARGA = "s:carga"; private const val ROTEADOR = "android.net.wifi.WIFI_AP_STATE_CHANGED"
    private val DE_FIO = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
}
