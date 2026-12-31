package com.khauan.ilha

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Os modelos em 3D. A animação já vem pronta em quadros: mostrar custa o mesmo que uma figurinha animada, e nada roda depois dela. */
enum class Modelo3D(private val pt: String, private val en: String, val filme: Int, val pose: Int) {
    WATCH7("Relógio redondo", "Round watch", R.raw.m_watch7, R.raw.p_watch7), BUDS_FE("Galaxy Buds FE", "Galaxy Buds FE", R.raw.m_buds_fe, R.raw.p_buds_fe),
    WATCH_ULTRA("Relógio robusto", "Rugged watch", R.raw.m_watch_ultra, R.raw.p_watch_ultra), PULSEIRA("Pulseira", "Fitness band", R.raw.m_pulseira, R.raw.p_pulseira),
    BUDS2("Galaxy Buds2", "Galaxy Buds2", R.raw.m_buds2, R.raw.p_buds2), BUDS3("Galaxy Buds3", "Galaxy Buds3", R.raw.m_buds3, R.raw.p_buds3), BUDS_LIVE("Galaxy Buds Live", "Galaxy Buds Live", R.raw.m_buds_live, R.raw.p_buds_live),
    AIRPODS("AirPods", "AirPods", R.raw.m_airpods, R.raw.p_airpods), AIRPODS_PRO("AirPods Pro", "AirPods Pro", R.raw.m_airpods_pro, R.raw.p_airpods_pro), AIRPODS_MAX("AirPods Max", "AirPods Max", R.raw.m_airpods_max, R.raw.p_airpods_max),
    TWS("Fones sem fio", "Wireless earbuds", R.raw.m_tws, R.raw.p_tws), HEADPHONE("Headphone", "Headphones", R.raw.m_headphone, R.raw.p_headphone), CAIXA("Caixa de som", "Speaker", R.raw.m_caixa_som, R.raw.p_caixa_som),
    CONTROLE("Controle de jogo", "Game controller", R.raw.m_controle, R.raw.p_controle), CARRO("Carro", "Car", R.raw.m_carro, R.raw.p_carro), TECLADO("Teclado e mouse", "Keyboard and mouse", R.raw.m_teclado, R.raw.p_teclado);
    val nome get() = tr(pt, en)
}

object Aparelhos {
    const val CHAVE = "s:aparelho"; const val NENHUM = "NENHUM"
    /** A ordem importa: o primeiro que combina com o nome vence. */
    private val nomes = listOf(
        "airpods.*max" to Modelo3D.AIRPODS_MAX, "airpods.*pro" to Modelo3D.AIRPODS_PRO, "airpods" to Modelo3D.AIRPODS,
        "(redmi|xiaomi|mi|oneplus|pixel|realme|oppo|nothing|cmf|moto|google|huawei|lenovo|poco|beats studio|bose \\w+) ?(true )?(wireless )?(free)?(ear)?buds|freebuds|linkbuds|wf-|quietcomfort (ultra )?ear|momentum true" to Modelo3D.TWS,
        "buds ?live" to Modelo3D.BUDS_LIVE, "buds ?[345]" to Modelo3D.BUDS3, "buds ?fe" to Modelo3D.BUDS_FE, "galaxy buds|^buds|buds ?(2|pro|\\+)" to Modelo3D.BUDS2,
        "watch.*ultra|ultra.*watch|t-rex|instinct|fenix" to Modelo3D.WATCH_ULTRA, "\\bband\\b|smart ?band|galaxy fit|vivosmart|\\bwhoop|fitbit|\\bfit ?[23e]\\b" to Modelo3D.PULSEIRA,
        "watch|relógio|relogio|amazfit|garmin|forerunner|\\bvenu\\b|\\bgear s" to Modelo3D.WATCH7,
        "dualsense|dualshock|wireless controller|xbox|gamepad|joy-?con|8bitdo|gamesir|ipega|controller|controle" to Modelo3D.CONTROLE,
        "keyboard|teclado|mouse|mx (keys|master|anywhere)|keychron|\\bk380|\\bpebble" to Modelo3D.TECLADO,
        "partybox|boombox|xtreme|\\bflip ?\\d|\\bcharge ?\\d|jbl (go|clip|pulse|grip)|soundlink|srs-|ult field|wonderboom|(mega)?boom ?\\d|\\becho\\b|soundcore (motion|\\d|mini|boom)|soundbar|speaker|caixa de som|\\bonyx|emberton|stanmore|acton" to Modelo3D.CAIXA,
        "wh-|headphone|quietcomfort|\\bqc ?\\d|bose \\d|\\bsolo|beats studio|jbl (tune|live|tour one|t) ?(one|[567]\\d\\d)|momentum [345]|\\bhd ?\\d{3}|space (one|q)|life q|soundcore q|edifier w8|\\bk ?\\d{3}bt" to Modelo3D.HEADPHONE,
        "\\btws\\b|earbuds|airdots|\\bqcy|haylou|soundcore|jbl (tune|live|wave|vibe|tour pro|endurance|reflect|quantum)|jabra elite|\\bfone|\\bear( ?\\(|$)|\\bbuds" to Modelo3D.TWS,
        "\\b(car|carro|auto|toyota|honda|fiat|uconnect|chevrolet|mylink|onix|vw|volkswagen|hyundai|byd|jeep|renault|nissan|ford|sync|bmw|audi|mercedes|kia|peugeot|citroen|mitsubishi|caoa|gwm|haval|multim[ií]dia|multimedia|pioneer|handsfreelink)\\b|^mb " to Modelo3D.CARRO,
    ).map { (r, m) -> Regex(r) to m }

