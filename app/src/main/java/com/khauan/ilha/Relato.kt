package com.khauan.ilha

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/** O aparelho é da Samsung: alguns caminhos e recursos só existem nele. */
internal val GALAXY get() = Build.MANUFACTURER.equals("samsung", true)

/**
 * O relato que a pessoa escreve. O app não envia nada: abre o formulário do GitHub já preenchido, e quem publica é ela. O diagnóstico leva só números e
 * escolhas dos ajustes: nenhum texto de notificação, contato, nome de aplicativo ou de aparelho.
 */
object Relato {
    enum class Tipo(private val pt: String, private val en: String, val marca: String) {
        PROBLEMA("Problema", "Problem", "bug"), IDEIA("Ideia", "Idea", "enhancement"), APARELHO("Como ficou no meu celular", "How it looks on my phone", "device-report");
        val nome get() = tr(pt, en)
    }
    const val LIMITE = 2000
    /** Listas de apps, aparelhos e respostas prontas dizem coisas sobre a pessoa: ficam sempre de fora. */
    private val PESSOAIS = setOf("favoritos", "semAviso", "semIlha", "soVivos", "modelos", "respostas")
    /** O que está diferente do padrão, como "altura 34". */
    fun mudados(p: JSONObject, padrao: JSONObject) = p.keys().asSequence().filter { it !in PESSOAIS && p.opt(it).toString() != padrao.opt(it).toString() }.sorted().map { "$it ${p.opt(it)}" }.toList()
    /** Quantas tiveram cada fim, sem dizer de que app vieram. */
    fun contas(l: List<Chegadas.Vez>) = l.groupingBy { it.fim.substringBefore(". ").take(90) }.eachCount().entries.sortedByDescending { it.value }.map { "${it.value}x ${it.key}" }
    /** A Samsung guarda "70100" para a One UI 7.1, somada a 90000. */
    fun oneUi(sem: Int) = if (sem < 90_000) "" else (sem - 90_000).let { "${it / 10_000}.${it % 10_000 / 100}" }

