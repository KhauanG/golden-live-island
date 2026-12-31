package com.khauan.ilha

/**
 * Decide o que um aviso novo faz com o que já está na ilha. A pessoa pode perder um sinal breve do sistema, nunca a mensagem que está
 * lendo, uma chamada ou um alarme. Só regra, sem nada do Android.
 */
object Porteiro {
    enum class Vez { ENTRA, ESPERA, FORA }
    /** [ate]: depois disso (relógio desde o boot) o aviso já não diz nada de novo. */
    data class Espera(val i: Item, val segundos: Int, val ate: Long)

    private val SISTEMA = setOf(Tipo.CARGA, Tipo.FRACA, Tipo.FONE, Tipo.SOM, Tipo.DESBLOQUEIO, Tipo.APARELHO, Tipo.FOCO, Tipo.REDE)
    fun doSistema(i: Item) = i.tipo in SISTEMA
    /** Mensagem, ou etapa de pedido montada de um aviso comum: para quem lê é o mesmo, e nenhuma se perde por ter chegado numa hora ruim. */
    fun mensagem(i: Item) = i.tipo == Tipo.NOTIFICACAO || i.chave.startsWith("p:")
    /** Tempo mínimo de um sinal na tela: som e Não perturbe mudam juntos, e o segundo engoliria o primeiro. */
    private const val LER = 900L
    private const val CABEM = 3

    /** [ha]: há quanto tempo [atual] apareceu. [ocupada]: outro cartão está aberto. [toca]: há chamada ou alarme tocando. */
    fun decidir(novo: Item, atual: Item?, ha: Long, ocupada: Boolean, toca: Boolean): Vez {
        if (novo.chave == Relogio.FIM) return Vez.ENTRA
        if (!ocupada && atual?.chave == novo.chave) return Vez.ENTRA // o mesmo assunto se atualiza no lugar
        val sinal = doSistema(novo)
        val barra = ocupada || toca || atual != null && (atual.chave == Relogio.FIM || sinal && segura(novo, atual, ha))
        return if (!barra) Vez.ENTRA else if (novo.tipo == Tipo.DESBLOQUEIO || !sinal && !mensagem(novo)) Vez.FORA else Vez.ESPERA
    }
    private fun segura(novo: Item, atual: Item, ha: Long) = when (atual.tipo) {
        Tipo.DESBLOQUEIO -> false
        Tipo.FRACA -> novo.tipo != Tipo.CARGA // ligou na tomada: a bateria fraca já foi resolvida
        Tipo.APARELHO -> true // a animação toca uma vez só
        else -> !doSistema(atual) || ha < LER
    }
    fun validade(i: Item) = if (mensagem(i) || i.tipo == Tipo.FRACA) 60_000L else 8_000L

    /** A fila guarda uma versão de cada assunto e uma mensagem só: as outras já estão na pilha ou nas notificações. */
    fun juntar(fila: List<Espera>, e: Espera): List<Espera> {
        val l = fila.filter { it.i.chave != e.i.chave && !(it.i.tipo == Tipo.NOTIFICACAO && e.i.tipo == Tipo.NOTIFICACAO) } + e
        return if (l.size <= CABEM) l else l - (l.firstOrNull { it.i.tipo != Tipo.NOTIFICACAO && it.i.tipo != Tipo.FRACA } ?: l.first())
    }
    /** Mensagem primeiro, depois bateria fraca, depois a ordem de chegada; o que venceu sai. */
    fun proximo(fila: List<Espera>, agora: Long): Pair<Espera?, List<Espera>> {
        val l = fila.filter { it.ate > agora }
        val e = l.firstOrNull { it.i.tipo == Tipo.NOTIFICACAO } ?: l.firstOrNull { it.i.tipo == Tipo.FRACA } ?: l.firstOrNull()
        return e to l.filter { it !== e }
    }
}