    /** Descobre o modelo pelo nome; sem nome conhecido, pela classe que o aparelho informa. Nulo para o que não vale um cartão, como celular ou lâmpada. */
    fun achar(nome: String, classe: Int? = null): Modelo3D? {
        val n = nome.lowercase(); nomes.firstOrNull { it.first.containsMatchIn(n) }?.let { return it.second }
        return when (classe) {
            null -> null
            0x0420, 0x0408 -> Modelo3D.CARRO; 0x0414, 0x041C, 0x0428 -> Modelo3D.CAIXA; 0x0404, 0x0418 -> Modelo3D.TWS
            0x0504, 0x0508 -> Modelo3D.CONTROLE; 0x0540, 0x0580, 0x05C0 -> Modelo3D.TECLADO
            else -> if (classe and 0x1F00 == 0x0700 && classe != 0x0714) Modelo3D.WATCH7 else null
        }
    }
    /** O que a pessoa escolheu para aquele aparelho vale mais que o palpite. */
    fun modelo(nome: String, classe: Int?, p: Prefs): Modelo3D? = p.modelos[nome]?.let { k -> if (k == NENHUM) return null; Modelo3D.entries.firstOrNull { it.name == k } } ?: achar(nome, classe)
    /** "Galaxy Watch7 (4F2A)" vira "Galaxy Watch7". */
    fun limpo(nome: String) = nome.replace(Regex(" ?\\([0-9A-Fa-f]{4}\\)$"), "").trim()
    fun item(nome: String, m: Modelo3D, bateria: Int = -1) = Item(CHAVE, Tipo.APARELHO, limpo(nome), tr("Conectado", "Connected"), valor = bateria, modelo = m.name)
    /** Pílula curta, com a mesma pose e sem o cartão 3D: o [Item.curto] é o que a separa de uma conexão. */
    fun saiu(nome: String, m: Modelo3D, bateria: Int) = Item("s:saiu", Tipo.APARELHO, limpo(nome), tr("Desconectado", "Disconnected"), valor = bateria, modelo = m.name, curto = tr("Saiu", "Gone"))
    fun fraca(nome: String, bateria: Int, m: Modelo3D? = null) = Item("s:bt-fraco", if (m == null) Tipo.FONE else Tipo.FRACA, limpo(nome), tr("Bateria fraca · $bateria%", "Low battery · $bateria%"), curto = "$bateria%", modelo = m?.name.orEmpty(), valor = bateria, cor = 0xFFFF453A.toInt())
    /** Reaparece logo depois de cair: é o alcance do Bluetooth oscilando, não a pessoa conectando. */
    fun vale(agora: Long, mostrou: Long?, caiu: Long?, espera: Long, pausa: Long = 20_000) = (mostrou == null || agora - mostrou > pausa) && (caiu == null || agora - caiu > espera)

