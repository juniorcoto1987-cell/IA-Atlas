# IA Atlas

Aplicativo Android independente para criação de vídeos documentais verticais.

## Recursos da versão 0.2.0

- Campo de assunto e seletor de duração de 1 a 3 minutos.
- Escolha de legenda amarela ou branca.
- Roteiro específico de demonstração para Estação Espacial Internacional e Starlink; outros assuntos usam roteiro introdutório genérico.
- Narração pt-BR pelo mecanismo de Texto para fala instalado no Android. O app seleciona uma voz pt-BR de melhor qualidade disponível e usa velocidade próxima à natural. A qualidade e naturalidade dependem da voz instalada no aparelho; TTS local não garante voz humana.
- Exportação vertical MP4 em 480 × 854 a 15 fps.
- O exportador converte o WAV para AAC, renderiza as cenas, desenha legendas por trechos e junta áudio e vídeo em um único MP4.
- Cena ilustrada específica para estação espacial, satélites/Starlink e foguete genérico.
- APK de depuração publicado como artefato do GitHub Actions.

## Limitações conhecidas

- As legendas são distribuídas por frases ao longo da duração do áudio; ainda não são temporizadas palavra por palavra usando alinhamento fonético.
- As imagens são ilustrações vetoriais simples, não cenas realistas nem vídeo generativo.
- A voz utilizada é a que o Android disponibiliza. Para voz realmente natural, instale uma voz pt-BR de alta qualidade nas configurações de Texto para fala do Android; o aplicativo não baixa nem compra uma voz.
- Os roteiros de demonstração são locais e limitados; não há pesquisa automática na internet, citações, música, capa ou publicação no YouTube.
- O funcionamento do MP4 com áudio precisa de teste no aparelho físico, pois codificadores de mídia variam entre fabricantes.

## Compilar

O workflow **Android APK** executa `gradle --no-daemon :app:assembleDebug` em cada envio para a branch `main`. O APK aparece como artefato `IA-Atlas-debug` na execução do GitHub Actions.

Abra o projeto no Android Studio com JDK 17, Android Gradle Plugin 8.7.3 e SDK Android 35.

## Diretrizes

- Manter este projeto separado do Atlas-mobile1, que é o projeto de arbitragem.
- Priorizar processamento local e ferramentas gratuitas.
- Não prometer geração ilimitada nem clonagem de voz.
