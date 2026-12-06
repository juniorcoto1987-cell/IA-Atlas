# IA Atlas

Aplicativo Android independente para criação de vídeos documentais curtos.

## O que já está no projeto

- Estrutura Gradle de um aplicativo Android.
- Tela inicial com campo para assunto.
- Escolha de duração: 1, 2 ou 3 minutos.
- Escolha da cor da legenda: amarela ou branca, posicionada na parte inferior da prévia.
- Prévia vetorial animada em quatro etapas: pista/decolagem, subida entre nuvens, viagem espacial e novos horizontes.
- Roteiro-base automático para Starlink/SpaceX e modelo introdutório para outros temas.
- Narração do roteiro pela síntese de voz Android em pt-BR, com tom mais grave.
- Prévia animada que troca o avião por um satélite quando o assunto contém Starlink, satélite ou SpaceX.

## O que ainda falta

- Roteiros pesquisados e aprofundados automaticamente para qualquer tema.
- Cenas variadas e realistas conforme o assunto.
- Sincronização real das legendas com a narração.
- Trilha sonora e controle de volume.
- Capa, título e hashtags automáticos.
- Renderização e exportação do vídeo final em MP4.
- Compilação e teste em aparelho Android.

## Como abrir

Abra a pasta do projeto no Android Studio e aguarde a sincronização do Gradle. O projeto usa Android Gradle Plugin 8.7.3, compileSdk 35 e minSdk 23.

## Diretrizes

- Priorizar processamento local no Android.
- Usar animações vetoriais leves e síntese de voz do Android quando possível.
- Não depender de serviços pagos nem prometer geração ilimitada gratuita.
- Manter este projeto separado do Atlas-mobile1, que é o projeto de arbitragem.
