package com.iaatlas.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Busca fotos reais relacionadas ao tema na Wikimedia Commons (acervo aberto). */
public final class ImageBankService {
    private ImageBankService() {}

    public static List<Bitmap> downloadTopicImages(String topic, int limit) {
        List<Bitmap> images = new ArrayList<>();
        try {
            String q = URLEncoder.encode(topic, "UTF-8");
            String endpoint = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=" +
                URLEncoder.encode("filetype:bitmap " + topic, "UTF-8") +
                "&gsrnamespace=6&gsrlimit=" + Math.min(10, Math.max(4, limit)) +
                "&prop=imageinfo&iiprop=url&iiurlwidth=720&format=json";
            HttpURLConnection conn = (HttpURLConnection)new URL(endpoint).openConnection();
            conn.setConnectTimeout(12000); conn.setReadTimeout(18000);
            conn.setRequestProperty("User-Agent", "IAAtlasAndroid/0.4 (educational video creator)");
            try {
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) return images;
                JSONObject root;
                try (InputStream in = conn.getInputStream()) {
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) != -1) bytes.write(buf,0,n);
                    root = new JSONObject(new String(bytes.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
                }
                JSONObject pages = root.optJSONObject("query") == null ? null : root.getJSONObject("query").optJSONObject("pages");
                if (pages == null) return images;
                JSONArray keys = pages.names();
                if (keys == null) return images;
                for (int i=0; i<keys.length() && images.size()<limit; i++) {
                    JSONObject page = pages.optJSONObject(keys.optString(i));
                    JSONArray info = page == null ? null : page.optJSONArray("imageinfo");
                    JSONObject item = info == null || info.length()==0 ? null : info.optJSONObject(0);
                    String imageUrl = item == null ? null : item.optString("thumburl", item.optString("url", ""));
                    if (imageUrl == null || !imageUrl.startsWith("https://")) continue;
                    HttpURLConnection photo = (HttpURLConnection)new URL(imageUrl).openConnection();
                    photo.setConnectTimeout(10000); photo.setReadTimeout(15000);
                    photo.setRequestProperty("User-Agent", "IAAtlasAndroid/0.4");
                    try (InputStream in = photo.getInputStream()) {
                        Bitmap bitmap = BitmapFactory.decodeStream(in);
                        if (bitmap != null) images.add(bitmap);
                    } finally { photo.disconnect(); }
                }
            } finally { conn.disconnect(); }
        } catch (Exception ignored) {
            // Sem rede ou sem resultados: o renderizador usa a arte vetorial de reserva.
        }
        return images;
    }
}