    val famosos get() = listOf(
        "Samsung" to listOf("Galaxy Watch7", "Galaxy Buds FE", "Galaxy Watch Ultra", "Galaxy Watch6", "Galaxy Fit3", "Galaxy Buds3 Pro", "Galaxy Buds3", "Galaxy Buds2 Pro", "Galaxy Buds2", "Galaxy Buds Pro", "Galaxy Buds Live"),
        tr("Apple e Beats", "Apple and Beats") to listOf("AirPods", "AirPods Pro", "AirPods Max", "Beats Solo 4", "Beats Studio Buds"),
        "JBL" to listOf("JBL Flip 6", "JBL Charge 5", "JBL Go 4", "JBL Boombox 3", "JBL PartyBox 110", "JBL Tune 520BT", "JBL Live 770NC", "JBL Wave Buds", "JBL Tune 230NC TWS"),
        tr("Sony e Bose", "Sony and Bose") to listOf("WH-1000XM5", "WF-1000XM5", "LinkBuds S", "SRS-XB100", "Bose QuietComfort", "Bose SoundLink Flex"),
        tr("Xiaomi e outras", "Xiaomi and others") to listOf("Redmi Watch 5", "Xiaomi Smart Band 9", "Redmi Buds 6", "Amazfit GTR 4", "Garmin Forerunner 265", "Huawei FreeBuds Pro", "Soundcore P40i", "Soundcore Motion 300", "QCY T13", "Pixel Buds Pro", "Nothing Ear (2)", "Echo Dot"),
        tr("Jogos, carro e mesa", "Games, car and desk") to listOf("DualSense Wireless Controller", "Xbox Wireless Controller", "8BitDo Pro 2", tr("Multimídia do carro", "Car Multimedia"), "MX Keys", "MX Master 3S", tr("Teclado Bluetooth", "Bluetooth Keyboard")),
    )

    fun pode(c: Context) = c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    @Suppress("MissingPermission")
    private fun todos(c: Context): Set<BluetoothDevice> = if (!pode(c)) emptySet() else runCatching { c.getSystemService(BluetoothManager::class.java).adapter?.bondedDevices }.getOrNull().orEmpty()
    /** O nome é lido uma vez por aparelho: cada leitura é uma ida ao processo do Bluetooth. */
    fun pareados(c: Context): List<BluetoothDevice> = todos(c).map { it to nome(it).orEmpty() }.filter { it.second.isNotBlank() }.sortedBy { it.second }.map { it.first }
    @Suppress("MissingPermission")
    fun nome(d: BluetoothDevice): String? = runCatching { d.alias?.takeIf { it.isNotBlank() } ?: d.name }.getOrNull()
    /** O nome de fábrica diz o modelo mesmo quando a pessoa rebatizou o aparelho. */
    fun modelo(d: BluetoothDevice, p: Prefs): Modelo3D? { val n = nome(d) ?: return null; return modelo(d, n, classe(d), p) }
    @Suppress("MissingPermission")
    private fun modelo(d: BluetoothDevice, n: String, c: Int?, p: Prefs): Modelo3D? { if (n in p.modelos) return modelo(n, c, p); return achar(n) ?: runCatching { d.name }.getOrNull()?.let { achar(it) } ?: achar("", c) }
    /** Tudo o que interessa de um aparelho numa passada. Fala com o processo do Bluetooth: nunca na linha principal. */
    fun ler(d: BluetoothDevice, p: Prefs): Lido? {
        val n = nome(d)?.takeIf { it.isNotBlank() } ?: return null; val c = classe(d); val m = modelo(d, n, c, p)
        val som = c != null && c and 0x1F00 == BluetoothClass.Device.Major.AUDIO_VIDEO || m in DE_SOM
        return Lido(d.address, n, m ?: Modelo3D.TWS.takeIf { som && p.modelos[n] != NENHUM }, som, bateria(d), conectado(d))
    }
    fun lerTodos(c: Context, p: Prefs): List<Lido> = todos(c).mapNotNull { ler(it, p) }
    fun porEndereco(c: Context, endereco: String): BluetoothDevice? = if (!pode(c) || !BluetoothAdapter.checkBluetoothAddress(endereco)) null else runCatching { c.getSystemService(BluetoothManager::class.java).adapter?.getRemoteDevice(endereco) }.getOrNull()
    private val DE_SOM = setOf(Modelo3D.BUDS_FE, Modelo3D.BUDS2, Modelo3D.BUDS3, Modelo3D.BUDS_LIVE, Modelo3D.AIRPODS, Modelo3D.AIRPODS_PRO, Modelo3D.AIRPODS_MAX, Modelo3D.TWS, Modelo3D.HEADPHONE, Modelo3D.CAIXA, Modelo3D.CARRO)
    /** Ligado por qualquer transporte. O sistema atualiza isto antes de mandar o aviso de queda. */
    fun conectado(d: BluetoothDevice) = runCatching { BluetoothDevice::class.java.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)
    @Suppress("MissingPermission")
    fun classe(d: BluetoothDevice): Int? = runCatching { d.bluetoothClass?.deviceClass }.getOrNull()
    /** Só o que o Android já sabe; -1 quando o aparelho não informa. */
    fun bateria(d: BluetoothDevice): Int = runCatching { BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(d) as Int }.getOrDefault(-1).takeIf { it in 0..100 } ?: -1

