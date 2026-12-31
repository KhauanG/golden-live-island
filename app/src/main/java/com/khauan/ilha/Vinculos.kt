package com.khauan.ilha

/** O que se leu de um aparelho, de uma vez só e fora da linha principal. [som]: fone, caixa ou carro, que aparece quando o áudio conecta. */
data class Lido(val id: String, val nome: String, val modelo: Modelo3D?, val som: Boolean = false, val bateria: Int = -1, val conectado: Boolean = false)

/**
 * O estado de cada aparelho pareado, por endereço, alimentado só pelos avisos do sistema. Não toca no Android: recebe o que aconteceu e
 * quando, e responde se vale mostrar algo. Só a linha principal usa.
 */
class Vinculos {
    class Par(val id: String) {
        var nome = ""; var modelo: Modelo3D? = null; var som = false; var bateria = -1; var ligado = false
        /** Esta conexão já teve cartão, ou já existia quando a ilha começou. */ internal var anunciado = false
        /** Quando caiu; zero depois de confirmada ou desfeita. */ internal var queda = 0L
        /** Quando o áudio dele caiu sem o aparelho cair. */ internal var semSom = 0L
        internal var fraca = false; internal var saiuEm: Long? = null
    }
    private val pares = LinkedHashMap<String, Par>()
    private val mostrou = HashMap<String, Long>(); private val caiu = HashMap<String, Long>()
    operator fun get(id: String) = pares[id]

    private fun por(l: Lido): Par = pares.getOrPut(l.id) { Par(l.id) }.also { it.nome = l.nome; it.modelo = l.modelo; it.som = l.som; if (l.bateria in 0..100) it.bateria = l.bateria }
    /** O que já existia ao iniciar: nada disso abre cartão. O que um aviso já contou vale mais. */
    fun semear(l: List<Lido>) = l.forEach { if (it.id !in pares) por(it).apply { ligado = it.conectado; anunciado = it.conectado } }
    /** Um dos transportes ou o áudio conectou. Voltar antes de a queda ser confirmada continua a mesma conexão. */
    fun conectou(l: Lido, agora: Long = 0) { por(l).apply {
        if (!ligado) bateria = l.bateria // o nível de antes de cair pode ter horas
        if (queda > 0 && agora - queda > 5000) { anunciado = false; semSom = 0 } // o celular dormiu antes de confirmar a queda
        queda = 0; ligado = true } }
    /** O outro lado de um fone LE: aparelho diferente, mesmo nome, ainda ligado. */
    private fun outroLado(p: Par) = p.som && pares.values.any { it !== p && it.ligado && it.som && it.nome == p.nome }
    /** Vale o cartão? Uma vez por conexão. [espera] é quanto tempo depois de cair a volta ainda é o alcance oscilando. */
    fun anunciar(id: String, nome: String, agora: Long, espera: Long): Boolean {
        val p = pares[id]
        if (p != null && p.anunciado) { val voltou = p.semSom > 0 && agora - p.semSom > 5000; p.semSom = 0; if (!voltou) return false }
        if (p != null && !p.anunciado && outroLado(p) && pares.values.any { it !== p && it.ligado && it.anunciado && it.nome == nome }) { p.anunciado = true; return false }
        // Pelo nome também: os dois lados de um fone LE são aparelhos diferentes com o mesmo nome.
        val vale = Aparelhos.vale(agora, listOfNotNull(mostrou[id], mostrou["=$nome"]).maxOrNull(), caiu[id], espera, if (p?.som == false) 600_000 else 20_000) // relógio no limite do alcance cai e volta o dia todo: um cartão a cada 10 min, como na saída
        p?.anunciado = true
        if (vale) { if (mostrou.size > 100) mostrou.clear(); mostrou[id] = agora; mostrou["=$nome"] = agora }
        return vale
    }
    fun somCaiu(id: String, agora: Long) { pares[id]?.semSom = agora }
    /** O aparelho caiu de vez, e não só um dos transportes: quem chama já conferiu. Falso quando ele nem estava ligado. */
    fun caiu(id: String, agora: Long): Boolean { val p = pares[id]?.takeIf { it.ligado } ?: return false
        p.ligado = false; p.queda = agora; if (caiu.size > 100) caiu.clear(); caiu[id] = agora; return true }
    /** Um instante depois da queda: devolve o aparelho se continua fora e vale avisar. Relógio no limite do alcance avisa no máximo a cada 10 min. */
    fun confirmar(id: String, agora: Long): Par? {
        val p = pares[id] ?: return null; if (p.ligado || p.queda == 0L) return null
        val velha = agora - p.queda > 10_000; p.queda = 0; p.anunciado = false; p.semSom = 0
        if (velha || outroLado(p) || p.modelo == null || p.saiuEm?.let { agora - it < if (p.som) 120_000 else 600_000 } == true) return null
        p.saiuEm = agora; return p
    }
    /** Bluetooth desligado: tudo caiu porque a pessoa quis, sem aviso nenhum. */
    fun apagou() { mostrou.clear(); caiu.clear(); pares.values.forEach { it.ligado = false; it.anunciado = false; it.queda = 0; it.semSom = 0 } }

    /** -1 é o aparelho saindo: o último nível conhecido fica. */
    fun bateria(id: String, v: Int) { val p = pares[id] ?: return; if (v !in 0..100) return; p.bateria = v; if (v > 30) p.fraca = false }
    /** Fone ligado, com pouca bateria e ainda sem aviso. */
    fun fraca(): Par? = pares.values.firstOrNull { it.ligado && it.som && it.modelo != null && it.bateria in 0..20 && !it.fraca }
    fun avisada(id: String) { pares[id]?.let { if (it.bateria in 0..20) it.fraca = true } }

    /** Bateria do fone ligado com este [nome], já limpo. Os dois lados de um fone LE têm o mesmo nome: vale o menor. */
    fun carga(nome: String): Int = pares.values.filter { it.ligado && it.som && it.bateria >= 0 && Aparelhos.limpo(it.nome) == nome }.minOfOrNull { it.bateria } ?: -1
    fun resumo(): List<String> = pares.values.sortedWith(compareByDescending<Par> { it.ligado }.thenBy { it.nome })
        .map { p -> Aparelhos.limpo(p.nome) + (if (p.ligado) tr(" · conectado", " · connected") else tr(" · desconectado", " · disconnected")) + if (p.ligado && p.bateria >= 0) " · ${p.bateria}%" else "" }
}
