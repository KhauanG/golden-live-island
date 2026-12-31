package com.khauan.ilha

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class Visual(private val pt: String, private val en: String) { PRETO("Preto clássico", "Classic black"), VIDRO("Vidro", "Glass"), VIDRO_ROXO("Vidro roxo", "Purple glass"), CAPA("Cor da atividade", "Activity color"), PROPRIA("Cor própria", "Custom color"); val nome get() = tr(pt, en) }
enum class Bloqueio(private val pt: String, private val en: String) { TOPO("No topo", "At the top"), EMBAIXO("Embaixo", "At the bottom"), OCULTA("Oculta", "Hidden"); val nome get() = tr(pt, en) }
enum class Onda(private val pt: String, private val en: String) { ECONOMICA("Econômica", "Saver"), FLUIDA("Fluida", "Smooth"), PARADA("Parada", "Still"); val nome get() = tr(pt, en) }
enum class Previas(private val pt: String, private val en: String) { SEMPRE("Sempre", "Always"), DESLIZANDO("Só ao deslizar", "Only when swiping"), NUNCA("Nunca", "Never"); val nome get() = tr(pt, en) }
enum class Deitado(private val pt: String, private val en: String) { IMPORTANTE("Só o importante", "Only what matters"), TUDO("Tudo", "Everything"), NADA("Nada", "Nothing"); val nome get() = tr(pt, en) }
enum class Aviso(private val pt: String, private val en: String) { CARTAO("Cartão", "Card"), COMPACTO("Compacto", "Compact"); val nome get() = tr(pt, en) }
enum class Gesto(private val pt: String, private val en: String) {
    EXPANDIR("Expandir a ilha", "Expand the island"), ABRIR("Abrir o app", "Open the app"), NOTIFICACOES("Abrir notificações", "Open notifications"), PAINEL("Abrir painel rápido", "Open quick settings"),
    TOCAR("Tocar ou pausar", "Play or pause"), PROXIMA("Próxima música", "Next track"), LANTERNA("Lanterna", "Flashlight"), CAPTURA("Capturar a tela", "Take a screenshot"), NADA("Nada", "Nothing");
    val nome get() = tr(pt, en)
}

enum class Ritmo(private val pt: String, private val en: String) { NATURAL("Natural", "Natural"), AGIL("Ágil", "Swift"), SISTEMA("Igual ao Android", "Same as Android"); val nome get() = tr(pt, en) }