    fun filme(c: Context, m: Modelo3D): Drawable? = runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(c.resources, m.filme)) }.getOrNull()?.also { (it as? AnimatedImageDrawable)?.repeatCount = 0 }
    fun pose(c: Context, m: Modelo3D): android.graphics.Bitmap? = runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.resources, m.pose)) }.getOrNull()
}

/**
 * Espera o sistema contar que um aparelho conectou. Não procura aparelhos nem consulta nada de tempos em tempos: sem aviso novo, gasto zero.
 * O som chega também pelo aviso de áudio, que funciona até sem a permissão; o resto precisa dela.
 * As leituras vão para uma linha própria, em ordem, e o [vinculos] só muda na principal.
 */
class Conexoes(private val s: IslandService) : BroadcastReceiver() {
    private val h = Handler(Looper.getMainLooper()); private val linha = linhaUnica(); private var viva = false
    private val vinculos = Vinculos(); private var semeado = false
    private var ultimo: String? = null // endereço do que está no cartão
    private var guardado: Pair<Item, Long>? = null

    fun ligar() {
        viva = true; ativa = this
        runCatching { s.registerReceiver(this, IntentFilter().apply { listOf(BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED, BATERIA, BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED, LE_AUDIO, BluetoothAdapter.ACTION_STATE_CHANGED).forEach(::addAction) }, Context.RECEIVER_EXPORTED) }
        semear()
    }
    fun desligar() { viva = false; if (ativa === this) ativa = null; runCatching { s.unregisterReceiver(this) }; h.removeCallbacksAndMessages(null); linha.shutdownNow() }
    /** Uma vez, ao iniciar: o que já estava conectado. Sem a permissão ainda, tenta de novo ao acender. */
    private fun semear() { if (semeado || !viva || !Aparelhos.pode(s)) return; semeado = true; lendo({ Aparelhos.lerTodos(s, Ajustes.atual) }) { vinculos.semear(it) } }
    private fun <T> lendo(le: () -> T, faz: (T) -> Unit) { if (viva) linha.execute { runCatching(le).onSuccess { r -> h.post { if (viva) runCatching { faz(r) }.onFailure { android.util.Log.w("Ilha", "aparelho", it) } } } } }
    private fun agora() = SystemClock.elapsedRealtime()

