package com.iaatlas.app;

import android.content.Context;
import android.graphics.*;
import android.media.*;
import android.os.Environment;
import java.io.File;
import java.nio.ByteBuffer;

public final class VideoExporter {
    public interface Callback { void done(File file, Exception error); }
    private VideoExporter() {}

    public static void export(Context context, String title, String narration, int seconds, int captionColor, Callback callback) {
        new Thread(() -> {
            File result = null;
            Exception failure = null;
            MediaCodec encoder = null;
            MediaMuxer muxer = null;
            try {
                final int width = 480, height = 854, fps = 15;
                MediaFormat format = MediaFormat.createVideoFormat("video/avc", width, height);
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar);
                format.setInteger(MediaFormat.KEY_BIT_RATE, 1_500_000);
                format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
                encoder = MediaCodec.createEncoderByType("video/avc");
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                encoder.start();

                File dir = new File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "IAAtlas");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("Não foi possível criar a pasta de vídeos.");
                result = new File(dir, "IA_Atlas_" + System.currentTimeMillis() + ".mp4");
                muxer = new MediaMuxer(result.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                int track = -1;
                boolean muxerStarted = false;
                int frames = seconds * fps;
                Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                long pts = 0;
                boolean eos = false;
                for (int frame = 0; frame < frames; frame++) {
                    int inputIndex = encoder.dequeueInputBuffer(10000);
                    if (inputIndex < 0) throw new Exception("O codificador de vídeo não liberou o buffer.");
                    ByteBuffer input = encoder.getInputBuffer(inputIndex);
                    if (input == null) throw new Exception("Buffer de vídeo indisponível.");
                    input.clear();
                    drawFrame(canvas, p, width, height, title, narration, captionColor, frame / (float) frames);
                    int[] pixels = new int[width * height];
                    bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
                    argbToI420(pixels, width, height, input);
                    pts = frame * 1_000_000L / fps;
                    encoder.queueInputBuffer(inputIndex, 0, width * height * 3 / 2, pts, 0);
                    while (true) {
                        int out = encoder.dequeueOutputBuffer(info, 0);
                        if (out == MediaCodec.INFO_TRY_AGAIN_LATER) break;
                        if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            track = muxer.addTrack(encoder.getOutputFormat());
                            muxer.start(); muxerStarted = true;
                        } else if (out >= 0) {
                            ByteBuffer data = encoder.getOutputBuffer(out);
                            if (data != null && info.size > 0 && muxerStarted) {
                                data.position(info.offset); data.limit(info.offset + info.size);
                                muxer.writeSampleData(track, data, info);
                            }
                            encoder.releaseOutputBuffer(out, false);
                        }
                    }
                }
                int endIndex = encoder.dequeueInputBuffer(10000);
                if (endIndex >= 0) encoder.queueInputBuffer(endIndex, 0, 0, pts + 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                while (!eos) {
                    int out = encoder.dequeueOutputBuffer(info, 10000);
                    if (out == MediaCodec.INFO_TRY_AGAIN_LATER) continue;
                    if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (muxerStarted) throw new Exception("Formato do vídeo mudou inesperadamente.");
                        track = muxer.addTrack(encoder.getOutputFormat());
                        muxer.start(); muxerStarted = true;
                    } else if (out >= 0) {
                        ByteBuffer data = encoder.getOutputBuffer(out);
                        if (data != null && info.size > 0 && muxerStarted) {
                            data.position(info.offset); data.limit(info.offset + info.size);
                            muxer.writeSampleData(track, data, info);
                        }
                        eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        encoder.releaseOutputBuffer(out, false);
                    }
                }
                bitmap.recycle();
                if (!muxerStarted) throw new Exception("Não foi possível finalizar o arquivo MP4.");
            } catch (Exception e) { failure = e; }
            finally {
                if (encoder != null) { try { encoder.stop(); } catch (Exception ignored) {} try { encoder.release(); } catch (Exception ignored) {} }
                if (muxer != null) { try { muxer.stop(); } catch (Exception ignored) {} try { muxer.release(); } catch (Exception ignored) {} }
                final File doneFile = result; final Exception error = failure;
                android.os.Handler main = new android.os.Handler(context.getMainLooper());
                main.post(() -> callback.done(doneFile, error));
            }
        }).start();
    }

    private static void drawFrame(Canvas c, Paint p, int w, int h, String title, String narration, int caption, float phase) {
        p.setShader(new LinearGradient(0, 0, 0, h, Color.rgb(5, 12, 35), Color.rgb(24, 78, 132), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p); p.setShader(null);
        p.setColor(Color.WHITE);
        for (int i=0;i<55;i++) c.drawCircle((i*83f)%w, (i*47f)%h, i%4==0?2:1, p);
        p.setColor(Color.rgb(40, 100, 160)); c.drawCircle(w*.73f,h*.48f,130,p);
        p.setColor(Color.rgb(70, 175, 220)); c.drawCircle(w*.70f,h*.45f,125,p);
        p.setColor(Color.rgb(28, 56, 94)); c.drawCircle(w*.76f,h*.42f,35,p);
        float x=70+phase*330, y= h*.44f-(float)Math.sin(phase*Math.PI)*80;
        p.setColor(Color.rgb(220,235,250)); c.drawRect(x-12,y-8,x+12,y+8,p);
        p.setColor(Color.rgb(55,145,220)); c.drawRect(x-42,y-12,x-16,y+12,p); c.drawRect(x+16,y-12,x+42,y+12,p);
        p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(26); p.setFakeBoldText(true);
        c.drawText("IA ATLAS",w/2,75,p);
        p.setColor(Color.argb(210,0,0,0)); c.drawRect(0,h-170,w,h,p);
        p.setColor(caption); p.setTextSize(30); c.drawText(title.length()>30?title.substring(0,27)+"...":title,w/2,h-92,p);
        p.setTextSize(18); p.setColor(Color.WHITE); p.setFakeBoldText(false); c.drawText("DOCUMENTÁRIO",w/2,h-48,p);
    }

    private static String captionAt(String narration, float phase) {
        if (narration == null || narration.trim().isEmpty()) return "Conhecimento em movimento";
        String[] parts = narration.split("(?<=[.!?])\\\\s+");
        int index = Math.min(parts.length - 1, (int)(phase * parts.length));
        return parts[Math.max(0, index)].trim();
    }

    private static void argbToI420(int[] pixels, int w, int h, ByteBuffer out) {
        int frameSize=w*h, yIndex=0, uIndex=frameSize, vIndex=frameSize+frameSize/4;
        byte[] yuv=new byte[frameSize*3/2];
        for(int j=0;j<h;j++) for(int i=0;i<w;i++) {
            int c=pixels[j*w+i], r=(c>>16)&255, g=(c>>8)&255, b=c&255;
            int yy=((66*r+129*g+25*b+128)>>8)+16;
            int uu=((-38*r-74*g+112*b+128)>>8)+128;
            int vv=((112*r-94*g-18*b+128)>>8)+128;
            yuv[yIndex++]=(byte)Math.max(0,Math.min(255,yy));
            if((j&1)==0&&(i&1)==0) { yuv[uIndex++]=(byte)Math.max(0,Math.min(255,uu)); yuv[vIndex++]=(byte)Math.max(0,Math.min(255,vv)); }
        }
        out.put(yuv);
    }
}
