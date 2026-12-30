package com.smartcourse.backend.service;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartcourse.backend.common.BusinessException;
import org.springframework.stereotype.Component;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.*;
import java.util.function.Consumer;
import java.io.*;

@Component
public class DirectModelClient {
    static final String GOOGLE="https://generativelanguage.googleapis.com/v1beta/models/";
    static final String DEFAULT_MODEL="gemini-3.1-flash-lite";
    static final ObjectMapper JSON=new ObjectMapper();
    static final int MAX_BYTES=2_000_000;
    private static final ScheduledExecutorService DEADLINE=Executors.newSingleThreadScheduledExecutor(r->{
        Thread t=new Thread(r,"ai-response-deadline");t.setDaemon(true);return t;
    });
    private final HttpClient client=HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .proxy(HttpClient.Builder.NO_PROXY).followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).build();
    private final String endpoint;
    public DirectModelClient(){endpoint=GOOGLE;}
    // Injected only by loopback tests. User-configured proxy URLs are never used for Gemini.
    DirectModelClient(URI local){
        if(!"http".equals(local.getScheme())||!"127.0.0.1".equals(local.getHost())||local.getUserInfo()!=null)
            throw new IllegalArgumentException("仅支持回环测试地址");
        endpoint=local.toString();
    }
    record Options(String model,int limit,int seconds,boolean structured,boolean minimal){}
    record Usage(Integer input,Integer output,Integer thoughts,Integer total){}
    record Reply(String text,Usage usage,int status){}
    static Integer number(JsonNode node,String key){return node.path(key).isIntegralNumber()?node.path(key).asInt():null;}
    static Usage usage(JsonNode n,boolean google){
        return new Usage(number(n,google?"promptTokenCount":"prompt_tokens"),number(n,google?"candidatesTokenCount":"completion_tokens"),
            number(n,"thoughtsTokenCount"),number(n,google?"totalTokenCount":"total_tokens"));
    }

    Reply generate(boolean google,String base,String key,Options o,AiScene scene,String prompt,String input,
                   AiDocuments.FileInput file,Consumer<String> stream){
        if(key==null||key.isBlank())throw AiErrors.unavailable();
        if(!o.model.matches("[a-zA-Z0-9_./:-]{1,120}")||google&&!o.model.matches("[A-Za-z0-9.-]+"))throw AiErrors.unavailable();
        String url;
        ObjectNode body=JSON.createObjectNode();
        if(google){
            url=endpoint+o.model+(stream==null?":generateContent":":streamGenerateContent?alt=sse");
            if(!prompt.isBlank())body.putObject("systemInstruction").putArray("parts").addObject().put("text",prompt);
            var parts=body.putArray("contents").addObject().put("role","user").putArray("parts");
            parts.addObject().put("text",input);
            if(file!=null&&file.binary())parts.addObject().putObject("inlineData")
                    .put("mimeType",file.mime()).put("data",Base64.getEncoder().encodeToString(file.bytes()));
            var config=body.putObject("generationConfig").put("maxOutputTokens",o.limit);
            if(o.minimal&&o.model.equals(DEFAULT_MODEL))config.putObject("thinkingConfig").put("thinkingLevel","MINIMAL");
            if(o.structured&&scene.schema!=null)config.put("responseMimeType","application/json").set("responseJsonSchema",scene.schema);
        }else{
            if(file!=null&&file.binary())throw AiErrors.file();
            url=base.replaceAll("/+$","")+"/chat/completions";
            body.put("model",o.model).put("temperature",scene==AiScene.CHAT?.7:.2).put("max_tokens",o.limit).put("stream",stream!=null);
            var messages=body.putArray("messages");
            messages.addObject().put("role","system").put("content",prompt);
            messages.addObject().put("role","user").put("content",input);
        }
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(o.seconds);
        var expired=new AtomicBoolean(false);
        try{
            var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(o.seconds))
                    .header(google?"x-goog-api-key":"Authorization",google?key:"Bearer "+key)
                    .header("Content-Type","application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(body))).build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofInputStream());
            try(InputStream in=response.body()){
                var task=closeAtDeadline(in,end,expired);
                Thread owner=Thread.currentThread();
                var stop=DEADLINE.scheduleWithFixedDelay(()->{if(owner.isInterrupted())close(in);},120,120,TimeUnit.MILLISECONDS);
                try{
                    int status=response.statusCode();
                    if(status!=200)throw AiErrors.http(status,new String(in.readNBytes(4096),StandardCharsets.UTF_8));
                    var state=new Response(google,stream,key);
                    if(stream==null){
                        byte[] bytes=in.readNBytes(MAX_BYTES+1);
                        if(bytes.length>MAX_BYTES)throw AiErrors.invalid();
                        state.read(JSON.readTree(bytes));
                    }else{
                        var reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8));
                        String line;int size=0;
                        while((line=reader.readLine())!=null){
                            if((size+=line.length())>MAX_BYTES)throw AiErrors.invalid();
                            if(!line.startsWith("data:"))continue;
                            String value=line.substring(5).trim();
                            if("[DONE]".equals(value)){if(!google)state.finished=true;break;}
                            if(!value.isEmpty())state.read(JSON.readTree(value));
                        }
                    }
                    if(expired.get())throw AiErrors.timeout();
                    if(!state.finished||state.text.toString().isBlank())throw AiErrors.invalid();
                    return new Reply(state.text.toString(),state.usage,status);
                }finally{task.cancel(false);stop.cancel(false);}
            }
        }catch(InterruptedException ex){Thread.currentThread().interrupt();throw AiErrors.stopped();}
        catch(HttpTimeoutException e){throw AiErrors.timeout();}
        catch(com.fasterxml.jackson.core.JsonProcessingException e){throw AiErrors.invalid();}
        catch(IOException e){
            if(Thread.currentThread().isInterrupted())throw AiErrors.stopped();
            throw expired.get()?AiErrors.timeout():AiErrors.network();
        }catch(IllegalArgumentException e){throw AiErrors.unavailable();}
    }
    // HttpClient completes ofInputStream() as soon as headers arrive. Bound the body read too.
    static ScheduledFuture<?> closeAtDeadline(InputStream in,long end,AtomicBoolean expired){
        return DEADLINE.schedule(()->{expired.set(true);close(in);},Math.max(0,end-System.nanoTime()),TimeUnit.NANOSECONDS);
    }
    private static void close(InputStream in){try{in.close();}catch(IOException ignored){}}
    private static final class Response {
        final boolean google;
        final Consumer<String> stream;
        final String key;
        final StringBuilder text=new StringBuilder();
        boolean finished;
        Usage usage;
        Response(boolean google,Consumer<String> stream,String key){this.google=google;this.stream=stream;this.key=key;}
        void read(JsonNode root){
            if(root==null||!root.isObject()||root.has("error"))throw AiErrors.invalid();
            var meta=root.path(google?"usageMetadata":"usage");
            if(meta.isObject())usage=usage(meta,google);
            if(root.path("promptFeedback").hasNonNull("blockReason"))throw AiErrors.blocked();
            var first=root.path(google?"candidates":"choices").path(0);
            String reason=first.path(google?"finishReason":"finish_reason").asText("");
            if(!reason.isEmpty()){
                if(Set.of("SAFETY","RECITATION","BLOCKLIST","PROHIBITED_CONTENT","content_filter").contains(reason))throw AiErrors.blocked();
                if(!"STOP".equalsIgnoreCase(reason))throw AiErrors.invalid();
                finished=true;
            }
            if(google){
                for(var part:first.path("content").path("parts")){
                    if(part.has("functionCall")||part.has("executableCode"))throw AiErrors.invalid();
                    if(!part.path("thought").asBoolean(false))append(part.path("text").asText(""));
                }
            }else{
                append(first.path(stream==null?"message":"delta").path("content").asText(""));
                if(stream==null&&!first.isMissingNode())finished=true;
            }
        }
        void append(String s){
            if(s.isEmpty())return;
            if(Thread.currentThread().isInterrupted())throw AiErrors.stopped();
            text.append(s);
            if(key.length()>=8&&text.indexOf(key)>=0)throw AiErrors.invalid();
            if(stream!=null)stream.accept(s);
        }
    }
}