data class Prefs(
    val ligada: Boolean = true,
    // formato, em dp
    val largura: Int = 104, val altura: Int = 32, val deslocX: Int = 0, val deslocY: Int = 0,
    val autoY: Boolean = true, val raio: Int = 44, val repouso: Boolean = true,
    // aparência
    val visual: Visual = Visual.PRETO, val cor: Int = 0xFF2B1A5E.toInt(), val opacidade: Int = 72,
    val borda: Boolean = false, val brilho: Boolean = false, val elastico: Int = 60, val velocidade: Int = 100,
    // atividades
    val musica: Boolean = true, val notificacoes: Boolean = true, val chamadas: Boolean = true, val progresso: Boolean = true,
    val cronometros: Boolean = true, val carregador: Boolean = true, val bateriaFraca: Boolean = true, val fones: Boolean = true,
    val somModo: Boolean = true, val lanterna: Boolean = true, val desbloqueio: Boolean = true,
    val aviso: Aviso = Aviso.CARTAO, val duracao: Int = 5, val pausaSome: Int = 60, val previas: Previas = Previas.SEMPRE, val guardar: Boolean = true, val limite: Int = 150, val medirBarra: Boolean = true,
    // gestos
    val toque: Gesto = Gesto.EXPANDIR, val segurar: Gesto = Gesto.ABRIR, val toqueDuplo: Gesto = Gesto.NADA,
    val baixo: Gesto = Gesto.NOTIFICACOES, val vibrar: Boolean = true,
    // quando mostrar
    val bloqueio: Bloqueio = Bloqueio.TOPO, val alturaBloqueio: Int = 34, val esconderTexto: Boolean = true,
    val deitado: Deitado = Deitado.IMPORTANTE, val sumirCheia: Boolean = true, val emVideos: Boolean = true,
    // bateria
    val onda: Onda = Onda.ECONOMICA, val pararNaEconomia: Boolean = false,
    // apps
    val favoritos: List<String> = emptyList(), val semAviso: Set<String> = emptySet(), val semIlha: Set<String> = emptySet(),
    // aparelhos: a animação ao conectar e o modelo escolhido para cada nome
    val aparelhos: Boolean = true, val modelos: Map<String, String> = emptyMap(),
    /** Abre o cartão por instantes quando uma entrega ou corrida muda de etapa. */
    val abrirEtapa: Boolean = true,
    // eventos do sistema
    val foco: Boolean = true, val roteador: Boolean = true, val aviao: Boolean = false, val gravacoes: Boolean = true, val alarmes: Boolean = true,
    val desconexao: Boolean = true, val foneFraco: Boolean = true,
    /** Junta avisos comuns de um pedido numa atividade só. */
    val juntarPedidos: Boolean = true,
    /** Mensagem que o Não perturbe silencia ainda aparece na ilha, que não faz som nem acende a tela. */
    val noFoco: Boolean = true,
    /** Mostra também as notificações que o app ou o celular marcou como silenciosas. */
    val silenciosas: Boolean = true,
    /** Guarda só no aparelho o formato das notificações ao vivo, para conferir uma regra. */
    val anotar: Boolean = false,
    /** Ritmo das animações da ilha, que não precisa seguir a escala do Android. "Remover animações" sempre vale. */
    val ritmo: Ritmo = Ritmo.NATURAL,
    /** Fio cinza em volta da ilha preta com o celular no modo escuro, como no iPhone. */
    val fio: Boolean = true,
    /** Avisos do canal de propaganda do app também abrem a ilha. */
    val propaganda: Boolean = false,
    /** Apps que só aparecem com atividade ao vivo (pedido, corrida, rota, chamada, música), sem recados. */
    val soVivos: Set<String> = emptySet(),
    /** Respostas de um toque oferecidas ao responder. */
    val respostas: List<String> = listOf("👍", tr("Ok", "OK"), tr("Já respondo", "I'll reply soon")),
    /** Pergunta ao GitHub, uma vez por dia, se há versão nova. É o único uso da internet. */
    val atualizar: Boolean = true,
) {
    fun json(): JSONObject = JSONObject().apply {
        put("ligada", ligada); put("largura", largura); put("altura", altura); put("deslocX", deslocX); put("deslocY", deslocY)
        put("autoY", autoY); put("raio", raio); put("repouso", repouso); put("visual", visual.name); put("cor", cor)
        put("opacidade", opacidade); put("borda", borda); put("brilho", brilho); put("elastico", elastico); put("velocidade", velocidade)
        put("musica", musica); put("notificacoes", notificacoes); put("chamadas", chamadas); put("progresso", progresso)
        put("cronometros", cronometros); put("carregador", carregador); put("bateriaFraca", bateriaFraca); put("fones", fones)
        put("somModo", somModo); put("lanterna", lanterna); put("desbloqueio", desbloqueio); put("aviso", aviso.name)
        put("duracao", duracao); put("pausaSome", pausaSome); put("previas", previas.name); put("guardar", guardar); put("limite", limite); put("medirBarra", medirBarra); put("toque", toque.name); put("segurar", segurar.name)
        put("toqueDuplo", toqueDuplo.name); put("baixo", baixo.name); put("vibrar", vibrar); put("bloqueio", bloqueio.name)
        put("alturaBloqueio", alturaBloqueio); put("esconderTexto", esconderTexto); put("deitado", deitado.name)
        put("telaCheia", sumirCheia); put("emVideos", emVideos); put("onda", onda.name); put("pararNaEconomia", pararNaEconomia)
        put("favoritos", JSONArray(favoritos)); put("semAviso", JSONArray(semAviso.toList())); put("semIlha", JSONArray(semIlha.toList())); put("aparelhos", aparelhos); put("modelos", JSONObject(modelos)); put("abrirEtapa", abrirEtapa)
        put("foco", foco); put("roteador", roteador); put("aviao", aviao); put("gravacoes", gravacoes); put("alarmes", alarmes); put("desconexao", desconexao); put("foneFraco", foneFraco); put("juntarPedidos", juntarPedidos); put("noFoco", noFoco); put("silenciosas", silenciosas); put("anotar", anotar)
        put("ritmo", ritmo.name); put("fio", fio); put("propaganda", propaganda); put("soVivos", JSONArray(soVivos.toList())); put("respostas", JSONArray(respostas)); put("atualizar", atualizar)
    }

    companion object {
        private inline fun <reified T : Enum<T>> JSONObject.e(k: String, d: T): T =
            enumValues<T>().firstOrNull { it.name == optString(k) } ?: d
        private fun JSONObject.l(k: String): List<String> = optJSONArray(k)?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()

        /** Lê o que existir e usa o padrão para o resto; medidas fora da faixa são trazidas para dentro dela. */
        fun de(o: JSONObject): Prefs {
            val d = Prefs()
            fun b(k: String, p: Boolean) = o.optBoolean(k, p)
            fun i(k: String, p: Int, f: IntRange) = o.optInt(k, p).coerceIn(f)
            return Prefs(
                b("ligada", d.ligada), i("largura", d.largura, 60..200), i("altura", d.altura, 22..48), i("deslocX", 0, -120..120),
                i("deslocY", 0, -20..60), b("autoY", true), i("raio", d.raio, 12..56), b("repouso", true),
                o.e("visual", d.visual), o.optInt("cor", d.cor), i("opacidade", d.opacidade, 20..100), b("borda", d.borda), b("brilho", d.brilho),
                i("elastico", d.elastico, 0..100), i("velocidade", d.velocidade, 50..200),
                b("musica", true), b("notificacoes", true), b("chamadas", true), b("progresso", true), b("cronometros", true),
                b("carregador", true), b("bateriaFraca", true), b("fones", true), b("somModo", true), b("lanterna", true), b("desbloqueio", true),
                o.e("aviso", d.aviso), i("duracao", d.duracao, 2..15), i("pausaSome", d.pausaSome, 5..120), o.e("previas", d.previas), b("guardar", true), i("limite", d.limite, 130..300), b("medirBarra", true),
                o.e("toque", d.toque), o.e("segurar", d.segurar), o.e("toqueDuplo", d.toqueDuplo), o.e("baixo", d.baixo), b("vibrar", true),
                o.e("bloqueio", d.bloqueio), i("alturaBloqueio", d.alturaBloqueio, 0..300), b("esconderTexto", true), o.e("deitado", d.deitado),
                b("telaCheia", o.optString("deitado") != "TUDO" || o.optBoolean("sumirCheia")), b("emVideos", d.emVideos), o.e("onda", d.onda), b("pararNaEconomia", d.pararNaEconomia),
                o.l("favoritos").take(4), o.l("semAviso").toSet(), o.l("semIlha").toSet(),
                b("aparelhos", true), o.optJSONObject("modelos")?.let { m -> m.keys().asSequence().take(100).associateWith { m.optString(it) } } ?: emptyMap(),
                abrirEtapa = b("abrirEtapa", true), foco = b("foco", true), roteador = b("roteador", true), aviao = b("aviao", false), gravacoes = b("gravacoes", true), alarmes = b("alarmes", true),
                desconexao = b("desconexao", true), foneFraco = b("foneFraco", true), juntarPedidos = b("juntarPedidos", true), noFoco = b("noFoco", true), silenciosas = b("silenciosas", true), anotar = b("anotar", false),
                ritmo = o.e("ritmo", d.ritmo), fio = b("fio", true), propaganda = b("propaganda", false), soVivos = o.l("soVivos").toSet(), respostas = if (o.has("respostas")) o.l("respostas").take(6) else d.respostas, atualizar = b("atualizar", true),
            )
        }
    }
}

object Ajustes {
    val fluxo = MutableStateFlow(Prefs())
    val atual get() = fluxo.value
    private var ctx: Context? = null
    private fun sp() = ctx?.getSharedPreferences("ilha", Context.MODE_PRIVATE)

    fun iniciar(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        sp()?.getString("p", null)?.let { s -> runCatching { Prefs.de(JSONObject(s)) }.onSuccess { fluxo.value = it } }
    }
    fun mudar(f: (Prefs) -> Prefs) {
        fluxo.value = f(fluxo.value)
        h.removeCallbacks(gravar); h.postDelayed(gravar, 300) // arrastar uma régua muda dezenas de vezes: grava uma
    }
    private val h by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private val gravar = Runnable { sp()?.edit()?.putString("p", fluxo.value.json().toString())?.apply() }
    /** Ao sair da tela de ajustes, sem esperar. */
    fun gravarJa() { if (h.hasCallbacks(gravar)) { h.removeCallbacks(gravar); gravar.run() } }
}
