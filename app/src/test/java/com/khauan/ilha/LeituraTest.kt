package com.khauan.ilha

import com.khauan.ilha.Leitura.Chegada
import com.khauan.ilha.Leitura.Gravacao
import org.junit.Assert.assertEquals
import org.junit.Test

class LeituraTest {
 private fun eq(nome: String, quer: Any?, veio: Any?) = assertEquals(nome, quer, veio)
 @Test fun casos() { val L = Leitura; val E = Assunto.ENTREGA; val C = Assunto.CORRIDA; val P = Assunto.ENCOMENDA
 val if_ = "br.com.brainweb.ifood"
 for (s in listOf("Entregue o código 1234 ao entregador","Avisaremos quando o pedido for entregue","Não entregue o código antes")) eq(s,false,L.concluiu(s))
 for (s in listOf("Pedido entregue","Seu pedido foi entregue. Bom apetite!","Objeto entregue ao destinatário","Entrega concluída","Viagem finalizada","Você chegou ao destino","Your order was delivered","Download concluído","Seu pacote foi entregue","Tu pedido fue entregado","Entregue")) eq(s,true,L.concluiu(s))
 for (s in listOf("Será entregue hoje","Não foi entregue","Objeto não entregue - destinatário ausente","Seu pedido será entregue até 20:15","Seu pedido chega em 8 min","Your order will be delivered soon")) eq(s,false,L.concluiu(s))
 for (s in listOf("Pedido cancelado","Sua corrida foi cancelada","O motorista cancelou a corrida")) eq(s,true,L.cancelou(s)); for (s in listOf("Cancele quando quiser","Seu pedido não pode ser cancelado","Seu pedido não foi cancelado")) eq(s,false,L.cancelou(s))
 eq("when",false,L.concluiu("We'll notify you when your order is delivered")); eq("isd",true,L.concluiu("Your order is delivered"))
 for ((s,e) in listOf("Seu pedido do Restaurante Bom Sabor saiu para entrega" to 2,"Entregador a caminho do restaurante" to 1,"Seu pedido está a caminho" to 2,"Pedido confirmado pelo restaurante" to 0,"O restaurante está preparando seu pedido" to 1,"Pedido pronto, aguardando entregador" to 1,"Seu entregador chegou" to 2,"Recebemos seu pedido" to 0,"Pedido entregue" to 3,"Your order is on the way" to 2,"Preparing your order" to 1,"Tu pedido va en camino" to 2,"Novidades" to -1,"Pedido cancelado" to -1,"Chega em 8 min" to -1,"Seu pedido chega em 40 min" to -1,"Entregador chegou ao restaurante" to 1,"Seu pedido do Mercado Central chegou" to 2)) eq(s,e,L.etapa(E,s))
 for ((s,e) in listOf("Objeto postado" to 0,"Objeto em trânsito - por favor aguarde" to 1,"Objeto em transferência" to 1,"Objeto saiu para entrega ao destinatário" to 2,"Objeto entregue ao destinatário" to 3,"Objeto aguardando retirada" to 2,"Sua compra chega hoje" to 2,"Out for delivery" to 2)) eq(s,e,L.etapa(P,s))
 for ((s,e) in listOf("Procurando motorista" to 0,"Seu motorista chega em 3 min" to 1,"Seu motorista chegou" to 1,"João aceitou sua corrida" to 1,"A caminho do destino" to 2,"Viagem iniciada" to 2,"Viagem finalizada" to 3,"Driver is on the way" to 1,"Arriving in 8 mins" to 1,"Finding your driver" to 0,"Corrida cancelada" to -1)) eq(s,e,L.etapa(C,s))
 eq("99a",E,L.doisEmUm("com.taxis99","Seu pedido saiu para entrega")); eq("99b",C,L.doisEmUm("com.taxis99","Seu motorista chega em 3 min")); eq("99c",null,L.doisEmUm(if_,"x"))
 for ((s,e) in listOf("Seu pedido saiu para entrega" to true,"Pedido confirmado" to true,"Cupom de R$ 20 no seu pedido a caminho" to false,"Bateu a fome? Chega em 30 min" to false,"Pedido entregue" to false,"Entrega grátis chegou" to false,"Avalie seu pedido" to false,"Seu entregador está chegando" to true)) eq("aviso $s",e,L.avisoDePedido(if_,s))
 eq("aviso outro",false,L.avisoDePedido("com.whatsapp","Seu pedido saiu para entrega"))
 val su="com.android.systemui"; val vn="com.sec.android.app.voicenote"
 eq("g1",Gravacao(true,false),L.gravacao(su,"Gravando a tela",listOf("Parar"),true)); eq("g2",Gravacao(true,false),L.gravacao(su,"Recording screen and audio",listOf("Stop"),true)); eq("g3",null,L.gravacao(su,"Gravação de tela salva Toque para ver",listOf("Compartilhar"),false))
 eq("g4",null,L.gravacao(su,"Processando gravação de tela",listOf(),false)); eq("g5",Gravacao(false,false),L.gravacao(vn,"Voz 001",listOf("Pausar","Salvar"),true)); eq("g6",Gravacao(false,true),L.gravacao(vn,"Voz 001",listOf("Retomar","Salvar"),false)); eq("g7",null,L.gravacao(vn,"Gravação salva",listOf(),false)); eq("g8",null,L.gravacao("com.spotify.music","Recording",listOf("Pause"),true)); eq("g9",Gravacao(true,false),L.gravacao(su,"Grabando pantalla",listOf("Detener"),true)); eq("g10",null,L.gravacao(su,"Lanterna ligada",listOf("Parar"),false))
 val tg="org.telegram.messenger"
 eq("t1",true,L.falando(tg,"Ongoing Telegram call Maria",listOf("End call"))); eq("t2",true,L.falando(tg,"Ongoing Voice Chat Grupo",listOf("Leave voice chat"))); eq("t3",false,L.falando(tg,"Maria Oi",listOf("Responder","Marcar como lida"))); eq("t4",false,L.falando(tg,"Telegram Live Location sharing with Maria",listOf("Stop Sharing Location"))); eq("t5",true,L.falando(tg,"Chamada do Telegram em andamento Maria",listOf("Encerrar"))); eq("t6",false,L.falando("com.x","Ongoing Telegram call",listOf("End call")))
 eq("r1",0,L.roteador("com.google.android.networkstack.tethering","Ponto de acesso ou tethering ativo Toque para configurar.")); eq("r2",0,L.roteador("com.android.networkstack.tethering","Tethering or hotspot active")); eq("r3",2,L.roteador(su,"Roteador Wi-Fi ativo 2 dispositivos conectados")); eq("r4",null,L.roteador("com.android.networkstack.tethering","O tethering está desativado")); eq("r5",null,L.roteador("com.anchorfree","Hotspot Shield")); eq("r6",0,L.roteador("com.android.networkstack.tethering","Conexión compartida o punto de acceso activos"))
 eq("c1",Chegada("12 min","5,2 km","15:52"),L.chegada("12 min · 5,2 km · 15:52")); eq("c2",Chegada("1 h 5 min","80 km","3:52 PM"),L.chegada("1 h 5 min - 80 km - 3:52 PM ETA")); eq("c3",Chegada("24 min","8.5 km",""),L.chegada("24 min • 8.5 km")); eq("c4",null,L.chegada("Google Maps")); eq("c5",Chegada("12 min","5 km","15:52"),L.chegada("12\u00A0min · 5\u00A0km · Chegada às 15:52"))
  }
}
