# IA Atlas

Aplicativo Android independente para criação de vídeos verticais curtos.

## Implementado no projeto

- Tela inicial com assunto, duração de 1, 2 ou 3 minutos e cor de legenda.
- Prévia vetorial animada; para Starlink/satélite/SpaceX, mostra um satélite.
- Roteiro-base para Starlink/SpaceX e texto introdutório genérico para outros assuntos.
- Narração de teste usando a síntese de voz pt-BR instalada no Android, com tom ajustado para mais grave.
- Exportador MP4 vertical (480 × 854, 15 fps), com animação gráfica simples, título e identificação IA Atlas.
- Botão no aplicativo para iniciar a exportação e informar onde o arquivo foi salvo.
- Fluxo de GitHub Actions para compilar o APK de depuração e disponibilizá-lo como artefato da execução.

## Limitações que ainda precisam ser concluídas

- O MP4 exportado nesta versão é uma animação gráfica genérica e **ainda não inclui a narração**.
- As legendas ainda não acompanham a fala palavra por palavra.
- Não há pesquisa automática de fontes nem roteiros factuais aprofundados para qualquer tema.
- Não há cenas realistas específicas para cada assunto, música, capa automática, título/hashtags ou publicação no YouTube.
- A compilação automática precisa terminar com sucesso e o APK precisa ser instalado e testado em um aparelho real.

## Compilar

O workflow **Android APK** executa `gradle :app:assembleDebug` em cada envio para a branch `main` e em execução manual. Quando a execução terminar, o APK estará no artefato `IA-Atlas-debug` da aba Actions do GitHub.

Também é possível abrir o projeto no Android Studio com Android Gradle Plugin 8.7.3, JDK 17 e SDK Android 35.

## Diretrizes

- Manter este projeto separado do Atlas-mobile1, que é o projeto de arbitragem.
- Priorizar processamento local e ferramentas gratuitas.
- Não prometer clonagem de voz, pesquisa ou geração ilimitada sem que essas funções estejam implementadas.
