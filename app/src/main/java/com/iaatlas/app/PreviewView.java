package com.iaatlas.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.view.View;
import android.os.Handler;
import android.os.Looper;

public class PreviewView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private float phase = 0f;
    private int captionColor = Color.YELLOW;
    private String subject = "Uma jornada pelo conhecimento";
    private final Runnable animator = new Runnable() {
        @Override public void run() {
            phase += 0.006f;
            if (phase >= 1f) phase = 0f;
            invalidate();
            handler.postDelayed(this, 33);
        }
    };

    public PreviewView(Context context) {
        super(context);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        handler.post(animator);
    }

    public void setCaptionStyle(int color) { captionColor = color; invalidate(); }
    public void setSubject(String value) { subject = value; invalidate(); }

    private void fill(Canvas c, int color) {
        paint.setShader(null);
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
    }

    private void cloud(Canvas c, float x, float y, float scale) {
        fill(c, Color.rgb(210, 225, 242));
        c.drawCircle(x, y, 13 * scale, paint);
        c.drawCircle(x + 14 * scale, y - 7 * scale, 17 * scale, paint);
        c.drawCircle(x + 31 * scale, y, 12 * scale, paint);
        c.drawRoundRect(x - 4 * scale, y - 2 * scale, x + 37 * scale,
                y + 12 * scale, 8 * scale, 8 * scale, paint);
    }

    private void airplane(Canvas c, float x, float y, float scale, float angle) {
        c.save();
        c.translate(x, y);
        c.rotate(angle);
        c.scale(scale, scale);
        fill(c, Color.WHITE);
        Path body = new Path();
        body.moveTo(-34, 0);
        body.lineTo(22, -4);
        body.lineTo(37, 0);
        body.lineTo(22, 4);
        body.lineTo(-34, 2);
        body.close();
        c.drawPath(body, paint);

        Path wing = new Path();
        wing.moveTo(-5, -2);
        wing.lineTo(8, -24);
        wing.lineTo(16, -24);
        wing.lineTo(12, -1);
        wing.close();
        c.drawPath(wing, paint);
        wing.reset();
        wing.moveTo(-5, 2);
        wing.lineTo(8, 22);
        wing.lineTo(16, 22);
        wing.lineTo(12, 1);
        wing.close();
        c.drawPath(wing, paint);

        Path tail = new Path();
        tail.moveTo(-27, -1);
        tail.lineTo(-35, -13);
        tail.lineTo(-29, -13);
        tail.lineTo(-18, -1);
        tail.close();
        c.drawPath(tail, paint);
        c.restore();
    }

    private void satellite(Canvas c, float x, float y, float scale, float angle) {
        c.save(); c.translate(x, y); c.rotate(angle); c.scale(scale, scale);
        fill(c, Color.rgb(220, 230, 245));
        c.drawRect(-13, -8, 13, 8, paint);
        fill(c, Color.rgb(55, 145, 220));
        c.drawRect(-42, -12, -17, 12, paint); c.drawRect(17, -12, 42, 12, paint);
        fill(c, Color.rgb(245, 205, 95));
        c.drawCircle(0, 0, 5, paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2);
        c.drawLine(0, -8, 0, -25, paint); c.drawLine(0, -25, 8, -31, paint);
        paint.setStyle(Paint.Style.FILL); c.restore();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        paint.setShader(new LinearGradient(0, 0, 0, h,
                Color.rgb(5, 12, 35), Color.rgb(30, 76, 130), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // Stars remain visible as the scene moves from the runway to space.
        fill(canvas, Color.WHITE);
        for (int i = 0; i < 28; i++) {
            float x = (i * 79f + phase * 33f) % w;
            float y = (i * 43f) % (h * 0.72f);
            canvas.drawCircle(x, y, (i % 3 == 0) ? 1.8f : 1.1f, paint);
        }

        boolean starlink = subject.toLowerCase(java.util.Locale.ROOT).contains("starlink") || subject.toLowerCase(java.util.Locale.ROOT).contains("satélite") || subject.toLowerCase(java.util.Locale.ROOT).contains("satelite") || subject.toLowerCase(java.util.Locale.ROOT).contains("spacex");
        float runwayY = h * 0.76f;
        float planeX;
        float planeY;
        float angle;
        String stage;

        if (phase < 0.22f) {
            stage = "ETAPA 1 • PREPARANDO A DECOLAGEM";
            float p = phase / 0.22f;
            fill(canvas, Color.rgb(35, 48, 68));
            canvas.drawRect(0, runwayY, w, h, paint);
            fill(canvas, Color.rgb(245, 205, 95));
            for (int i = 0; i < 7; i++)
                canvas.drawRect(i * w / 6f, runwayY + 18, i * w / 6f + 22, runwayY + 22, paint);
            planeX = w * (0.12f + p * 0.40f);
            planeY = runwayY - 18;
            angle = -2;
        } else if (phase < 0.52f) {
            stage = "ETAPA 2 • SUBINDO ENTRE AS NUVENS";
            float p = (phase - 0.22f) / 0.30f;
            cloud(canvas, w * 0.13f, h * 0.48f, 0.8f);
            cloud(canvas, w * 0.68f, h * 0.60f, 1.0f);
            cloud(canvas, w * 0.42f, h * 0.27f, 0.65f);
            planeX = w * (0.20f + p * 0.55f);
            planeY = h * (0.68f - p * 0.43f);
            angle = -24;
        } else if (phase < 0.78f) {
            stage = "ETAPA 3 • VIAJANDO PELO ESPAÇO";
            float p = (phase - 0.52f) / 0.26f;
            fill(canvas, Color.rgb(31, 70, 135));
            canvas.drawCircle(w * 0.72f, h * 0.43f, Math.min(w, h) * 0.20f, paint);
            fill(canvas, Color.rgb(74, 174, 218));
            canvas.drawCircle(w * 0.68f, h * 0.39f, Math.min(w, h) * 0.19f, paint);
            fill(canvas, Color.rgb(49, 119, 175));
            canvas.drawCircle(w * 0.74f, h * 0.34f, Math.min(w, h) * 0.045f, paint);
            planeX = w * (0.18f + p * 0.48f);
            planeY = h * (0.43f - (float)Math.sin(p * Math.PI) * h * 0.06f / h);
            angle = -4;
        } else {
            stage = "ETAPA 4 • NOVOS HORIZONTES";
            float p = (phase - 0.78f) / 0.22f;
            fill(canvas, Color.rgb(255, 177, 93));
            canvas.drawCircle(w * 0.78f, h * 0.32f, Math.min(w, h) * 0.11f, paint);
            fill(canvas, Color.rgb(22, 45, 90));
            canvas.drawCircle(w * 0.82f, h * 0.75f, Math.min(w, h) * 0.32f, paint);
            planeX = w * (0.18f + p * 0.56f);
            planeY = h * (0.39f - p * 0.10f);
            angle = 3;
        }

        // A thin motion trail makes the airplane movement clear.
        paint.setShader(null);
        paint.setColor(Color.argb(150, 220, 240, 255));
        paint.setStrokeWidth(2.2f);
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawLine(planeX - 48, planeY + 8, planeX - 15, planeY + 3, paint);
        paint.setStyle(Paint.Style.FILL);
        if (starlink) satellite(canvas, planeX, planeY, Math.max(0.65f, w / 360f), angle);
        else airplane(canvas, planeX, planeY, Math.max(0.65f, w / 360f), angle);

        fill(canvas, Color.argb(185, 4, 10, 28));
        canvas.drawRect(0, 0, w, h * 0.17f, paint);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(Math.max(13, w * 0.043f));
        canvas.drawText(starlink ? "IA ATLAS • REDE DE SATÉLITES" : "IA ATLAS • DOCUMENTÁRIO", w / 2, h * 0.105f, paint);

        fill(canvas, Color.argb(205, 4, 10, 28));
        canvas.drawRect(0, h * 0.81f, w, h, paint);
        paint.setColor(Color.rgb(130, 210, 255));
        paint.setTextSize(Math.max(10, w * 0.030f));
        canvas.drawText(stage, w / 2, h * 0.865f, paint);

        paint.setColor(captionColor);
        paint.setTextSize(Math.max(13, w * 0.038f));
        String line = subject.length() > 34 ? subject.substring(0, 31) + "..." : subject;
        canvas.drawText(line, w / 2, h * 0.94f, paint);
    }

    @Override protected void onDetachedFromWindow() {
        handler.removeCallbacks(animator);
        super.onDetachedFromWindow();
    }
}