    @Suppress("MissingPermission")
    override fun onReceive(c: Context, n: Intent) { runCatching {
        if (n.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
            if (n.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) in setOf(BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF)) lendo({}) { vinculos.apagou(); guardado = null; tirarCartao(ultimo) }
            return
        }
        if (!Aparelhos.pode(c)) return
        val d = androidx.core.content.IntentCompat.getParcelableExtra(n, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return; val id = d.address
        when (n.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> lendo({ if (d.bondState == BluetoothDevice.BOND_BONDED) Aparelhos.ler(d, Ajustes.atual) else null }) { l -> if (l != null) {
                ligou(l); if (!l.som && l.modelo != null) mostrar(l, l.modelo, 120_000) // o de som espera o áudio, quando já dá para ouvir
            } }
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED, LE_AUDIO -> when (n.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)) {
                BluetoothProfile.STATE_CONNECTED -> lendo({ Aparelhos.ler(d, Ajustes.atual) }) { l -> if (l != null) tocavel(l.copy(som = true)) }
                BluetoothProfile.STATE_DISCONNECTED -> lendo({}) { vinculos.somCaiu(id, agora()) }
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> lendo({ Aparelhos.conectado(d) }) { segue -> if (!segue && vinculos.caiu(id, agora())) { // relógio e fone LE caem por um transporte e seguem pelo outro
                if (ultimo == id) { guardado = null; tirarCartao(id) }
                h.postDelayed({ lendo({ if (Aparelhos.conectado(d)) Aparelhos.ler(d, Ajustes.atual) else null }) { l -> if (l != null) ligou(l) else saiu(id) } }, 1500)
            } }
            BATERIA -> { val v = n.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1); lendo({}) { nivel(id, v) } }
        }
    } }
    /** "Conectado" na tela com o aparelho já fora é mentira. */
    private fun tirarCartao(id: String?) { if (id != null && ultimo == id) Central.tirar(Aparelhos.CHAVE) }
    private var fora: String? = null // endereço de quem está no "Desconectado"
    private fun ligou(l: Lido) { vinculos.conectou(l, agora()); Som.lerCarga(); if (fora == l.id) { fora = null; Central.tirar("s:saiu") } }
    private fun saiu(id: String) {
        val p = vinculos.confirmar(id, agora()) ?: return
        if (Ajustes.atual.desconexao && s.telaLigada && Central.aviso.value == null) { fora = id; Central.avisar(Aparelhos.saiu(p.nome, p.modelo ?: return, p.bateria), 3) }
    }
    private fun nivel(id: String, v: Int) {
        vinculos.bateria(id, v); if (v !in 0..100) return; Som.lerCarga()
        val a = Central.aviso.value
        if (ultimo == id) { guardado = guardado?.let { (i, t) -> i.copy(valor = v) to t }
            if (a?.chave == Aparelhos.CHAVE) { if (a.valor != v) Central.refrescar(a.copy(valor = v)); vinculos.avisada(id) } }
        fraca()
    }
    private fun fraca() {
        if (!Ajustes.atual.foneFraco || !s.telaLigada || Central.aviso.value != null) return // fica para a próxima mudança ou para quando a tela acender
        val p = vinculos.fraca() ?: return; vinculos.avisada(p.id); Central.avisar(Aparelhos.fraca(p.nome, p.bateria, p.modelo), 4)
    }

    /** Som por Bluetooth que acabou de entrar na rota de áudio. O cartão costuma já ter saído pelo aviso de conexão, que vem antes. */
    fun som(nome: String, endereco: String) {
        val p = Ajustes.atual
        if (!p.aparelhos) { if (p.fones) Central.avisar(Item("s:fone", Tipo.FONE, nome, tr("Conectado", "Connected")), 3); return }
        lendo({ val d = Aparelhos.porEndereco(s, endereco) ?: Aparelhos.pareados(s).firstOrNull { Aparelhos.nome(it) == nome }; d?.let { Aparelhos.ler(it, p) } }) { l ->
            if (l != null) tocavel(l.copy(som = true))
            // Sem a permissão só se sabe o nome, e a queda nunca é avisada: nada fica guardado.
            else if (p.modelos[nome] != Aparelhos.NENHUM) mostrar(Lido(nome, nome, null), Aparelhos.modelo(nome, null, p) ?: Modelo3D.TWS, 0)
        }
    }
    private fun tocavel(l: Lido) {
        val m = if (Ajustes.atual.modelos[l.nome] == Aparelhos.NENHUM) null else l.modelo ?: Modelo3D.TWS
        ligou(l.copy(modelo = m)); if (m != null) mostrar(l, m, 10_000)
    }
    private fun mostrar(l: Lido, m: Modelo3D, espera: Long) {
        if (!Ajustes.atual.aparelhos || !vinculos.anunciar(l.id, l.nome, agora(), espera)) return
        ultimo = l.id; val i = Aparelhos.item(l.nome, m, l.bateria)
        if (s.telaLigada) { Central.avisar(i, SEGUNDOS); if (Central.aviso.value?.chave == i.chave) vinculos.avisada(l.id) } else guardado = i to agora()
    }
    /** Conectou no bolso: vale por 20 segundos, para quem põe o fone e logo pega o celular. */
    fun acendeu() {
        semear(); val g = guardado; guardado = null
        if (g != null && agora() - g.second < 20_000) { Central.avisar(g.first, SEGUNDOS); if (Central.aviso.value?.chave == Aparelhos.CHAVE) ultimo?.let(vinculos::avisada) } else fraca()
    }
    companion object {
        const val SEGUNDOS = 6; private const val BATERIA = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val LE_AUDIO = "android.bluetooth.action.LE_AUDIO_CONNECTION_STATE_CHANGED"
        private var ativa: Conexoes? = null
        /** A permissão pode ter acabado de ser dada. */
        fun liberou() { ativa?.semear() }
        fun carga(nome: String): Int = ativa?.vinculos?.carga(nome) ?: -1
        /** Uma linha por aparelho pareado, do que já está na memória: "Galaxy Buds FE · conectado · 82%". Linha principal. */
        fun resumo(): List<String> = ativa?.vinculos?.resumo().orEmpty()
    }
}
