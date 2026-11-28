package pl.anaskrzynka.bot;
import com.google.gson.JsonObject;
import java.nio.file.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
final class GiftSync {
 private final Path dir, config;
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
 private CompletableFuture<?> active; private long next;
 volatile String status="offline";
 GiftSync(Path root){dir=root.resolve("ana-outbox");config=root.resolve("ana-sync.properties");try{Files.createDirectories(dir);if(!Files.exists(config))Files.writeString(config,"url=\nkey=\nsecret=\n");}catch(Exception e){status="blad dysku";}}
 void enqueue(String id,String sender,String name,int count,long money)throws Exception{
  if(!id.matches("[0-9]{1,20}"))throw new IllegalArgumentException();
  JsonObject j=new JsonObject();j.addProperty("p_id",id);j.addProperty("p_sender",sender);j.addProperty("p_name",name);j.addProperty("p_count",count);j.addProperty("p_money",money);
  Path tmp=dir.resolve(id+".tmp"), dst=dir.resolve(id+".json");Files.writeString(tmp,j.toString());Files.move(tmp,dst,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
 }
 void tick(){if(System.currentTimeMillis()<next||(active!=null&&!active.isDone()))return;next=System.currentTimeMillis()+5000;
 try{Properties p=new Properties();try(var in=Files.newInputStream(config)){p.load(in);}String url=p.getProperty("url","").trim(),key=p.getProperty("key","").trim(),secret=p.getProperty("secret","").trim();if(!url.matches("https://[a-z0-9]+\\.supabase\\.co")||key.isBlank()||secret.length()<32){status="brak konfiguracji";return;}
 Path file;try(var stream=Files.list(dir)){file=stream.filter(x->x.toString().endsWith(".json")).sorted().findFirst().orElse(null);}if(file==null){status="OK";return;}
 var json=com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();json.addProperty("p_secret",secret);
 var req=HttpRequest.newBuilder(URI.create(url+"/rest/v1/rpc/ana_receive_gift")).timeout(Duration.ofSeconds(15)).header("apikey",key).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json.toString())).build();
 active=http.sendAsync(req,HttpResponse.BodyHandlers.ofString()).thenAccept(r->{try{if(r.statusCode()==200&&(r.body().equals("\"stored\"")||r.body().equals("\"duplicate\""))){Files.delete(file);status="OK";}else status="HTTP "+r.statusCode();}catch(Exception e){status="blad zapisu";}}).exceptionally(e->{status="offline";return null;});
 }catch(Exception e){status="blad konfiguracji";}}
}
