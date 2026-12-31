package com.khauan.ilha
import org.junit.Assert.*
import org.junit.Test
class EntregueTest {
    @Test fun curto() { for (s in listOf("iFood Entregue!", "iFood Entregue às 19:42", "Rappi Oba! Entregue", "Uber Eats Delivered", "Mercado Livre Entregue", "Pedido entregue")) assertTrue(s, Leitura.concluiu(s)) }
    @Test fun ainda() { for (s in listOf("Será entregue às 19:42", "Não entregue.", "Quando o pedido for entregue, avalie", "Entregue o código ao entregador", "vai ser entregue.", "Ainda não foi entregue!", "deve ser entregue até 20:10", "Pedido entregue ao entregador")) assertFalse(s, Leitura.concluiu(s)) }
}