    fun diagnostico(c: Context): List<String> {
        val m = c.resources.displayMetrics; val s = IslandService.ativo
        val ui = runCatching { oneUi(Build.VERSION::class.java.getDeclaredField("SEM_PLATFORM_INT").getInt(null)) }.getOrDefault("")
        fun sim(b: Boolean) = if (b) tr("sim", "yes") else tr("não", "no")
        return listOfNotNull(
            "App: ${versao(c)}",
            tr("Aparelho", "Device") + ": ${Build.MANUFACTURER} ${Build.MODEL}",
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" + if (ui.isEmpty()) "" else ", One UI $ui",
            tr("Tela", "Screen") + ": ${m.widthPixels}x${m.heightPixels}, ${m.densityDpi} dpi, " + tr("letra", "font") + " ${c.resources.configuration.fontScale}",
            tr("Ilha funcionando", "Island running") + ": ${sim(s != null)}. " + tr("Leitura de notificações", "Notification access") + ": ${sim(NotifService.ativo != null)}. " + tr("Modo seguro", "Safe mode") + ": ${sim(Saude.seguro)}",
            tr("Economia de energia", "Power saving") + ": ${sim(c.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode)}",
            Saude.ultimaParada(c)?.let { tr("Última parada", "Last stop") + ": ${it.motivo} ${it.onde}".trimEnd() },
            contas(Chegadas.lista()).takeIf { it.isNotEmpty() }?.let { tr("Últimas notificações", "Latest notifications") + ": " + it.joinToString("; ") },
            mudados(Ajustes.atual.json(), Prefs().json()).takeIf { it.isNotEmpty() }?.let { tr("Ajustes mudados", "Changed settings") + ": " + it.joinToString(", ") },
        )
    }
    /** O básico, que vai mesmo sem o diagnóstico: sem isso não dá para entender um relato. */
    fun texto(escrito: String, linhas: List<String>, tudo: Boolean) = escrito.trim() + "\n\n---\n" + (if (tudo) linhas else linhas.take(3)).joinToString("\n") { "- $it" }
    fun titulo(t: Tipo, escrito: String) = "[${t.nome}] " + escrito.trim().lineSequence().first().let { if (it.length <= 70) it else it.take(70).substringBeforeLast(' ') + "…" }
    /** O GitHub recusa endereços muito longos: o corte tira do fim, onde está o diagnóstico. */
    fun endereco(t: Tipo, escrito: String, corpo: String, repo: String = Novidades.REPO): String {
        fun c(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        val base = "https://github.com/$repo/issues/new?labels=${t.marca}&title=${c(titulo(t, escrito))}&body="; var x = corpo
        while (x.isNotEmpty() && base.length + c(x).length > 7500) { x = x.dropLast(maxOf(1, x.length / 20)); if (x.isNotEmpty() && x.last().isHighSurrogate()) x = x.dropLast(1) }
        return base + c(x)
    }
}

private val FRACO = Color(0xFF98989F)

@Composable
internal fun RelatoTela() {
    val c = LocalContext.current
    var tipo by rememberSaveable { mutableStateOf(Relato.Tipo.PROBLEMA) }; var escrito by rememberSaveable { mutableStateOf("") }; var tudo by rememberSaveable { mutableStateOf(false) }
    val linhas = remember { Relato.diagnostico(c) }; val corpo = Relato.texto(escrito, linhas, tudo)
    Grupo(tr("Sobre o que é?", "What is it about?")) { Escolha(Relato.Tipo.entries, tipo, { it.nome }) { tipo = it } }
    Grupo(tr("Conte o que aconteceu", "Tell us what happened"), tr("O relato fica público no GitHub. Não escreva nomes, telefones, endereços nem códigos.", "The report is public on GitHub. Don't write names, phone numbers, addresses or codes.")) {
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(16.dp, 14.dp)) {
            if (escrito.isEmpty()) T(when (tipo) { Relato.Tipo.PROBLEMA -> tr("O que você fez, o que esperava e o que apareceu", "What you did, what you expected and what showed up"); Relato.Tipo.IDEIA -> tr("O que ajudaria no seu dia a dia", "What would help you day to day"); Relato.Tipo.APARELHO -> tr("A ilha ficou em volta da câmera? Cobriu algum ícone?", "Does the island sit around the camera? Does it cover any icon?") }, 16, cor = FRACO, linhas = 4)
            val rotulo = tr("Seu relato", "Your report")
            BasicTextField(escrito, { escrito = it.take(Relato.LIMITE) }, Modifier.fillMaxWidth().semantics { contentDescription = rotulo }, textStyle = TextStyle(Color.White, 16.sp), cursorBrush = SolidColor(ROXO_BOTAO), minLines = 4) } }
    Grupo { Chave(tr("Incluir o diagnóstico", "Include diagnostics"), tudo, tr("Estado da ilha, última parada e ajustes que você mudou. Sem mensagens, contatos ou nomes de apps", "Island status, last stop and settings you changed. No messages, contacts or app names"), true) { tudo = it } }
    Grupo(tr("É exatamente isto que vai", "This is exactly what will be sent")) { SelectionContainer { T(corpo.trim(), 13, Modifier.padding(16.dp, 14.dp), cor = FRACO, linhas = 80) } }
    val pronto = escrito.isNotBlank()
    Toque({ if (pronto) abrirSite(c, Relato.endereco(tipo, escrito, corpo)) else Toast.makeText(c, tr("Escreva o que aconteceu primeiro", "Write what happened first"), Toast.LENGTH_SHORT).show() },
        Modifier.padding(top = 18.dp).fillMaxWidth().heightIn(min = 50.dp).background(if (pronto) ROXO_BOTAO else Color(0xFF3A3A3C), CircleShape).padding(16.dp, 12.dp)) { T(tr("Abrir no GitHub para enviar", "Open on GitHub to send"), 16, cor = Color.White, peso = FontWeight.SemiBold) }
    T(tr("O app não envia nada sozinho: você confere e publica na página do GitHub, com a sua conta.", "The app sends nothing on its own: you review and publish it on the GitHub page, with your account."), 13, Modifier.padding(16.dp, 10.dp), cor = FRACO, linhas = 4)
    Grupo { Ir(tr("Copiar o texto", "Copy the text"), ultimo = true) { val ok = runCatching { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(NOME, corpo)) }.isSuccess
        Toast.makeText(c, if (ok) tr("Texto copiado", "Text copied") else tr("Não consegui copiar", "Couldn't copy"), Toast.LENGTH_SHORT).show() } }
}
