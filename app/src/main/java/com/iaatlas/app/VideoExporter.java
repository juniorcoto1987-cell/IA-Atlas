package com.iaatlas.app;

import android.content.Context;
import android.graphics.*;
import android.media.*;
import android.os.Environment;
import java.io.*;
import java.nio.ByteBuffer;

public final class VideoExporter {
    public interface Callback { void done(File file, Exception error); }
    private static final int W = 480, H = 854, FPS = 15;
    private VideoExporter() {}

    public static void export(Context context, String title, String narration, File wav,
                              int requestedSeconds, int captionColor, Callback callback) {
        new Thread(() -> {
            File finalFile = null, silentVideo = null, aacFile = null;
            Exception failure = null;
            try {
                Wav wavInfo = inspectWav(wav);
                int seconds = Math.max(1, requestedSeconds);
                long audioUs = wavInfo.durationUs;
                // Keep the requested duration, but never cut off the narration.
                seconds = Math.max(seconds, (int)Math.ceil(audioUs / 1000000.0));
                File dir = new File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "IAAtlas");
                if (!dir.exists() && !dir.mkdirs()) throw new IOException("Não foi possível criar a pasta de vídeos.");
                String id = Long.toString(System.currentTimeMillis());
                silentVideo = new File(dir, "video_" + id + ".mp4");
                aacFile = new File(dir, "audio_" + id + ".mp4");
                finalFile = new File(dir, "IA_Atlas_" + id + ".mp4");

                encodeAudio(wav, wavInfo, aacFile);
                java.util.List<Bitmap> topicImages = ImageBankService.downloadTopicImages(title, 8);
                renderVideo(title, narration, seconds, audioUs, captionColor, silentVideo, topicImages);
                for (Bitmap image : topicImages) if (image != null && !image.isRecycled()) image.recycle();
                muxTracks(silentVideo, aacFile, finalFile);
                if (!finalFile.isFile() || finalFile.length() < 2048)
                    throw new IOException("O MP4 final ficou incompleto.");
            } catch (Exception e) {
                failure = e;
                if (finalFile != null && finalFile.exists()) finalFile.delete();
                finalFile = null;
            } finally {
                if (silentVideo != null) silentVideo.delete();
                if (aacFile != null) aacFile.delete();
                File completed = finalFile;
                Exception error = failure;
                new android.os.Handler(context.getMainLooper()).post(() -> callback.done(completed, error));
            }
        }).start();
    }

    private static final class Wav {
        int channels, sampleRate, bits, format;
        long dataOffset, dataSize, durationUs;
    }

    private static long u32(byte[] b, int p) {
        return ((long)b[p] & 255) | (((long)b[p+1] & 255) << 8) |
               (((long)b[p+2] & 255) << 16) | (((long)b[p+3] & 255) << 24);
    }
    private static int u16(byte[] b, int p) {
        return (b[p] & 255) | ((b[p+1] & 255) << 8);
    }

    private static Wav inspectWav(File file) throws IOException {
        if (file == null || !file.isFile() || file.length() < 44)
            throw new IOException("A narração WAV não foi criada corretamente.");
        Wav w = new Wav();
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            byte[] h = new byte[12]; raf.readFully(h);
            if (!"RIFF".equals(new String(h,0,4,"US-ASCII")) ||
                !"WAVE".equals(new String(h,8,4,"US-ASCII")))
                throw new IOException("A narração não está no formato WAV esperado.");
            boolean gotFmt = false, gotData = false;
            while (raf.getFilePointer() + 8 <= raf.length()) {
                byte[] ch = new byte[8]; raf.readFully(ch);
                String name = new String(ch,0,4,"US-ASCII");
                long size = u32(ch,4), start = raf.getFilePointer();
                if (size < 0 || start + size > raf.length()) size = Math.max(0, raf.length() - start);
                if ("fmt ".equals(name)) {
                    if (size < 16) throw new IOException("Cabeçalho WAV inválido.");
                    byte[] fmt = new byte[16]; raf.readFully(fmt);
                    w.format = u16(fmt,0); w.channels = u16(fmt,2);
                    w.sampleRate = (int)u32(fmt,4); w.bits = u16(fmt,14); gotFmt = true;
                } else if ("data".equals(name)) {
                    w.dataOffset = start; w.dataSize = size; gotData = true;
                }
                raf.seek(start + size + (size & 1));
                if (gotFmt && gotData) break;
            }
        }
        if (w.format != 1 || (w.channels != 1 && w.channels != 2) || w.bits != 16 ||
            w.sampleRate < 8000 || w.sampleRate > 48000 || w.dataSize <= 0)
            throw new IOException("WAV incompatível: esperado PCM 16 bits, mono ou estéreo.");
        w.durationUs = w.dataSize * 1000000L / ((long)w.sampleRate * w.channels * 2L);
        return w;
    }

    private static void encodeAudio(File wavFile, Wav wav, File output) throws Exception {
        MediaFormat fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, wav.sampleRate, wav.channels);
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 96000);
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        MediaMuxer muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean muxerStarted = false;
        boolean inputDone = false;
        boolean outputDone = false;
        int track = -1;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try (RandomAccessFile raf = new RandomAccessFile(wavFile, "r")) {
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            raf.seek(wav.dataOffset);
            long remain = wav.dataSize;
            long framesQueued = 0;
            int bytesPerFrame = wav.channels * 2;
            byte[] chunk = new byte[8192];

            while (!outputDone) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(10000);
                    if (inIndex >= 0) {
                        ByteBuffer in = codec.getInputBuffer(inIndex);
                        if (in == null) throw new IOException("Buffer de áudio indisponível.");
                        in.clear();
                        if (remain > 0) {
                            int n = (int)Math.min(Math.min((long)in.remaining(), (long)chunk.length), remain);
                            n -= n % bytesPerFrame;
                            if (n <= 0) throw new IOException("Dados WAV incompletos.");
                            raf.readFully(chunk, 0, n);
                            in.put(chunk, 0, n);
                            long pts = framesQueued * 1000000L / wav.sampleRate;
                            framesQueued += n / bytesPerFrame;
                            codec.queueInputBuffer(inIndex, 0, n, pts, 0);
                            remain -= n;
                        } else {
                            long pts = framesQueued * 1000000L / wav.sampleRate;
                            codec.queueInputBuffer(inIndex, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        }
                    }
                }

                int outIndex = codec.dequeueOutputBuffer(info, 10000);
                if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) continue;
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxerStarted) throw new IOException("Formato AAC mudou durante a codificação.");
                    track = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                    muxerStarted = true;
                } else if (outIndex >= 0) {
                    ByteBuffer data = codec.getOutputBuffer(outIndex);
                    if (data != null && info.size > 0 && muxerStarted &&
                        (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        data.position(info.offset);
                        data.limit(info.offset + info.size);
                        muxer.writeSampleData(track, data, info);
                    }
                    outputDone = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    codec.releaseOutputBuffer(outIndex, false);
                }
            }
            if (!muxerStarted) throw new IOException("O codificador não produziu áudio AAC.");
        } finally {
            try { codec.stop(); } catch (Exception ignored) {}
            try { codec.release(); } catch (Exception ignored) {}
            try { if (muxerStarted) muxer.stop(); } catch (Exception ignored) {}
            try { muxer.release(); } catch (Exception ignored) {}
        }
    }

    private static int drainVideoEncoder(MediaCodec codec, MediaMuxer muxer,
                                         MediaCodec.BufferInfo info, int[] track,
                                         boolean[] muxerStarted, boolean[] endOfStream,
                                         long timeoutUs) throws Exception {
        int out = codec.dequeueOutputBuffer(info, timeoutUs);
        if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            if (muxerStarted[0]) throw new IOException("Formato AVC alterado inesperadamente.");
            track[0] = muxer.addTrack(codec.getOutputFormat());
            muxer.start();
            muxerStarted[0] = true;
        } else if (out >= 0) {
            ByteBuffer data = codec.getOutputBuffer(out);
            if (data != null && info.size > 0 && muxerStarted[0] &&
                (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                data.position(info.offset);
                data.limit(info.offset + info.size);
                muxer.writeSampleData(track[0], data, info);
            }
            endOfStream[0] = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
            codec.releaseOutputBuffer(out, false);
        }
        return out;
    }

    private static void renderVideo(String title, String narration, int seconds, long audioUs,
                                    int captionColor, File output, java.util.List<Bitmap> topicImages) throws Exception {
        MediaFormat fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H);
        fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar);
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 1500000);
        fmt.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
        fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);

        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        MediaMuxer muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean[] started = {false};
        boolean[] eos = {false};
        int[] track = {-1};
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int frames = Math.max(1, seconds * FPS);
        long lastPts = 0;
        try {
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();

            for (int frame = 0; frame < frames; frame++) {
                int inIndex = -1;
                long inputDeadline = android.os.SystemClock.elapsedRealtime() + 30000L;
                while (inIndex < 0) {
                    inIndex = codec.dequeueInputBuffer(10000);
                    if (inIndex >= 0) break;

                    int drained = drainVideoEncoder(codec, muxer, info, track, started, eos, 10000);
                    if (eos[0]) throw new IOException("O codificador encerrou antes de receber todos os quadros.");
                    if (drained == MediaCodec.INFO_TRY_AGAIN_LATER &&
                        android.os.SystemClock.elapsedRealtime() >= inputDeadline) {
                        throw new IOException("Tempo esgotado aguardando buffer de entrada do codificador de vídeo (30 s).");
                    }
                }

                ByteBuffer in = codec.getInputBuffer(inIndex);
                if (in == null) throw new IOException("Buffer de vídeo indisponível.");
                in.clear();
                long pts = frame * 1000000L / FPS;
                float progress = audioUs <= 0 ? 0f : Math.min(1f, pts / (float)audioUs);
                drawFrame(canvas, p, title, narration, captionColor, frame / (float)frames, progress, pts < audioUs, topicImages, pts / 1000000L);
                int[] pixels = new int[W * H];
                bitmap.getPixels(pixels, 0, W, 0, 0, W, H);
                argbToI420(pixels, W, H, in);
                codec.queueInputBuffer(inIndex, 0, W * H * 3 / 2, pts, 0);
                lastPts = pts;

                // Não presume que o encoder entregará um quadro em 10 ms.
                // Drena tudo que já estiver pronto antes de solicitar o próximo buffer.
                while (true) {
                    int out = drainVideoEncoder(codec, muxer, info, track, started, eos, 0);
                    if (out == MediaCodec.INFO_TRY_AGAIN_LATER) break;
                }
            }

            int endIndex = -1;
            long eosDeadline = android.os.SystemClock.elapsedRealtime() + 30000L;
            while (endIndex < 0) {
                endIndex = codec.dequeueInputBuffer(10000);
                if (endIndex >= 0) break;
                drainVideoEncoder(codec, muxer, info, track, started, eos, 10000);
                if (android.os.SystemClock.elapsedRealtime() >= eosDeadline) {
                    throw new IOException("Tempo esgotado aguardando buffer para encerrar o vídeo.");
                }
            }
            codec.queueInputBuffer(endIndex, 0, 0, lastPts + 1000000L / FPS,
                MediaCodec.BUFFER_FLAG_END_OF_STREAM);

            long outputDeadline = android.os.SystemClock.elapsedRealtime() + 30000L;
            while (!eos[0]) {
                int out = drainVideoEncoder(codec, muxer, info, track, started, eos, 10000);
                if (out == MediaCodec.INFO_TRY_AGAIN_LATER &&
                    android.os.SystemClock.elapsedRealtime() >= outputDeadline) {
                    throw new IOException("Tempo esgotado aguardando o encerramento do codificador de vídeo.");
                }
            }
            if (!started[0]) throw new IOException("O vídeo não produziu faixa AVC.");
        } finally {
            bitmap.recycle();
            try { codec.stop(); } catch (Exception ignored) {}
            try { codec.release(); } catch (Exception ignored) {}
            try { if (started[0]) muxer.stop(); } catch (Exception ignored) {}
            try { muxer.release(); } catch (Exception ignored) {}
        }
    }

    private static void muxTracks(File video, File audio, File output) throws Exception {
        MediaExtractor v = new MediaExtractor(), a = new MediaExtractor();
        MediaMuxer mux = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean started = false;
        try {
            v.setDataSource(video.getAbsolutePath());
            a.setDataSource(audio.getAbsolutePath());
            int vi = findTrack(v, "video/"), ai = findTrack(a, "audio/");
            if (vi < 0 || ai < 0) throw new IOException("Faixas de áudio ou vídeo ausentes.");
            int vt = mux.addTrack(v.getTrackFormat(vi));
            int at = mux.addTrack(a.getTrackFormat(ai));
            mux.start(); started = true;
            v.selectTrack(vi); a.selectTrack(ai);
            ByteBuffer buffer = ByteBuffer.allocate(2 * 1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean vd = false, ad = false;
            while (!vd || !ad) {
                long vp = vd ? Long.MAX_VALUE : v.getSampleTime();
                long ap = ad ? Long.MAX_VALUE : a.getSampleTime();
                if (vp < 0) vd = true;
                if (ap < 0) ad = true;
                if (vd && ad) break;
                boolean takeV = vp <= ap;
                MediaExtractor ex = takeV ? v : a;
                int outTrack = takeV ? vt : at;
                buffer.clear();
                int size = ex.readSampleData(buffer, 0);
                if (size < 0) {
                    if (takeV) vd = true; else ad = true;
                    continue;
                }
                info.set(0, size, ex.getSampleTime(), ex.getSampleFlags());
                mux.writeSampleData(outTrack, buffer, info);
                ex.advance();
            }
        } finally {
            try { if (started) mux.stop(); } catch (Exception ignored) {}
            try { mux.release(); } catch (Exception ignored) {}
            v.release(); a.release();
        }
    }

    private static int findTrack(MediaExtractor ex, String prefix) {
        for (int i = 0; i < ex.getTrackCount(); i++) {
            String mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith(prefix)) return i;
        }
        return -1;
    }

    private static void drawFrame(Canvas c, Paint p, String title, String narration, int captionColor,
                                  float phase, float audioProgress, boolean speaking,
                                  java.util.List<Bitmap> topicImages, long secondsElapsed) {
        // Cada foto real permanece cerca de 3,5 segundos; depois troca para a próxima.
        if (topicImages != null && !topicImages.isEmpty()) {
            int imageIndex = (int)(secondsElapsed / 4L) % topicImages.size();
            Bitmap photo = topicImages.get(imageIndex);
            if (photo != null && !photo.isRecycled()) {
                Paint photoPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                float scale = Math.max((float)W / photo.getWidth(), (float)H / photo.getHeight());
                float dw = photo.getWidth() * scale, dh = photo.getHeight() * scale;
                RectF dst = new RectF((W-dw)/2f, (H-dh)/2f, (W+dw)/2f, (H+dh)/2f);
                c.drawBitmap(photo, null, dst, photoPaint);
                p.setShader(new LinearGradient(0,0,0,H,Color.argb(35,0,0,0),Color.argb(175,0,0,0),Shader.TileMode.CLAMP));
                c.drawRect(0,0,W,H,p); p.setShader(null);
            }
        } else {
            p.setShader(new LinearGradient(0, 0, 0, H, Color.rgb(5,12,35), Color.rgb(24,78,132), Shader.TileMode.CLAMP));
            c.drawRect(0,0,W,H,p); p.setShader(null);
            p.setColor(Color.WHITE);
            for (int i=0;i<65;i++) c.drawCircle((i*83f)%W,(i*47f)%H,i%4==0?2:1,p);
            String lower = title.toLowerCase(java.util.Locale.ROOT);
            boolean iss = lower.contains("estação espacial") || lower.contains("estacao espacial") || lower.contains("iss");
            boolean starlink = lower.contains("starlink") || lower.contains("satélite") || lower.contains("satelite") || lower.contains("spacex");
            p.setColor(Color.rgb(35,100,165)); c.drawCircle(W*.70f,H*.39f,145,p);
            p.setColor(Color.rgb(70,175,220)); c.drawCircle(W*.68f,H*.37f,138,p);
            p.setColor(Color.rgb(30,65,110)); c.drawCircle(W*.76f,H*.34f,42,p);
            float x = 55 + phase * 370;
            float y = H * .36f + (float)Math.sin(phase * Math.PI * 2) * 28;
            if (iss) drawStation(c,p,x,y);
            else if (starlink) drawSatellite(c,p,x,y);
            else drawRocket(c,p,x,y);
        }

        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(Color.WHITE); p.setTextSize(28); p.setFakeBoldText(true);
        c.drawText("IA ATLAS", W/2f, 72, p);
        p.setFakeBoldText(false); p.setTextSize(17);
        c.drawText(iss ? "ESTAÇÃO ESPACIAL INTERNACIONAL" :
                   starlink ? "SATÉLITES EM ÓRBITA" : "DOCUMENTÁRIO", W/2f, 108, p);

        p.setColor(Color.argb(215,3,8,24)); c.drawRoundRect(18,H-176,W-18,H-24,18,18,p);
        p.setColor(captionColor); p.setTextSize(24); p.setFakeBoldText(true);
        String caption = speaking ? captionAt(narration, audioProgress) : "Continue acompanhando o IA Atlas";
        drawWrappedText(c,p,caption,W/2f,H-118,W-60,31);
        p.setFakeBoldText(false);
        p.setColor(Color.WHITE); p.setTextSize(15);
        c.drawText("IA ATLAS • CONHECIMENTO EM MOVIMENTO", W/2f, H-42, p);
    }

    private static void drawSatellite(Canvas c, Paint p, float x, float y) {
        p.setColor(Color.LTGRAY); c.drawRoundRect(x-24,y-17,x+24,y+17,5,5,p);
        p.setColor(Color.rgb(45,145,220)); c.drawRect(x-82,y-20,x-30,y+20,p); c.drawRect(x+30,y-20,x+82,y+20,p);
        p.setColor(Color.rgb(245,205,95)); c.drawCircle(x,y,8,p);
    }

    private static void drawStation(Canvas c, Paint p, float x, float y) {
        p.setColor(Color.rgb(225,232,240));
        c.drawRoundRect(x-36,y-8,x+36,y+8,5,5,p);
        c.drawRect(x-8,y-42,x+8,y+42,p);
        p.setColor(Color.rgb(48,130,205));
        c.drawRect(x-112,y-22,x-42,y+22,p);
        c.drawRect(x+42,y-22,x+112,y+22,p);
        p.setColor(Color.rgb(245,205,95));
        c.drawCircle(x,y,8,p);
        p.setColor(Color.WHITE); p.setStrokeWidth(3);
        c.drawLine(x-36,y,x-55,y-14,p); c.drawLine(x+36,y,x+55,y+14,p);
    }

    private static void drawRocket(Canvas c, Paint p, float x, float y) {
        p.setColor(Color.WHITE); c.drawRoundRect(x-11,y-36,x+11,y+34,10,10,p);
        p.setColor(Color.rgb(245,90,55));
        Path flame = new Path(); flame.moveTo(x-8,y+30); flame.lineTo(x,y+58); flame.lineTo(x+8,y+30); flame.close(); c.drawPath(flame,p);
        p.setColor(Color.rgb(55,145,220)); c.drawRect(x-30,y+6,x-11,y+29,p); c.drawRect(x+11,y+6,x+30,y+29,p);
    }

    private static String captionAt(String narration, float progress) {
        if (narration == null || narration.trim().isEmpty()) return "Conhecimento em movimento";
        String[] sentences = narration.trim().split("(?<=[.!?])\\s+");
        int index = Math.min(sentences.length-1, Math.max(0,(int)(progress*sentences.length)));
        return sentences[index].trim();
    }

    private static void drawWrappedText(Canvas c, Paint p, String text, float centerX, float firstY,
                                        float maxWidth, float lineHeight) {
        String[] words = text.split("\\s+");
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        String line = "";
        for (String word : words) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (p.measureText(candidate) > maxWidth && !line.isEmpty()) {
                lines.add(line); line = word;
            } else line = candidate;
        }
        if (!line.isEmpty()) lines.add(line);
        if (lines.size() > 3) {
            lines = new java.util.ArrayList<>(lines.subList(0,3));
            String last = lines.get(2);
            while (p.measureText(last + "…") > maxWidth && last.length() > 4)
                last = last.substring(0,last.length()-1);
            lines.set(2,last + "…");
        }
        float totalHeight = lines.size() * lineHeight;
        float y = firstY - totalHeight / 2f + lineHeight;
        for (String s : lines) { c.drawText(s,centerX,y,p); y += lineHeight; }
    }

    private static void argbToI420(int[] pixels, int width, int height, ByteBuffer out) {
        int frame = width*height, yi=0, ui=frame, vi=frame+frame/4;
        byte[] yuv = new byte[frame*3/2];
        for (int row=0; row<height; row++) for (int col=0; col<width; col++) {
            int color=pixels[row*width+col], r=(color>>16)&255, g=(color>>8)&255, b=color&255;
            int y=((66*r+129*g+25*b+128)>>8)+16;
            int u=((-38*r-74*g+112*b+128)>>8)+128;
            int v=((112*r-94*g-18*b+128)>>8)+128;
            yuv[yi++]=(byte)Math.max(0,Math.min(255,y));
            if ((row&1)==0 && (col&1)==0) {
                yuv[ui++]=(byte)Math.max(0,Math.min(255,u));
                yuv[vi++]=(byte)Math.max(0,Math.min(255,v));
            }
        }
        out.put(yuv);
    }
}