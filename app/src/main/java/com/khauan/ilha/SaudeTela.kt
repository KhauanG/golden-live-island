package com.khauan.ilha

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** O que esta tela lê de outras partes da ilha, num lugar só. */
private object Medicoes {
    /** Última adaptação à barra de status e a mais demorada, em ms. Nulo enquanto não houver medida. */
    fun tempoDaBarra(): Pair<Long, Long>? = Barra.Medidas.run { if (adaptacaoMs == 0L) null else adaptacaoMs to maxOf(encolherMs, crescerMs) }
    /** Formatos anotados das notificações ao vivo, com a chave "Anotar formatos" ligada. */
    fun anotacoes(): List<String> = Anotado.lista()
}

private val SEC = Color(0xFF98989F); private val VERDE = Color(0xFF30D158) // as cores da tela de ajustes

private enum class Nota { BOA, CONFERIR, RUIM }
/** [conserto] vazio: não há o que fazer. */
private class Linha(val nome: String, val estado: String, val nota: Nota, val conserto: String = "", val f: () -> Unit = {})

fun infoDoApp(c: Context) { runCatching { c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))) } }
/** A lista da Samsung de apps que nunca são suspensos. Em outro celular, ou se ela mudar de lugar, abre as informações do app. */
private fun nuncaSuspender(c: Context) = runCatching { c.startActivity(Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").setPackage("com.samsung.android.lool").putExtra("activity_type", 2)) }.onFailure { infoDoApp(c) }

/** Tudo é lido uma vez, ao abrir ou voltar para cá. Fechada, nada disto roda. */
@Composable
internal fun SaudeTela(p: Prefs) {
    val c = LocalContext.current; var n by remember { mutableIntStateOf(0) }; LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { n++ }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (!it) infoDoApp(c); n++ }
    val linhas = remember(n) { linhas(c, { pedir.launch(it) }) { h -> android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ n++ }, h) } }
    val falta = remember(n) { Saude.faltam }
    if (falta > 0) Grupo(tr("Modo seguro", "Safe mode"), tr("A ilha caiu há pouco. Por enquanto ela mostra só o principal, e as mensagens sem foto nem botões, para não cair de novo. Volta ao normal sozinha.", "The island crashed recently. For now it shows only the essentials, and messages without photos or buttons, so it won't crash again. It goes back to normal on its own.")) {
        T(if (falta == 1) tr("Falta 1 minuto", "1 minute left") else tr("Faltam $falta minutos", "$falta minutes left"), 16, Modifier.padding(16.dp, 14.dp)) }
    Grupo(tr("Funcionando agora", "Working now")) { linhas.forEachIndexed { k, l -> LinhaSaude(l); if (k < linhas.lastIndex) Div() } }
    if (GALAXY) Grupo(tr("Suspensão da Samsung", "Samsung sleeping apps"), tr("Abra a lista, toque em + e escolha $NOME. O Android não deixa a ilha ver se ela já está lá, e uma atualização do celular pode esvaziar a lista.", "Open the list, tap + and choose $NOME. Android doesn't let the island see if it's already there, and a phone update may empty the list.")) {
        Ir(tr("Apps que nunca são suspensos", "Never sleeping apps"), ultimo = true) { nuncaSuspender(c) } }
    val parou by produceState<Saude.Parada?>(null, n) { value = withContext(Dispatchers.IO) { Saude.ultimaParada(c) } }
    parou?.let { x -> Grupo(tr("Última vez que parou", "Last time it stopped")) { Column(Modifier.padding(16.dp, 12.dp)) { T(x.motivo, 16, linhas = 2)
        T(DateUtils.getRelativeTimeSpanString(x.em, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString() + if (x.onde.isEmpty()) "" else "\n" + x.onde, 13, cor = SEC, linhas = 4) } } }
    var teste by remember { mutableStateOf("") }; val escopo = rememberCoroutineScope()
    fun testar() { val desde = System.currentTimeMillis()
        if (!Teste.enviar(c)) { teste = tr("As notificações do app estão desligadas no celular: ligue e teste de novo.", "$NOME notifications are off on the phone: turn them on and test again."); runCatching { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)) }; return }
        teste = tr("Enviada, esperando chegar", "Sent, waiting for it to arrive"); fun achada() = Chegadas.lista().firstOrNull { it.pacote == c.packageName && it.em >= desde }
        escopo.launch { delay(2500); if (achada()?.viu != true) delay(1500); teste = Teste.resultado(achada(), NotifService.ativo != null); n++ } }
    val pedirTeste = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) testar() else infoDoApp(c) }
    Grupo(tr("Teste de verdade", "Real test"), tr("Manda uma notificação de verdade, pelo mesmo caminho das mensagens. Os botões de Experimentar mostram só o desenho.", "Sends a real notification, the same way messages arrive. The Try it buttons only show the drawing.")) {
        Ir(tr("Mandar notificação de teste", "Send a test notification"), ultimo = true) { if (temPost(c)) testar() else pedirTeste.launch(Manifest.permission.POST_NOTIFICATIONS) }
        AnimatedVisibility(teste.isNotEmpty()) { T(teste, 14, Modifier.padding(16.dp, 2.dp, 16.dp, 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, cor = if (teste.startsWith(tr("Funcionou", "It worked"))) VERDE else SEC, linhas = 6) } }
    val vieram = remember(n) { Chegadas.lista() }
    Grupo(tr("Últimas notificações", "Latest notifications"), tr("O que a ilha fez com cada uma. Só o nome do app e a hora, nunca o que estava escrito, e some quando a ilha reinicia. Se uma falhar, mande um print daqui.", "What the island did with each one. Only the app name and time, never what was written, and it's cleared when the island restarts. If one fails, take a screenshot of this.")) {
        if (vieram.isEmpty()) T(tr("Nenhuma ainda. Se chegou alguma e ela não está aqui, o Android não entregou para a ilha: toque em Religar aqui embaixo.", "None yet. If one arrived and isn't here, Android didn't deliver it to the island: tap Restart below."), 14, Modifier.padding(16.dp, 14.dp), cor = SEC, linhas = 5)
        vieram.forEachIndexed { k, v -> val cura = conserto(v.fim, v.pacote, p); Row(Modifier.fillMaxWidth().padding(16.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) {
            T(Imagem.nome(c, v.pacote).ifEmpty { v.pacote } + "  " + android.text.format.DateFormat.getTimeFormat(c).format(java.util.Date(v.em)), 15, linhas = 2)
            T(v.fim, 13, cor = if (v.viu) VERDE else SEC, linhas = 5) }
            if (cura != null) { Spacer(Modifier.width(10.dp)); Botaozinho(cura.first, cura.first + ", " + Imagem.nome(c, v.pacote)) { Ajustes.mudar(cura.second); Toast.makeText(c, tr("Vale a partir da próxima", "Applies from the next one"), Toast.LENGTH_SHORT).show() } } }; Div() }
        Ir(tr("Religar a leitura de notificações", "Restart notification reading"), ultimo = true) { Saude.religarLeitor(c); Toast.makeText(c, tr("Pedido feito ao Android", "Android has been asked"), Toast.LENGTH_SHORT).show(); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ n++ }, 2500) } }
    remember(n) { Medicoes.tempoDaBarra() }?.let { (ultima, maior) -> Grupo(tr("Tempo para se ajustar à barra de status", "Time to adjust to the status bar")) {
        T(tr("Última: $ultima ms. Mais demorada: $maior ms.", "Last: $ultima ms. Slowest: $maior ms."), 16, Modifier.padding(16.dp, 14.dp), linhas = 2) } }
    Anotacoes(p, c, n)
    T(tr("Versão ${versao(c)}", "Version ${versao(c)}"), 13, Modifier.padding(16.dp, 16.dp), cor = SEC)
}

