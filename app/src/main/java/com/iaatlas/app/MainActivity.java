package com.iaatlas.app;

import android.app.Activity;
import android.content.ContentValues;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Build;
import java.io.OutputStream;
import android.os.Bundle;
import android.graphics.Color;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.os.Environment;
import java.io.File;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.Locale;

public class MainActivity extends Activity {
    private EditText topic;
    private TextView scriptPreview;
    private String generatedScript = "";
    private Spinner duration;
    private RadioGroup captionColor;
    private TextView status;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private PreviewView preview;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10, 15, 35));
        getWindow().setNavigationBarColor(Color.rgb(10, 15, 35));
        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                Locale ptBr = new Locale("pt", "BR");
                int lang = tts.setLanguage(ptBr);
                ttsReady = lang != TextToSpeech.LANG_MISSING_DATA &&
                           lang != TextToSpeech.LANG_NOT_SUPPORTED;
                if (ttsReady) {
                    // Não force pitch grave: isso costuma deixar a voz artificial.
                    // Escolha a melhor voz brasileira instalada; vozes de rede podem soar mais naturais.
                    android.speech.tts.Voice bestVoice = null;
                    int bestScore = Integer.MIN_VALUE;
                    if (android.os.Build.VERSION.SDK_INT >= 21 && tts.getVoices() != null) {
                        for (android.speech.tts.Voice candidate : tts.getVoices()) {
                            Locale voiceLocale = candidate.getLocale();
                            if (voiceLocale == null || !"pt".equalsIgnoreCase(voiceLocale.getLanguage()))
                                continue;
                            String country = voiceLocale.getCountry();
                            if (!"BR".equalsIgnoreCase(country) && !country.isEmpty()) continue;
                            int score = candidate.getQuality() * 100;
                            if ("BR".equalsIgnoreCase(country)) score += 10000;
                            // Prioriza vozes neurais/de rede, geralmente mais naturais que a voz local básica.
                            if (candidate.isNetworkConnectionRequired()) score += 50000;
                            if (score > bestScore) {
                                bestScore = score;
                                bestVoice = candidate;
                            }
                        }
                    }
                    if (bestVoice != null) tts.setVoice(bestVoice);
                    tts.setPitch(0.96f);
                    tts.setSpeechRate(0.93f);
                }
            }
        });
        buildScreen();
        if (getIntent().getBooleanExtra("ia_atlas_ci_video_test", false)) {
            new android.os.Handler(getMainLooper()).postDelayed(this::runExportPipelineTest, 1200);
        }
    }

    // Gera uma narração WAV curta e determinística para validar o exportador real
    // em um emulador de CI, sem depender de pacotes de voz instalados no emulador.
    private void runExportPipelineTest() {
        final String tag = "IAAtlasVideoTest";
        try {
            String subject = "Teste de geração de vídeo IA Atlas";
            String narration = "Este é um teste real do exportador do IA Atlas. O vídeo deve conter imagem, áudio e legenda sincronizada.";
            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "IAAtlas");
            if (!dir.exists() && !dir.mkdirs()) throw new java.io.IOException("Não foi possível criar a pasta de teste.");
            File wav = new File(dir, "teste_pipeline.wav");
            writeTestWav(wav, 4);
            writePipelineTestResult("RUNNING\\nWAV=" + wav.getAbsolutePath());
            android.util.Log.i(tag, "Iniciando exportação de vídeo com áudio. WAV=" + wav.getAbsolutePath());
            status.setText("Teste automático: renderizando MP4 com áudio e legendas...");
            VideoExporter.export(this, subject, narration, wav, 4, Color.YELLOW, (file, error) -> {
                if (error != null || file == null) {
                    String message = "Falha na exportação: " + (error == null ? "arquivo não retornado" : error.toString());
                    status.setText("TESTE FALHOU: " + message);
                    android.util.Log.e(tag, message, error);
                    writePipelineTestResult("FAIL\\n" + message);
                } else {
                    String message = "MP4 criado: " + file.getAbsolutePath() + " (" + file.length() + " bytes)";
                    status.setText("TESTE CONCLUÍDO: " + file.getAbsolutePath());
                    android.util.Log.i(tag, message);
                    writePipelineTestResult("SUCCESS\\n" + message);
                }
            });
        } catch (Exception e) {
            status.setText("TESTE FALHOU: " + e.getMessage());
            android.util.Log.e(tag, "Falha ao iniciar o teste de exportação.", e);
            writePipelineTestResult("FAIL\\n" + e.toString());
        }
    }

    private void writePipelineTestResult(String result) {
        try {
            File base = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
            if (base == null) throw new java.io.IOException("Pasta externa de vídeos indisponível.");
            File dir = new File(base, "IAAtlas");
            if (!dir.exists() && !dir.mkdirs()) throw new java.io.IOException("Não foi possível criar a pasta de resultado.");
            File marker = new File(dir, "ia_atlas_video_test_result.txt");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(marker, false)) {
                out.write(result.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.flush();
                out.getFD().sync();
            }
        } catch (Exception e) {
            android.util.Log.e("IAAtlasVideoTest", "Não foi possível gravar o resultado do teste.", e);
        }
    }

    private void writeTestWav(File file, int seconds) throws java.io.IOException {
        final int rate = 22050;
        final int samples = rate * seconds;
        final int dataBytes = samples * 2;
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(file)))) {
            out.writeBytes("RIFF"); writeLe32(out, 36 + dataBytes); out.writeBytes("WAVE");
            out.writeBytes("fmt "); writeLe32(out, 16); writeLe16(out, 1); writeLe16(out, 1);
            writeLe32(out, rate); writeLe32(out, rate * 2); writeLe16(out, 2); writeLe16(out, 16);
            out.writeBytes("data"); writeLe32(out, dataBytes);
            for (int i = 0; i < samples; i++) {
                double envelope = Math.min(1.0, Math.min(i / 500.0, (samples - i) / 500.0));
                short value = (short)(Math.sin(2.0 * Math.PI * 440.0 * i / rate) * 4500 * envelope);
                writeLe16(out, value);
            }
        }
    }
    private void writeLe16(java.io.DataOutputStream out, int value) throws java.io.IOException {
        out.writeByte(value & 255); out.writeByte((value >> 8) & 255);
    }
    private void writeLe32(java.io.DataOutputStream out, int value) throws java.io.IOException {
        writeLe16(out, value & 65535); writeLe16(out, (value >>> 16) & 65535);
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(18));
        root.setBackgroundColor(Color.rgb(10, 15, 35));

        TextView brand = new TextView(this);
        brand.setText("IA ATLAS");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(26);
        brand.setGravity(Gravity.CENTER);
        brand.setTypeface(null, 1);
        root.addView(brand, new LinearLayout.LayoutParams(-1, dp(48)));

        TextView subtitle = new TextView(this);
        subtitle.setText("Seu documentário começa com uma ideia");
        subtitle.setTextColor(Color.LTGRAY);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle);

        preview = new PreviewView(this);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, dp(230));
        previewParams.setMargins(0, dp(18), 0, dp(18));
        root.addView(preview, previewParams);

        TextView topicLabel = label("ASSUNTO DO VÍDEO");
        root.addView(topicLabel);
        topic = new EditText(this);
        topic.setSingleLine(true);
        topic.setTextColor(Color.WHITE);
        topic.setHintTextColor(Color.GRAY);
        topic.setHint("Ex.: Como surgiu o universo?");
        topic.setPadding(dp(12), 0, dp(12), 0);
        topic.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.CYAN));
        root.addView(topic, new LinearLayout.LayoutParams(-1, dp(50)));
        Button scriptButton = new Button(this);
        scriptButton.setText("GERAR ROTEIRO");
        root.addView(scriptButton, new LinearLayout.LayoutParams(-1, dp(50)));
        scriptButton.setText("PESQUISAR E CRIAR ROTEIRO");
        scriptButton.setOnClickListener(v -> researchAndGenerate());
        Button researchButton = new Button(this);
        researchButton.setText("PESQUISAR NA INTERNET E MONTAR ROTEIRO");
        root.addView(researchButton, new LinearLayout.LayoutParams(-1, dp(50)));
        researchButton.setOnClickListener(v -> researchAndGenerate());
        scriptPreview = new TextView(this);
        scriptPreview.setTextColor(Color.WHITE);
        scriptPreview.setTextSize(14);
        scriptPreview.setPadding(dp(12), dp(10), dp(12), dp(10));
        scriptPreview.setBackgroundColor(Color.rgb(20, 30, 55));
        scriptPreview.setText("O roteiro aparecerá aqui.");
        root.addView(scriptPreview, new LinearLayout.LayoutParams(-1, -2));

        root.addView(label("DURAÇÃO"));
        duration = new Spinner(this);
        String[] durations = {"1 minuto", "2 minutos", "3 minutos"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_dropdown_item, durations);
        duration.setAdapter(adapter);
        root.addView(duration, new LinearLayout.LayoutParams(-1, dp(48)));

        root.addView(label("COR DA LEGENDA (NA PARTE INFERIOR)"));
        captionColor = new RadioGroup(this);
        captionColor.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton yellow = new RadioButton(this);
        yellow.setText("Amarela");
        yellow.setTextColor(Color.WHITE);
        yellow.setId(View.generateViewId());
        RadioButton white = new RadioButton(this);
        white.setText("Branca");
        white.setTextColor(Color.WHITE);
        white.setId(View.generateViewId());
        captionColor.addView(yellow);
        captionColor.addView(white);
        yellow.setChecked(true);
        root.addView(captionColor);

        Button previewButton = new Button(this);
        previewButton.setText("CRIAR PRÉVIA ANIMADA");
        root.addView(previewButton, new LinearLayout.LayoutParams(-1, dp(52)));
        previewButton.setOnClickListener(v -> createPreview());

        Button voiceButton = new Button(this);
        voiceButton.setText("TESTAR VOZ NATURAL EM PORTUGUÊS");
        root.addView(voiceButton, new LinearLayout.LayoutParams(-1, dp(50)));
        voiceButton.setOnClickListener(v -> speakSample());

        Button exportButton = new Button(this);
        exportButton.setText("EXPORTAR VÍDEO MP4");
        root.addView(exportButton, new LinearLayout.LayoutParams(-1, dp(54)));
        exportButton.setOnClickListener(v -> exportVideo());

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        status.setText("IA Atlas • imagens reais por assunto • narração pt-BR");
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(10), 0, 0);
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    private TextView label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(Color.rgb(130, 210, 255));
        view.setTextSize(12);
        view.setPadding(0, dp(12), 0, dp(4));
        return view;
    }

    private void createPreview() {
        String subject = topic.getText().toString().trim();
        if (subject.isEmpty()) {
            topic.setError("Digite o assunto do vídeo");
            return;
        }
        int minutes = duration.getSelectedItemPosition() + 1;
        boolean yellow = captionColor.getCheckedRadioButtonId() ==
            ((RadioButton) captionColor.getChildAt(0)).getId();
        preview.setCaptionStyle(yellow ? Color.YELLOW : Color.WHITE);
        preview.setSubject(subject);
        status.setText("Prévia animada iniciada • " + minutes +
            " minuto(s) • legenda " + (yellow ? "amarela" : "branca"));
    }

    private void speakSample() {
        String subject = topic.getText().toString().trim();
        if (generatedScript.isEmpty()) generateScript();
        String narration = generatedScript.isEmpty() ? "Bem-vindo ao IA Atlas. Vamos criar um documentário." : generatedScript;
        if (!ttsReady) {
            status.setText("A voz em português não está disponível neste aparelho.");
            return;
        }
        tts.speak(narration, TextToSpeech.QUEUE_FLUSH, null, "ia_atlas_sample");
        status.setText("Reproduzindo voz pt-BR selecionada.");
    }


        private void exportVideo() {
        String subject = topic.getText().toString().trim();
        if (subject.isEmpty()) { topic.setError("Digite o assunto do vídeo"); return; }
        if (generatedScript.isEmpty()) generateScript();
        if (!ttsReady) {
            status.setText("A voz em português não está disponível. Instale uma voz pt-BR de alta qualidade nas configurações de Texto para voz.");
            return;
        }
        int minutes = duration.getSelectedItemPosition() + 1;
        boolean yellow = captionColor.getCheckedRadioButtonId() ==
            ((RadioButton) captionColor.getChildAt(0)).getId();
        int color = yellow ? Color.YELLOW : Color.WHITE;
        File audioDir = new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "IAAtlas");
        if (!audioDir.exists() && !audioDir.mkdirs()) {
            status.setText("Não foi possível criar a pasta de áudio.");
            return;
        }
        File narrationFile = new File(audioDir, "narracao_" + System.currentTimeMillis() + ".wav");
        status.setText("Gerando narração em português e preparando o vídeo...");
        String utteranceId = "ia_atlas_export_" + System.currentTimeMillis();
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) {
                if (!utteranceId.equals(id)) return;
                runOnUiThread(() -> {
                    status.setText("Buscando imagens reais do assunto e montando as cenas...");
                    VideoExporter.export(MainActivity.this, subject, generatedScript, narrationFile,
                        minutes * 60, color, (file, error) -> {
                            if (error != null || file == null) {
                                status.setText("Falha ao montar o MP4 com áudio: " +
                                    (error == null ? "erro desconhecido" : error.getMessage()) +
                                    "\nNarração WAV: " + narrationFile.getAbsolutePath());
                                Toast.makeText(MainActivity.this, "Falha na exportação. Confira a mensagem na tela.",
                                    Toast.LENGTH_LONG).show();
                                return;
                            }
                            status.setText("Vídeo criado. Copiando para Downloads...");
                            new Thread(() -> {
                                try {
                                    String saved = copyVideoToDownloads(file);
                                    runOnUiThread(() -> {
                                        status.setText("VÍDEO SALVO EM DOWNLOADS:\n" + saved);
                                        Toast.makeText(MainActivity.this,
                                            "Vídeo salvo na pasta Downloads/IA Atlas!",
                                            Toast.LENGTH_LONG).show();
                                    });
                                } catch (Exception copyError) {
                                    runOnUiThread(() -> {
                                        status.setText("MP4 criado, mas não foi possível copiar para Downloads: " +
                                            copyError.getMessage() + "\nArquivo original: " + file.getAbsolutePath());
                                        Toast.makeText(MainActivity.this,
                                            "Vídeo criado; cópia para Downloads falhou.",
                                            Toast.LENGTH_LONG).show();
                                    });
                                }
                            }, "ia-atlas-save-downloads").start();
                        });
                });
            }
            @Override public void onError(String id) {
                if (utteranceId.equals(id)) runOnUiThread(() ->
                    status.setText("Não foi possível gerar o arquivo de narração."));
            }
        });
        int result = tts.synthesizeToFile(generatedScript, null, narrationFile, utteranceId);
        if (result != TextToSpeech.SUCCESS) status.setText("Falha ao iniciar a síntese da narração.");
    }

    // Copia o MP4 para uma pasta pública visível no gerenciador de arquivos.
    private String copyVideoToDownloads(File source) throws java.io.IOException {
        String displayName = "IA_Atlas_" + System.currentTimeMillis() + ".mp4";
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/IA Atlas");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new java.io.IOException("O Android não criou o arquivo em Downloads.");
            boolean completed = false;
            try (OutputStream out = getContentResolver().openOutputStream(uri);
                 java.io.InputStream in = new java.io.FileInputStream(source)) {
                if (out == null) throw new java.io.IOException("Não foi possível abrir o destino em Downloads.");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);
                completed = true;
                return "Downloads/IA Atlas/" + displayName;
            } finally {
                if (!completed) getContentResolver().delete(uri, null, null);
            }
        } else {
            File folder = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), "IA Atlas");
            if (!folder.exists() && !folder.mkdirs())
                throw new java.io.IOException("Não foi possível criar Downloads/IA Atlas.");
            File destination = new File(folder, displayName);
            try (java.io.InputStream in = new java.io.FileInputStream(source);
                 OutputStream out = new java.io.FileOutputStream(destination)) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
            }
            android.media.MediaScannerConnection.scanFile(this,
                new String[]{destination.getAbsolutePath()}, new String[]{"video/mp4"}, null);
            return destination.getAbsolutePath();
        }
    }

    private void researchAndGenerate() {
        String subject = topic.getText().toString().trim();
        if (subject.isEmpty()) { topic.setError("Digite o assunto do vídeo"); return; }
        status.setText("Pesquisando fontes abertas na Wikipédia em português...");
        researchButtonEnabled(false);
        new Thread(() -> {
            try {
                ResearchService.Result result = ResearchService.search(subject);
                runOnUiThread(() -> {
                    researchButtonEnabled(true);
                    generatedScript = ResearchService.toNarration(result);
                    scriptPreview.setText("PESQUISA: " + result.title + "\\nFonte: " + result.source + "\\n\\n" + generatedScript);
                    status.setText("Pesquisa concluída. Roteiro baseado no conteúdo encontrado; revise antes de exportar.");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    researchButtonEnabled(true);
                    status.setText("Não foi possível pesquisar agora: " + e.getMessage() +
                        ". Você ainda pode usar GERAR ROTEIRO para criar um roteiro local.");
                });
            }
        }, "ia-atlas-research").start();
    }

    private void researchButtonEnabled(boolean enabled) {
        // Evita cliques repetidos enquanto a consulta de rede está em andamento.
        View root = findViewById(android.R.id.content);
        if (root instanceof ViewGroup) setButtonsEnabled((ViewGroup) root, enabled);
    }

    private void setButtonsEnabled(ViewGroup group, boolean enabled) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof Button && ((Button) child).getText().toString().contains("PESQUISAR"))
                child.setEnabled(enabled);
            if (child instanceof ViewGroup) setButtonsEnabled((ViewGroup) child, enabled);
        }
    }

    private void generateScript() {
        String subject = topic.getText().toString().trim();
        if (subject.isEmpty()) { topic.setError("Digite o assunto do vídeo"); return; }
        String key = subject.toLowerCase(Locale.ROOT);
        if (key.contains("estação espacial") || key.contains("estacao espacial") || key.contains("iss")) {
            generatedScript = "Você já se perguntou como uma estação espacial tão grande consegue chegar ao espaço? A Estação Espacial Internacional não foi lançada inteira de uma só vez. Ela foi construída aos poucos, com módulos e equipamentos enviados separadamente por foguetes. Cada peça é colocada em órbita e, depois, se aproxima da estação para se acoplar com ajuda de sistemas automáticos e equipes treinadas. Astronautas também realizam caminhadas espaciais para instalar e conectar componentes do lado de fora. Lá em cima, a estação viaja ao redor da Terra a cerca de vinte e oito mil quilômetros por hora, dando várias voltas no planeta por dia. Seus painéis solares captam energia do Sol, enquanto sistemas especiais mantêm o ar, a água e a temperatura em condições adequadas para a tripulação. Assim, a estação funciona como um laboratório em órbita, onde cientistas fazem experiências que seriam muito difíceis na Terra. É uma construção internacional montada peça por peça no espaço.";
        } else if (key.contains("starlink") || key.contains("satélite") || key.contains("satelite") || key.contains("spacex")) {
            generatedScript = "Você já imaginou ter internet em praticamente qualquer lugar do planeta? Essa é a proposta da Starlink, serviço de internet via satélites desenvolvido pela SpaceX. Diferente dos sistemas tradicionais, ela utiliza uma grande rede de satélites em órbita baixa da Terra. Como ficam mais próximos do planeta, o sinal pode ter menor atraso. Uma antena especial se comunica com os satélites que passam pelo céu, que encaminham os dados para estações em solo e, em alguns casos, usam enlaces a laser entre si. A rede pode ajudar comunidades rurais, embarcações e regiões onde instalar cabos é difícil. Mas há desafios: é preciso ter uma visão relativamente livre do céu, e o desempenho varia conforme a capacidade disponível em cada região. A grande quantidade de satélites também exige coordenação para reduzir riscos de colisões e impactos na observação astronômica. A Starlink mostra como a tecnologia espacial está mudando a conectividade, e essa transformação ainda está em andamento.";
        } else {
            generatedScript = "Hoje vamos entender " + subject + ". Para começar, precisamos conhecer a ideia principal e por que esse assunto é importante. Pesquisas, descobertas e novas tecnologias ajudam a transformar a maneira como entendemos esse tema. Um dos pontos mais interessantes é como diferentes fatores se conectam e afetam nosso cotidiano. Também existem desafios, limitações e perguntas que continuam sendo estudadas. Conhecer esses detalhes ajuda a separar fatos de suposições e a compreender melhor o mundo. Esse foi um resumo de " + subject + ". Continue acompanhando o IA Atlas para descobrir mais.";
        }
        scriptPreview.setText(generatedScript);
        status.setText("Roteiro criado. Você já pode testar a narração.");
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
