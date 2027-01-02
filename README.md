<p align="center">
  <img src="docs/icon.png" width="112" alt="Ícone do Viasense">
</p>

<h1 align="center">Viasense</h1>

<p align="center">
  Painel, mapa e diagnóstico do seu carro no celular ou tablet: scanner OBD2 e central multimídia. Android, em português, sem anúncios e de código aberto.
</p>

<p align="center">
  <img alt="Licença GPL-3.0" src="https://img.shields.io/badge/licen%C3%A7a-GPL--3.0-blue">
  <img alt="Android 6.0+" src="https://img.shields.io/badge/Android-6.0%2B-3ddc84">
  <img alt="Kotlin e Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff">
</p>

![Tela inicial](docs/screenshots/inicio.png)

> Os prints usam dados de exemplo: carro, mensagens e viagens são simulados.

## Novidades da versão 3.0.2 beta 8

**Os códigos de falha ficaram mais bem explicados.** Escolha a marca do carro nas configurações, ou na própria falha, e o app mostra o que o código quer dizer para ela.

- 1.325 códigos próprios em português: Volkswagen, Chevrolet, Ford, Honda, Toyota e Nissan
- Muito mais códigos padrão com explicação, válidos para qualquer marca, inclusive Fiat, Jeep, Hyundai e Renault
- Botão **Pesquisar código**, que busca o código e a marca no Google
- Corrigidos títulos que trocavam o comando de válvulas pelo virabrequim

O significado de um código próprio pode mudar conforme o modelo e o ano: confirme com o mecânico antes de trocar peças.

## Novidades da versão 3.0.2 beta 7

**O Viasense agora se adapta a tablets.** Em pé, o mapa fica em cima, a música e os atalhos embaixo e o menu no rodapé. Deitado, textos, botões e velocímetro ficam maiores.

| Início | Escolha de rota | Painel |
|---|---|---|
| ![Início no tablet em pé](docs/screenshots/tablet-inicio.png) | ![Rotas no tablet em pé](docs/screenshots/tablet-rotas.png) | ![Painel no tablet em pé](docs/screenshots/tablet-painel.png) |

![Tablet deitado, com velocidade, mapa e música lado a lado](docs/screenshots/tablet-deitado.png)

- Botão **O que mudou** no app e no site, para ler as novidades antes de atualizar
- Tablets que não fazem ligação não mostram o botão de telefone
- Corrigido o erro que podia fechar o app no Android 6

