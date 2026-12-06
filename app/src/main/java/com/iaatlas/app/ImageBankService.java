package com.iaatlas.app;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Busca fotos abertas no Commons usando o tema e frases da narração. */
public final class ImageBankService {
 private ImageBankService() {}
 public static List<Bitmap> downloadTopicImages(String topic,int limit){ return downloadTopicImages(topic,topic,limit); }
 public static List<Bitmap> downloadTopicImages(String topic,String narration,int limit) {
  List<Bitmap> images=new ArrayList<>(); Set<String> used=new HashSet<>();
  String[] sentences=(narration==null?"":narration).replaceAll("\\s+"," ").split("(?<=[.!?])\\s+");
  int wanted=Math.min(10,Math.max(4,limit));
  for(int scene=0;scene<wanted;scene++) {
   String sentence=sentences.length==0?topic:sentences[Math.min(sentences.length-1,(int)((long)scene*sentences.length/wanted))];
   String query=topic+" "+keywords(sentence);
   try {
    JSONObject root=search(query,5); JSONObject pages=root.optJSONObject("query")==null?null:root.getJSONObject("query").optJSONObject("pages");
    if(pages==null||pages.names()==null) continue;
    JSONArray keys=pages.names();
    for(int i=0;i<keys.length()&&images.size()<wanted;i++){
     JSONObject page=pages.optJSONObject(keys.optString(i)); if(page==null)continue;
     String title=page.optString("title",""); if(title.isEmpty()||!used.add(title))continue;
     JSONArray info=page.optJSONArray("imageinfo"); JSONObject item=info==null||info.length()==0?null:info.optJSONObject(0);
     String src=item==null?"":item.optString("thumburl",item.optString("url",""));
     if(src.startsWith("https://")){Bitmap b=download(src);if(b!=null)images.add(b);}
    }
   } catch(Exception ignored){}
  }
  if(images.size()<4) try {
   JSONObject root=search(topic,12); JSONObject pages=root.optJSONObject("query")==null?null:root.getJSONObject("query").optJSONObject("pages");
   if(pages!=null&&pages.names()!=null){JSONArray keys=pages.names();for(int i=0;i<keys.length()&&images.size()<wanted;i++){
    JSONObject page=pages.optJSONObject(keys.optString(i));if(page==null)continue;
    String title=page.optString("title","");if(title.isEmpty()||!used.add(title))continue;
    JSONArray info=page.optJSONArray("imageinfo");JSONObject item=info==null||info.length()==0?null:info.optJSONObject(0);
    String src=item==null?"":item.optString("thumburl",item.optString("url",""));
    if(src.startsWith("https://")){Bitmap b=download(src);if(b!=null)images.add(b);}
   }}
  }catch(Exception ignored){}
  return images;
 }
 private static String keywords(String s){
  Set<String> stop=new HashSet<>(Arrays.asList("para","como","sobre","quando","onde","porque","tambem","muito","mais","menos","essa","esse","isso","entre","depois","antes","desde","pela","pelas","pelos","pelo","com","uma","uns","umas","que","dos","das","por","sua","seu","eles","elas","nos","nas","aqui","the","and","with","from","that","this"));
  StringBuilder b=new StringBuilder();for(String w:s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]"," ").split("\\s+")){
   if(w.length()<4||stop.contains(w))continue;if(b.length()>0)b.append(' ');b.append(w);if(b.length()>45)break;
  }return b.toString();
 }
 private static JSONObject search(String q,int count)throws Exception{
  String u="https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch="+URLEncoder.encode("filetype:bitmap "+q,"UTF-8")+"&gsrnamespace=6&gsrlimit="+count+"&prop=imageinfo&iiprop=url&iiurlwidth=900&format=json";
  HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setRequestProperty("User-Agent","IAAtlasAndroid/0.5 (free educational video creator)");
  try(InputStream in=c.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);return new JSONObject(new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));}finally{c.disconnect();}
 }
 private static Bitmap download(String u){HttpURLConnection c=null;try{c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setRequestProperty("User-Agent","IAAtlasAndroid/0.5");try(InputStream in=c.getInputStream()){return BitmapFactory.decodeStream(in);}}catch(Exception e){return null;}finally{if(c!=null)c.disconnect();}}
}