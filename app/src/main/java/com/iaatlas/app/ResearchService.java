package com.iaatlas.app;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/** Pesquisa aberta na Wikipédia em português; não exige chave ou conta. */
public final class ResearchService {
    private ResearchService() {}

    public static final class Result {
        public final String title;
        public final String extract;
        public final String source;
        Result(String title, String extract, String source) {
            this.title = title; this.extract = extract; this.source = source;
        }
    }

    public static Result search(String topic) throws Exception {
        String query = URLEncoder.encode(topic, "UTF-8");
        JSONObject search = request("https://pt.wikipedia.org/w/api.php?action=query&list=search&srsearch=" +
            query + "&format=json&utf8=1&srlimit=1");
        JSONArray hits = search.getJSONObject("query").getJSONArray("search");
        if (hits.length() == 0) throw new Exception("Nenhum artigo encontrado para esse assunto.");
        String title = hits.getJSONObject(0).getString("title");
        String encodedTitle = URLEncoder.encode(title.replace(' ', '_'), "UTF-8");
        JSONObject page = request("https://pt.wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1&exsectionformat=plain&titles=" +
            encodedTitle + "&format=json&utf8=1");
        JSONObject pages = page.getJSONObject("query").getJSONObject("pages");
        String key = pages.keys().next();
        JSONObject article = pages.getJSONObject(key);
        String extract = article.optString("extract", "").replaceAll("\\n{3,}", "\\n\\n").trim();
        if (extract.length() < 180) throw new Exception("O artigo encontrado não trouxe conteúdo suficiente.");
        if (extract.length() > 5200) extract = extract.substring(0, 5200);
        return new Result(title, extract, "Wikipédia: " + title + " (pt.wikipedia.org)");
    }

    private static JSONObject request(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("User-Agent", "IAAtlasAndroid/0.3 (educational video creator)");
        try {
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            if (code < 200 || code >= 300) throw new Exception("Servidor respondeu HTTP " + code);
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line; while ((line = reader.readLine()) != null) body.append(line);
            }
            return new JSONObject(body.toString());
        } finally { connection.disconnect(); }
    }

    public static String toNarration(Result result) {
        String text = result.extract.replaceAll("\\[[0-9]+\\]", "").replaceAll("\\s+", " ").trim();
        String[] sentences = text.split("(?<=[.!?])\\s+");
        StringBuilder out = new StringBuilder();
        for (String sentence : sentences) {
            if (sentence.trim().length() < 25) continue;
            if (out.length() > 0) out.append(' ');
            out.append(sentence.trim());
            if (out.length() >= 3400) break;
        }
        return out.toString();
    }
}
