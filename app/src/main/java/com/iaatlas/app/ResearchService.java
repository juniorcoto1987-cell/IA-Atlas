package com.iaatlas.app;
import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import org.json.*;
/** Pesquisa em português e organiza o conteúdo para narração. */
public final class ResearchService {
 private ResearchService(){}
 public static final class Result {public final String title,extract,source;Result(String t,String e,String s){title=t;extract=e;source=s;}}
 public static Result search(String topic)throws Exception{
  String q=URLEncoder.encode(topic,"UTF-8");JSONObject sr=request("https://pt.wikipedia.org/w/api.php?action=query&list=search&srsearch="+q+"&format=json&utf8=1&srlimit=1");
  JSONArray hits=sr.getJSONObject("query").getJSONArray("search");if(hits.length()==0)throw new Exception("Nenhum artigo encontrado para esse assunto.");
  String title=hits.getJSONObject(0).getString("title");String et=URLEncoder.encode(title.replace(' ','_'),"UTF-8");
  JSONObject pg=request("https://pt.wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1&exsectionformat=plain&titles="+et+"&format=json&utf8=1");
  JSONObject pages=pg.getJSONObject("query").getJSONObject("pages");String key=pages.keys().next();
  String extract=pages.getJSONObject(key).optString("extract","").replaceAll("\\[[0-9]+\\]","").replaceAll("\\n{3,}","\\n\\n").trim();
  if(extract.length()<180)throw new Exception("O artigo encontrado não trouxe conteúdo suficiente.");if(extract.length()>7000)extract=extract.substring(0,7000);
  return new Result(title,extract,"Wikipédia: "+title+" (pt.wikipedia.org)");
 }
 private static JSONObject request(String u)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(12000);c.setReadTimeout(15000);c.setRequestProperty("User-Agent","IAAtlasAndroid/0.5");
  try{int code=c.getResponseCode();if(code<200||code>=300)throw new Exception("Servidor respondeu HTTP "+code);StringBuilder b=new StringBuilder();try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){String line;while((line=r.readLine())!=null)b.append(line);}return new JSONObject(b.toString());}finally{c.disconnect();}
 }
 public static String toNarration(Result r){
  String[] raw=r.extract.replaceAll("\\s+"," ").trim().split("(?<=[.!?])\\s+");List<String> ss=new ArrayList<>();
  for(String s:raw){s=s.trim();if(s.length()>=35&&!s.matches("(?i)^ver também.*"))ss.add(s);}
  if(ss.isEmpty())return "Hoje, no IA Atlas, vamos conhecer "+r.title+". Este tema ajuda a entender melhor o mundo ao nosso redor.";
  StringBuilder out=new StringBuilder("Você sabe o que é "+r.title+" e por que esse assunto merece atenção? Hoje, no IA Atlas, vamos entender essa história de um jeito simples, do começo aos pontos mais importantes. ");
  int n=Math.min(ss.size(),18),a=Math.max(2,n/3),b=Math.max(a+1,(n*2)/3);
  for(int i=0;i<n;i++){if(i==a)out.append("Mas existe outro detalhe importante: ");if(i==b)out.append("E é justamente aqui que tudo se conecta: ");out.append(ss.get(i)).append(' ');}
  out.append("Agora você conhece os principais pontos sobre ").append(r.title).append(". Entender esses fatos ajuda a separar informação de especulação e a enxergar o tema com mais clareza. Acompanhe o IA Atlas para descobrir novas histórias e explicações.");
  return out.toString().replaceAll("\\s+"," ").trim();
 }
}