private fun linhas(c: Context, pedir: (String) -> Unit, reler: (Long) -> Unit): List<Linha> {
    val acess = { c.startActivity(IslandTile.acessibilidade()) }
    val ilha = if (IslandService.ativo != null && !Ajustes.atual.ligada) Linha(tr("Ilha na tela", "On-screen island"), tr("Escondida: \"Mostrar a ilha\" está desligado", "Hidden: \"Show the island\" is off"), Nota.CONFERIR, tr("Mostrar", "Show")) { Ajustes.mudar { it.copy(ligada = true) }; reler(300) }
        else if (IslandService.ativo != null) Linha(tr("Ilha na tela", "On-screen island"), tr("Funcionando", "Working"), Nota.BOA)
        else if (Saude.protecaoAvancada(c)) Linha(tr("Ilha na tela", "On-screen island"), tr("A Proteção Avançada do Android está ligada, e com ela a ilha não pode funcionar", "Android's Advanced Protection is on, and the island can't work with it"), Nota.RUIM, tr("Ver", "See")) { c.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
        else if (temAcess(c)) Linha(tr("Ilha na tela", "On-screen island"), tr("Liberada, mas parada. Desligue e ligue de novo", "Allowed, but stopped. Turn it off and on again"), Nota.RUIM, tr("Religar", "Restart")) { if (IslandTile.religar(c)) reler(2500) else acess() }
        else Linha(tr("Ilha na tela", "On-screen island"), tr("Desligada na acessibilidade", "Off in accessibility"), Nota.RUIM, tr("Liberar", "Allow")) { acess() }
    val leitor = if (NotifService.ativo != null) Linha(tr("Notificações e música", "Notifications and music"), tr("Funcionando", "Working"), Nota.BOA)
        else if (temNotif(c)) Linha(tr("Notificações e música", "Notifications and music"), tr("Liberada, mas parada", "Allowed, but stopped"), Nota.RUIM, tr("Religar", "Restart")) { Saude.religarLeitor(c); reler(1500) }
        else Linha(tr("Notificações e música", "Notifications and music"), tr("Falta liberar", "Permission needed"), Nota.RUIM, tr("Liberar", "Allow")) { abrirLeitor(c) }
    val livre = runCatching { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }.getOrDefault(false)
    return listOf(ilha, leitor,
        if (temPost(c)) { if (Relogio.podeTocar(c)) Linha(tr("Fim do timer", "Timer finished"), tr("Pode avisar", "Can alert you"), Nota.BOA) else Linha(tr("Fim do timer", "Timer finished"), tr("Notificações do app desligadas ou sem som, o timer não toca", "App notifications are off or silent, so the timer won't ring"), Nota.RUIM, tr("Abrir", "Open")) { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)) } } else Linha(tr("Fim do timer", "Timer finished"), tr("Sem permissão, o timer não toca", "Without permission the timer won't ring"), Nota.RUIM, tr("Liberar", "Allow")) { pedir(Manifest.permission.POST_NOTIFICATIONS) },
        if (Aparelhos.pode(c)) Linha(tr("Aparelhos Bluetooth", "Bluetooth devices"), tr("Liberado", "Allowed"), Nota.BOA) else Linha(tr("Aparelhos Bluetooth", "Bluetooth devices"), tr("Só reconhece fones e caixas, sem a bateria", "Only recognizes headphones and speakers, without battery"), Nota.CONFERIR, tr("Liberar", "Allow")) { pedir(Manifest.permission.BLUETOOTH_CONNECT) },
        if (livre) Linha(tr("Uso da bateria", "Battery use"), tr("Sem restrições", "Unrestricted"), Nota.BOA) else Linha(tr("Uso da bateria", "Battery use"), tr("Toque em Bateria e escolha Sem restrições", "Tap Battery and choose Unrestricted"), Nota.CONFERIR, tr("Abrir", "Open")) { infoDoApp(c) })
}
@Composable
private fun LinhaSaude(l: Linha) = Row(Modifier.fillMaxWidth().padding(16.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { T(l.nome, 16, linhas = 2); T(l.estado, 13, cor = when (l.nota) { Nota.BOA -> VERDE; Nota.CONFERIR -> SEC; Nota.RUIM -> Color(0xFFFF6961) }, linhas = 3) }
    Spacer(Modifier.width(10.dp))
    if (l.conserto.isEmpty()) Icone(Ic.certo, VERDE, 24.dp) else Botaozinho(l.conserto, "${l.conserto} ${l.nome}", l.f)
}
@Composable
private fun Botaozinho(nome: String, descricao: String, f: () -> Unit) = Toque(f, Modifier.widthIn(max = 132.dp).heightIn(min = 48.dp).background(ROXO_BOTAO, CircleShape).padding(16.dp, 10.dp), descricao = descricao) { T(nome, 14, cor = Color.White, peso = FontWeight.SemiBold, linhas = 3, alinhar = TextAlign.Center) }

@Composable
private fun Anotacoes(p: Prefs, c: Context, n: Int) {
    var lista by remember(n) { mutableStateOf<List<String>?>(null) }
    Grupo(tr("Diagnóstico", "Diagnostics"), tr("Ligue quando uma entrega, corrida ou download aparecer errado. A ilha guarda o formato dessas notificações só neste celular. A lista pode trazer nomes e endereços: leia antes de mandar para alguém.", "Turn this on when a delivery, ride or download looks wrong. The island stores the format of those notifications on this phone only. The list may contain names and addresses: read it before sending it to anyone.")) {
        Chave(tr("Anotar formatos", "Log formats"), p.anotar, tr("Desligado, nada é guardado", "When off, nothing is stored")) { v -> if (!v) Anotado.limpar(); Ajustes.mudar { it.copy(anotar = v) } }
        Ir(if (lista == null) tr("Ver anotações", "See the log") else tr("Esconder anotações", "Hide the log"), ultimo = lista == null) { lista = if (lista == null) Medicoes.anotacoes() else null }
        lista?.let { l ->
            if (l.isEmpty()) T(if (p.anotar) tr("Nada anotado ainda. Volte depois de receber uma dessas notificações.", "Nothing logged yet. Come back after getting one of those notifications.") else tr("Nada anotado.", "Nothing logged."), 14, Modifier.padding(16.dp, 14.dp), cor = SEC, linhas = 3)
            else {
                Ir(tr("Copiar a lista", "Copy the list")) { val feito = runCatching { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(NOME, l.joinToString("\n"))) }.isSuccess
                    Toast.makeText(c, if (feito) tr("Lista copiada", "List copied") else tr("Não consegui copiar", "Couldn't copy"), Toast.LENGTH_SHORT).show() }
                SelectionContainer { Column(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp)) { l.forEach { T(it, 12, cor = SEC, linhas = 12) } } }
            }
        }
    }
}