As mudanças de todas as versões estão em [Releases](https://github.com/dgsolutionweb/viasense/releases).

## Telas no celular

Todas as telas têm modo claro e escuro.

![Tela inicial](docs/screenshots/inicio.png)

| Painel | Diagnóstico |
|---|---|
| ![Painel](docs/screenshots/painel.png) | ![Diagnóstico](docs/screenshots/diagnostico.png) |
| **Escolha de rota** | **Navegação** |
| ![Rotas](docs/screenshots/rotas.png) | ![Navegação](docs/screenshots/navegacao.png) |
| **Modo claro** | **Mensagem recebida** |
| ![Painel no modo claro](docs/screenshots/painel-claro.png) | ![Mensagem](docs/screenshots/mensagem.png) |

![Estatísticas da viagem](docs/screenshots/viagem.png)

## O que faz

### Scanner do carro (adaptador ELM327)

- Conexão por Bluetooth clássico ou Bluetooth LE, automática ao abrir o app
- Velocidade, rotação, temperatura, bateria, carga e acelerador, com caixas que você escolhe
- Leitura e limpeza de códigos de falha, com explicação, significado por marca e *freeze frame*
- Monitores de prontidão
- Alertas de temperatura, bateria e outros limites
- Consumo, autonomia, estatísticas de viagem e teste de desempenho
- Modo HUD para refletir no para-brisa
- Exportação em CSV e PDF
- Tela clássica do AndrOBD, para os recursos avançados

### Multimídia (funciona sem adaptador)

- Mapa em tela cheia, busca de endereços e lugares próximos
- Rotas alternativas, paradas, Casa e Trabalho
- Navegação curva a curva com voz e recálculo ao sair do caminho
- Limite de velocidade da via, onde o OpenStreetMap tem essa informação
- Mapa sem internet: salva 20 km em volta de você (até 50 MB)
- Onde estacionei: guarda o local quando o adaptador desconecta com o app aberto
- Atalhos para Waze e Google Maps
- Músicas e vídeos do celular, YouTube, YT Music e Spotify
- Telefone, comandos de voz, clima e gaveta de apps

### Mensagens por voz

- Mostra as mensagens que chegam no WhatsApp, Telegram, SMS, Messenger e Signal, e lê em voz alta
- Você responde falando: o app transcreve, lê de volta e só envia depois da sua confirmação
- Leitura automática ao chegar, opcional e desligada de fábrica

O app usa as notificações do celular e o botão de responder delas, por isso precisa do acesso às notificações. A resposta segue como **texto**, não como áudio, e os áudios recebidos só tocam no app de mensagens.

### Aparência

- Modo claro, escuro ou automático
- Ícone e cor da sua posição no mapa
- Layout próprio para tablet em pé e deitado, e para tela dividida

## Estado do projeto

Em desenvolvimento. As telas foram testadas em emulador e em celular (as de tablet, só em emulador); a leitura com adaptador já foi testada em um carro real (VW Up TSI), onde o código de falha ajudou a achar uma bobina com defeito, mas **ainda foi testada em poucos carros**. Relatos são muito bem-vindos.

Limitações conhecidas:

- Sem trânsito nem radares.
- Fiat, Jeep, Hyundai e Renault ainda não têm lista de códigos próprios. Parte dos códigos padrão, a maioria de carroceria, chassi e rede, ainda aparece com título em inglês.
- O limite de velocidade só aparece nas vias cadastradas no OpenStreetMap e pode estar errado: vale a placa da rua.
- Sem internet, só o mapa salvo funciona; a busca e novas rotas precisam de conexão.
- A navegação e as mensagens foram pensadas para o app aberto na tela.
- Conversas silenciadas ou com notificações desligadas não aparecem.
- A busca e as rotas usam servidores públicos gratuitos, com limite de uso e sem garantia.
- As rotas dependem dos dados do OpenStreetMap, que podem ter erros de mão das ruas. **Respeite sempre a sinalização.**

## Como compilar

Requisitos: JDK 21 e Android SDK (compileSdk 37).

```bash
git clone --recurse-submodules https://github.com/dgsolutionweb/viasense.git
cd viasense
./gradlew :androbd:assembleDebug
```

O APK sai em `androbd/build/outputs/apk/debug/`. Para testar sem carro, abra as configurações e escolha **Modo Demo**.

Testes:

```bash
./gradlew :library:test :androbd:testDebugUnitTest
```

## Privacidade

O app não tem anúncios nem coleta de estatísticas. Algumas funções enviam dados a serviços externos:

| Função | Serviço | O que é enviado |
|---|---|---|
| Mapa | [OpenFreeMap](https://openfreemap.org) | A área do mapa exibida ou salva |
| Limite de velocidade | [Overpass](https://overpass-api.de), do OpenStreetMap | O quadrado de cerca de 2 km onde você está |
| Busca de lugares | [Photon](https://photon.komoot.io) (e o geocoder do Android) | O texto digitado e a localização aproximada |
| Rotas | [OSRM](https://project-osrm.org) (servidor de demonstração) | Origem, paradas e destino |
| Clima | [Open-Meteo](https://open-meteo.com) | A localização |
| Comandos de voz e respostas faladas | Reconhecimento de voz do Google, ou o padrão do aparelho | O áudio do que você fala, conforme o serviço |
| Resposta de mensagens | O próprio app de mensagens | O texto que você confirmou |
| YouTube e Spotify | Os próprios sites | O que o site normalmente recebe |
| Pesquisar código de falha | Google, no navegador | O código e a marca do carro, só quando você toca no botão |
| Atualização do app | GitHub | Só o pedido da versão mais nova e da lista de mudanças |

As mensagens recebidas ficam só na memória do app: não são gravadas em arquivo nem enviadas a servidores nossos. A leitura em voz alta usa o sintetizador de voz do aparelho.

## Segurança

Configure tudo com o carro parado. Não manuseie o celular dirigindo. Limpar códigos de falha apaga informações que o mecânico pode precisar.

## Créditos e licença

O Viasense é um **fork do [AndrOBD](https://github.com/fr3ts0n/AndrOBD)**, de fr3ts0n e colaboradores, que fornece a base de comunicação OBD2. Modificações a partir de dezembro de 2026: interface nova em Jetpack Compose, modo multimídia, mapa e navegação, painel configurável, resposta de mensagens por voz, nome, ícone e identidade próprios. Até dezembro de 2026 o app se chamava Scanner OBD.

Distribuído sob a [GNU GPL v3.0](LICENSE).

Também usa [MapLibre Native](https://github.com/maplibre/maplibre-native), [AndroidX Media3](https://github.com/androidx/media), [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android) e [SpeedView](https://github.com/anastr/SpeedView). Os códigos próprios de cada marca foram traduzidos e adaptados do [dtc-database](https://github.com/Wal33D/dtc-database) ([licença MIT](androbd/src/main/resources/viasense/maker_codes_LICENSE.txt)). Dados de mapa © colaboradores do [OpenStreetMap](https://www.openstreetmap.org/copyright). Dados de clima por Open-Meteo (CC BY 4.0).

WhatsApp, Telegram, Messenger, Signal, YouTube, Spotify, Waze, Google Maps e as marcas de carro citadas são marcas de seus donos. Este projeto não tem vínculo com eles.

Para contribuir, leia o [CONTRIBUTING.md](CONTRIBUTING.md).
