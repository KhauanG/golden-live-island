<div align="center">

<a href="docs/pt/video.mp4"><img src="docs/demo.gif" alt="Golden Live Island, para Samsung Galaxy" width="100%"></a>

# Golden Live Island

**Uma ilha viva em volta da câmera, para Samsung Galaxy.**

Música, chamadas, timer, entregas, rotas e mensagens, a um toque de qualquer tela.

[Baixar](../../releases/latest) · [Ver o vídeo](docs/pt/video.mp4) · [English](README.md) · [Privacidade](PRIVACIDADE.md) · [Enviar feedback](../../issues/new)

</div>

<p align="center">
  <img src="docs/pt/music.jpg" alt="Cartão de música" width="24%">
  <img src="docs/pt/chat.jpg" alt="Cartão de conversa" width="24%">
  <img src="docs/pt/delivery.jpg" alt="Cartão de entrega" width="24%">
  <img src="docs/pt/route.jpg" alt="Cartão de rota" width="24%">
</p>
<p align="center"><sub>Os celulares são simulados. A ilha neles é desenhada pelo próprio app.</sub></p>

## O que ela faz

- **Vive em volta da câmera.** A pílula mede o relógio, as notificações, o sinal e a bateria na barra de status e se ajusta ao espaço que sobra, para não cobrir nada.
- **Várias atividades ao mesmo tempo.** Cada uma vira um pequeno risco curvo ao lado da pílula. Deslize para trocar, toque para ver a prévia.
- **Música.** Capa, onda animada, barra de posição, saltos de 10 segundos e troca da saída de som.
- **Mensagens.** A conversa, a foto recebida e respostas prontas, sem sair do que você está fazendo.
- **Entregas, corridas e rotas.** Lê as etapas e o tempo na própria notificação: "chega em 8 min" vira uma barra de andamento.
- **Aparelhos em 3D.** Uma animação quando o relógio, o fone ou a caixa de som conecta, com a bateria dele.
- **Timer, cronômetro, alarme, chamadas, lanterna, gravação, roteador, Não perturbe** e mais.
- **Do seu jeito.** Tamanho, cores, gestos, ritmo das animações, o que cada app mostra e onde a ilha some.

## Feita para poupar bateria

A ilha só reage quando o Android avisa que algo mudou. Com a tela apagada, ela não desenha nada. A procura por versão nova acontece no máximo uma vez por dia, com o celular na tomada.

## O que precisa

| | |
|---|---|
| Android | 12 ou mais novo |
| Samsung Galaxy | Para ele a ilha foi desenhada e ajustada |
| Outras marcas | Experimental. Deve funcionar, mas ainda não foi conferida em cada celular. [Conte como ficou no seu](../../issues/new) |

Limites conhecidos: em celulares com a câmera no canto, a ilha fica no meio da tela; e recortes largos podem esconder parte da pílula.

## Instalar

1. Baixe o `.apk` da [última versão](../../releases/latest) e abra.
2. Abra a Golden Live Island e toque em **Liberar** em cada item. Se o Android mostrar **Configuração restrita**, abra as informações do app, toque nos três pontos no alto e em **Permitir configurações restritas**.
3. No Samsung, abra **Saúde da ilha > Apps que nunca são suspensos** e adicione o app, para o celular não fechá-lo.

**Se o Play Protect bloquear a instalação:** em alguns países, como o Brasil, ele bloqueia todo app baixado pelo navegador que pede acessibilidade e leitura de notificações. A ilha precisa das duas. Dá para instalar pelo computador com `adb install`, ou ler o código e compilar você mesmo.

As versões novas aparecem dentro do app, em **Atualizações**. Nada é baixado sem o seu toque. O [Obtainium](https://github.com/ImranR98/Obtainium) também funciona.

## Para que serve cada permissão

| Permissão | Para quê |
|---|---|
| Acessibilidade | Único jeito de desenhar por cima da barra de status e da tela de bloqueio. Lê a posição dos ícones da barra e o nome do app aberto, não o conteúdo da tela |
| Leitura de notificações | Mensagens, música, chamadas, entregas e timers vêm das notificações |
| Internet e instalar apps | Só para o atualizador, em [`Novidades.kt`](app/src/main/java/com/khauan/ilha/Novidades.kt) |
| Dispositivos por perto | Nome e bateria do aparelho Bluetooth que conectou |
| Lista de apps instalados | Para você escolher o que cada app mostra |

Sem anúncios, sem conta e sem estatísticas. Detalhes na [política de privacidade](PRIVACIDADE.md).

## Compilar

Precisa do JDK 17 e do Android SDK 36.

```sh
./gradlew :app:testReleaseUnitTest :app:assembleRelease
```

Sem a chave oficial, o app sai assinado com a sua chave de testes e não instala por cima da versão oficial. O nome do app e o repositório das atualizações ficam nas primeiras linhas de [`app/build.gradle.kts`](app/build.gradle.kts). `simulador/` é um app de apoio que finge música, chamada e entrega para os testes.

## Licença e marcas

Código sob a [GPL-3.0](LICENSE).

Este é um projeto independente. Não é feito, patrocinado nem aprovado pela Samsung, Apple, Google ou qualquer outra marca. Samsung, Galaxy, Galaxy Watch, Galaxy Buds, AirPods, Beats, JBL e outros nomes são dos seus donos e aparecem só para dizer com o que o app funciona. Os modelos em 3D são ilustrações próprias.
