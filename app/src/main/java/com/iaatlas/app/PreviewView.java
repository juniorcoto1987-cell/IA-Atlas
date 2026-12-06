package com.iaatlas.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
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
            phase += 0.025f;
            if (phase > 1f) phase = 0f;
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

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        canvas.drawColor(Color.rgb(5, 10, 30));

        paint.setColor(Color.rgb(28, 45, 90));
        canvas.drawCircle(w * 0.5f, h * 0.43f, Math.min(w,h) * 0.31f, paint);

        paint.setColor(Color.rgb(65, 155, 220));
        float planetX = w * (0.25f + phase * 0.5f);
        canvas.drawCircle(planetX, h * 0.43f, Math.min(w,h) * 0.12f, paint);

        paint.setColor(Color.WHITE);
        for (int i = 0; i < 24; i++) {
            float x = (i * 73f) % Math.max(1,w);
            float y = (i * 47f) % Math.max(1,h * 0.78f);
            canvas.drawCircle(x, y, (i % 3) + 1, paint);
        }

        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(Math.max(16, w * 0.045f));
        canvas.drawText("IA ATLAS • PRÉVIA", w/2, h * 0.12f, paint);

        paint.setColor(captionColor);
        paint.setTextSize(Math.max(13, w * 0.038f));
        String line = subject.length() > 34 ? subject.substring(0, 31) + "..." : subject;
        canvas.drawText(line, w/2, h * 0.91f, paint);
    }
}
