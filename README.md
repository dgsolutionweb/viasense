<p align="center">
  <img src="docs/icon.png" width="112" alt="Ícone do Scanner OBD">
</p>

<h1 align="center">Scanner OBD</h1>

<p align="center">
  Scanner OBD2 e central multimídia para o celular no carro. Android, em português, sem anúncios e de código aberto.
</p>

<p align="center">
  <img alt="Licença GPL-3.0" src="https://img.shields.io/badge/licen%C3%A7a-GPL--3.0-blue">
  <img alt="Android 6.0+" src="https://img.shields.io/badge/Android-6.0%2B-3ddc84">
  <img alt="Kotlin e Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff">
</p>

![Tela inicial](docs/screenshots/inicio.png)

> Os prints usam o **modo de demonstração**: os dados do carro são simulados.

## Telas

| Painel | Diagnóstico |
|---|---|
| ![Painel](docs/screenshots/painel.png) | ![Diagnóstico](docs/screenshots/diagnostico.png) |
| **Escolha de rota** | **Navegação** |
| ![Rotas](docs/screenshots/rotas.png) | ![Navegação](docs/screenshots/navegacao.png) |

![Estatísticas da viagem](docs/screenshots/viagem.png)

## O que faz

### Scanner do carro (adaptador ELM327)

- Conexão por Bluetooth clássico ou Bluetooth LE
- Velocidade, rotação, temperatura, bateria, carga e acelerador, com caixas que você escolhe
- Leitura e limpeza de códigos de falha, com explicação e *freeze frame*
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
- Atalhos para Waze e Google Maps
- Músicas e vídeos do celular, YouTube, YT Music e Spotify
- Telefone, comandos de voz, clima e gaveta de apps

## Estado do projeto

Em desenvolvimento. As telas foram testadas em emulador e em celular; a leitura com adaptador dentro de um carro **ainda não foi validada** nesta versão. Relatos são muito bem-vindos.

Limitações conhecidas:

- Sem trânsito, radares ou limites de velocidade.
- A navegação foi pensada para o app aberto na tela.
- A busca e as rotas usam servidores públicos gratuitos, com limite de uso e sem garantia.
- As rotas dependem dos dados do OpenStreetMap, que podem ter erros de mão das ruas. **Respeite sempre a sinalização.**

## Como compilar

Requisitos: JDK 21 e Android SDK (compileSdk 37).

```bash
git clone --recurse-submodules https://github.com/dgsolutionweb/scanner-obd.git
cd scanner-obd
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
| Mapa | [OpenFreeMap](https://openfreemap.org) | A área do mapa exibida |
| Busca de lugares | [Photon](https://photon.komoot.io) (e o geocoder do Android) | O texto digitado e a localização aproximada |
| Rotas | [OSRM](https://project-osrm.org) (servidor de demonstração) | Origem, paradas e destino |
| Clima | [Open-Meteo](https://open-meteo.com) | A localização |
| Comandos de voz | Reconhecimento de voz do Android | O áudio, conforme o serviço do aparelho |
| YouTube e Spotify | Os próprios sites | O que o site normalmente recebe |

## Segurança

Configure tudo com o carro parado. Não manuseie o celular dirigindo. Limpar códigos de falha apaga informações que o mecânico pode precisar.

## Créditos e licença

O Scanner OBD é um **fork do [AndrOBD](https://github.com/fr3ts0n/AndrOBD)**, de fr3ts0n e colaboradores, que fornece a base de comunicação OBD2. Modificações a partir de dezembro de 2026: interface nova em Jetpack Compose, modo multimídia, mapa e navegação, painel configurável, ícone e identidade próprios.

Distribuído sob a [GNU GPL v3.0](LICENSE).

Também usa [MapLibre Native](https://github.com/maplibre/maplibre-native), [AndroidX Media3](https://github.com/androidx/media), [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android) e [SpeedView](https://github.com/anastr/SpeedView). Dados de mapa © colaboradores do [OpenStreetMap](https://www.openstreetmap.org/copyright). Dados de clima por Open-Meteo (CC BY 4.0).

YouTube, Spotify, Waze e Google Maps são marcas de seus donos. Este projeto não tem vínculo com eles.

Para contribuir, leia o [CONTRIBUTING.md](CONTRIBUTING.md).
