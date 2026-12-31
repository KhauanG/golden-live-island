package com.khauan.ilha

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow

/** Um botão próprio do player: curtir, aleatório, voltar 15 s. */
data class AcaoMidia(val id: String, val nome: String, val icone: Bitmap?)
/** Para onde o som pode ir. */
data class Saida(val id: String, val nome: String, val atual: Boolean, val fone: Boolean)

/** O que o cartão de música pede ao player e ao sistema. O desenho só fala com este objeto, sempre da linha principal. */
object Som {
    /** Nome de onde a música está saindo: "Galaxy Buds FE", "Este celular", "TV". */
    val saida = MutableStateFlow("")
    /** Bateria do fone por onde o som sai; -1 quando não se sabe. */
    val carga = MutableStateFlow(-1)
    /** Botões próprios do player, por chave da música. Só preenchido com o cartão aberto. */
    val acoes = MutableStateFlow<Map<String, List<AcaoMidia>>>(emptyMap())
    /** Saídas oferecidas; vazio até [listarSaidas], e sempre que não houver pelo menos duas: aí o caminho é [abrirSaida]. */
    val saidas = MutableStateFlow<List<Saida>>(emptyList())
    /** Chave da música com o cartão aberto. */
    var aberto: String? = null; private set
    private val abertos = LinkedHashSet<String>()
    private val midia get() = NotifService.ativo?.midia

    /** [escolhe]: a música passa a ser a atividade da ilha. */
    fun alternar(chave: String, escolhe: Boolean = true) { if (escolhe) Central.preferida.value = chave; midia?.alternar(chave) }
    /** Volta ou avança [ms] na faixa. */
    fun pular(chave: String, ms: Long) { midia?.pular(chave, ms) }
    fun acionar(chave: String, id: String) { midia?.acionar(chave, id) }
    /** O cartão desta música abriu ou fechou: só aberto vale ler botões e saída. */
    fun cartao(chave: String, aberto: Boolean) {
        if (aberto) { abertos += chave; this.aberto = chave; IslandService.ativo?.let(Rotas::ligar); midia?.lerAcoes(chave) }
        else { abertos -= chave; if (this.aberto == chave) { this.aberto = abertos.lastOrNull(); this.aberto?.let { midia?.lerAcoes(it); lerSaida() } ?: run { Rotas.desligar(); acoes.value = emptyMap() } } } // ao trocar de música, a nova abre antes de a velha fechar
    }
    fun lerCarga() { if (aberto != null) carga.value = Conexoes.carga(saida.value) }
    fun lerSaida() { val ch = aberto ?: return; Rotas.lerSaida(midia?.remota(ch) == true) }
    fun listarSaidas() { if (aberto != null) IslandService.ativo?.let(Rotas::procurar) }
    fun mudarSaida(id: String) { if (aberto != null) Rotas.mudar(id) }
    /** Seletor de saída do próprio Android. */
    fun abrirSaida(chave: String) { IslandService.ativo?.let { Rotas.seletor(it, chave, midia?.sinal(chave)) } }
    fun volume(chave: String, v: Float) { midia?.volume(chave, v) }
}
