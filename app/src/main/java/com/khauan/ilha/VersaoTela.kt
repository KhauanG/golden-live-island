package com.khauan.ilha

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val CINZA = Color(0xFF98989F)

internal fun abrirSite(c: Context, url: String) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

internal fun dizer(f: Novidades.Falha) = when (f) {
    Novidades.Falha.REDE -> tr("Não consegui falar com o GitHub. Confira a internet e tente de novo.", "Couldn't reach GitHub. Check your connection and try again.")
    Novidades.Falha.ESPERAR -> tr("O GitHub pediu para esperar um pouco. Tente de novo em uma hora.", "GitHub asked to wait a bit. Try again in an hour.")
    Novidades.Falha.SEM_VERSAO -> tr("Ainda não há versão publicada no GitHub.", "There's no version published on GitHub yet.")
    Novidades.Falha.ARQUIVO -> tr("O arquivo veio incompleto ou diferente do publicado, e foi apagado. Tente de novo.", "The file came incomplete or different from the published one and was deleted. Try again.")
    Novidades.Falha.ASSINATURA -> tr("Este arquivo não foi assinado com a mesma chave deste app, e foi apagado.", "This file wasn't signed with the same key as this app and was deleted.")
    Novidades.Falha.INSTALAR -> tr("O Android não concluiu a instalação. Tente de novo ou baixe pela página do projeto.", "Android didn't finish installing. Try again or download from the project page.")
    Novidades.Falha.BLOQUEADA -> tr("O celular bloqueou a instalação, provavelmente pelo Play Protect ou pelo Bloqueador automático.", "The phone blocked the installation, probably through Play Protect or Auto Blocker.")
}

@Composable
internal fun VersaoTela(p: Prefs) {
    val c = LocalContext.current; val e by Novidades.estado.collectAsState()
    fun baixar(v: Versao) { if (Novidades.podeInstalar(c)) Novidades.baixar(c, v) else runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName))) } }
    val v = when (val x = e) { is Novidades.Estado.Nova -> x.v; is Novidades.Estado.Baixando -> x.v; is Novidades.Estado.Instalando -> x.v; is Novidades.Estado.Erro -> x.v; else -> null }
    Grupo {
        AnimatedContent(e, Modifier.fillMaxWidth(), { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, contentKey = { it::class }, label = "versao") { x ->
            Column(Modifier.fillMaxWidth().padding(16.dp, 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                val (titulo, sub) = when (x) {
                    is Novidades.Estado.Nova -> tr("Versão ${x.v.nome} disponível", "Version ${x.v.nome} is available") to tr("Você está na ${versao(c)}. Seus ajustes continuam como estão.", "You're on ${versao(c)}. Your settings stay as they are.")
                    is Novidades.Estado.Baixando -> tr("Baixando a ${x.v.nome}", "Downloading ${x.v.nome}") to "${x.pct}%"
                    is Novidades.Estado.Instalando -> tr("Pronta para instalar", "Ready to install") to tr("Confirme na janela do Android.", "Confirm in the Android window.")
                    is Novidades.Estado.Erro -> tr("Não deu certo", "That didn't work") to dizer(x.f)
                    Novidades.Estado.Procurando -> tr("Procurando versão nova", "Looking for a new version") to tr("Só um instante", "Just a moment")
                    Novidades.Estado.EmDia -> tr("Você está na última versão", "You're up to date") to tr("Versão ${versao(c)}", "Version ${versao(c)}")
                    Novidades.Estado.Parado -> tr("Versão ${versao(c)}", "Version ${versao(c)}") to tr("Nenhuma versão nova até agora", "No new version so far")
                }
                T(titulo, 18, peso = FontWeight.SemiBold, linhas = 2); T(sub, 14, Modifier.padding(top = 3.dp), cor = CINZA, linhas = 4)
                if (x is Novidades.Estado.Baixando) { val f = animateFloatAsState(x.pct / 100f, tween(180), label = "pct")
                    Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0xFF39393D)).drawBehind { drawRect(Color(0xFF9B7BFF), size = size.copy(width = size.width * f.value)) }) }
                val botao: Pair<String, () -> Unit>? = when (x) {
                    is Novidades.Estado.Nova -> tr("Baixar e instalar", "Download and install") to { baixar(x.v) }
                    is Novidades.Estado.Baixando -> tr("Cancelar", "Cancel") to { Novidades.cancelar() }
                    is Novidades.Estado.Instalando, Novidades.Estado.Procurando -> null
                    is Novidades.Estado.Erro -> tr("Tentar de novo", "Try again") to { x.v?.let { baixar(it) } ?: Novidades.procurar(c) }
                    else -> tr("Procurar agora", "Check now") to { Novidades.procurar(c) }
                }
                if (botao != null) Toque(botao.second, Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 48.dp).background(if (x is Novidades.Estado.Baixando) Color(0xFF3A3A3C) else ROXO_BOTAO, CircleShape).padding(16.dp, 10.dp)) { T(botao.first, 15, cor = Color.White, peso = FontWeight.SemiBold) }
            }
        }
    }
    val notas = remember(v) { v?.let { Versoes.notas(it.notas, Idioma.ingles) }.orEmpty() }
    if (notas.isNotEmpty()) Grupo(tr("O que mudou", "What's new")) { T(notas, 15, Modifier.padding(16.dp, 14.dp), linhas = 60) }
    Grupo(rodape = tr("A procura acontece com o celular na tomada, para não gastar bateria, ou ao abrir este app. Nada é baixado sem o seu toque.", "Checks happen while the phone is charging, so they don't use battery, or when you open this app. Nothing is downloaded without your tap.")) {
        Chave(tr("Procurar uma vez por dia", "Check once a day"), p.atualizar, tr("Avisa quando sair versão nova", "Tells you when a new version is out"), true) { l -> Ajustes.mudar { it.copy(atualizar = l) }; Novidades.agendar(c) } }
    Grupo(tr("O que passa pela internet", "What goes online"), tr("A ilha só pergunta ao GitHub qual é a última versão. Mensagens, notificações e a lista de apps nunca saem do celular. Como todo site, o GitHub vê o seu endereço de internet.", "The island only asks GitHub what the latest version is. Messages, notifications and your app list never leave the phone. Like any website, GitHub sees your IP address.")) {
        Ir(tr("Página do projeto", "Project page"), "GitHub", ultimo = true) { abrirSite(c, Novidades.PAGINA) } }
}
