package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartcourse.backend.common.BusinessException;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

/** One bounded Responses request. No tools, automatic retries, remote file URLs, or model substitution. */
final class DeepSeekClient {
    static final String MODEL="deepseek-flash";
    static final String API="https://api.deepseek.com/v1";
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    // This demo uses at most 100 local requests, independently of the online grant.
    // Persist before dispatch. Unreadable ledgers fail closed.
    private static synchronized void reserve(){
        var path=java.nio.file.Path.of(".wenshu-flash-calls");
        try(var channel=java.nio.channels.FileChannel.open(path,java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.WRITE,java.nio.file.StandardOpenOption.APPEND,
                java.nio.file.LinkOption.NOFOLLOW_LINKS); var lock=channel.lock()){
            if(channel.size()>=100)throw new BusinessException(429,"本机演示额度已用完，请联系课程负责人。");
            if(channel.write(java.nio.ByteBuffer.wrap(new byte[]{1}))!=1)throw new IOException();
            channel.force(true);
        }catch(IOException e){throw AiErrors.unavailable();}
    }

    static String endpoint(String base){
        try{
            URI u=URI.create(base.replaceAll("/+$",""));
            if(u.getHost()!=null && u.getUserInfo()==null && u.getQuery()==null && u.getFragment()==null
                && ("https".equals(u.getScheme()) || ("http".equals(u.getScheme()) && "127.0.0.1".equals(u.getHost()))))
                return u.toString();
        }catch(IllegalArgumentException ignored){}
        throw new BusinessException(400,"课程模型地址无效，请联系部署人员");
    }

    private static JsonNode send(String key,HttpRequest.Builder request) {
        var httpRequest=request.header("Authorization","Bearer "+key).build();
        long end=System.nanoTime()+httpRequest.timeout().orElseThrow().toNanos();
        var expired=new AtomicBoolean();
        try{
            var res=HTTP.send(httpRequest,HttpResponse.BodyHandlers.ofInputStream());
            try(var in=res.body()){
                if(res.statusCode()!=200)throw AiErrors.http(res.statusCode(),"");
                var deadline=DirectModelClient.closeAtDeadline(in,end,expired);
                try{
                    var raw=in.readNBytes(DirectModelClient.MAX_BYTES+1);
                    if(expired.get() || System.nanoTime()-end>=0)throw AiErrors.timeout();
                    if(raw.length>DirectModelClient.MAX_BYTES)throw AiErrors.invalid();
                    return DirectModelClient.JSON.readTree(raw);
                }finally{deadline.cancel(false);}
            }
        }catch(HttpTimeoutException e){throw AiErrors.timeout();}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw AiErrors.stopped();}
        catch(com.fasterxml.jackson.core.JsonProcessingException e){throw AiErrors.invalid();}
        catch(IOException e){
            if(Thread.currentThread().isInterrupted())throw AiErrors.stopped();
            throw expired.get()?AiErrors.timeout():AiErrors.network();
        }
    }
    static void check(String base,String key){
        var data=send(key,HttpRequest.newBuilder(URI.create(endpoint(base)+"/models/"+MODEL))
                .timeout(Duration.ofSeconds(8)).GET());
        if(data==null||!MODEL.equals(data.path("id").asText()))throw AiErrors.unavailable();
    }

    private static void closeObjects(JsonNode schema){
        if(schema.has("properties")){
            ((com.fasterxml.jackson.databind.node.ObjectNode)schema).put("additionalProperties",false);
            schema.path("properties").forEach(DeepSeekClient::closeObjects);
        }
        if(schema.has("items"))closeObjects(schema.path("items"));
    }

    static JsonNode requestBody(AiScene scene,String prompt,String input,int limit){
        var body=DirectModelClient.JSON.createObjectNode().put("model",MODEL).put("store",false)
                .put("instructions",prompt).put("input",input).put("max_output_tokens",Math.min(4096,Math.max(2048,limit)));
        body.putObject("reasoning").put("effort","none");
        if(scene!=AiScene.CHAT){
            // Responses requires JSON in an input message even when the instructions already mention it.
            body.put("input","按要求只返回一个 JSON 对象。以下是待处理材料：\n"+input);
            var format=body.putObject("text").putObject("format");
            if(scene==AiScene.GRAPH){
                var schema=(com.fasterxml.jackson.databind.node.ObjectNode)scene.schema.deepCopy();
                schema.put("additionalProperties",false);
                for(String list:new String[]{"nodes","edges"})
                    ((com.fasterxml.jackson.databind.node.ObjectNode)schema.at("/properties/"+list+"/items"))
                        .put("additionalProperties",false);
                var node=schema.at("/properties/nodes/items/properties");
                var edge=schema.at("/properties/edges/items/properties");
                ((com.fasterxml.jackson.databind.node.ObjectNode)edge.get("weight")).put("minimum",1).put("maximum",100);
                ((com.fasterxml.jackson.databind.node.ObjectNode)edge.get("relationType")).putArray("enum")
                    .add("PREREQUISITE").add("RELATED").add("CONTAINS");
                if(prompt.startsWith("从本次材料正文提取课程知识点")){
                    ((com.fasterxml.jackson.databind.node.ObjectNode)node.get("level")).putArray("enum").add(0);
                    ((com.fasterxml.jackson.databind.node.ObjectNode)node.get("parentCode")).put("type","null");
                }
                format.put("type","json_schema").put("name","course_graph").put("strict",true).set("schema",schema);
            }else if((scene==AiScene.HOMEWORK || scene==AiScene.EXAM) && prompt.contains("仅输出符合以下结构的 JSON ")){
                var schema=(com.fasterxml.jackson.databind.node.ObjectNode)scene.schema.deepCopy();
                if(prompt.contains("必须在顶层 teacherReply"))
                    ((com.fasterxml.jackson.databind.node.ArrayNode)schema.path("required")).add("teacherReply");
                else ((com.fasterxml.jackson.databind.node.ObjectNode)schema.path("properties")).remove("teacherReply");
                closeObjects(schema);
                format.put("type","json_schema").put("name","course_grading").put("strict",true).set("schema",schema);
            }else format.put("type","json_object");
        }
        return body;
    }

    static DirectModelClient.Reply generate(String base,String key,AiScene scene,String prompt,String input,int seconds,int limit){
        return generate(base,key,scene,prompt,input,seconds,limit,null);
    }

    static JsonNode withAttachment(JsonNode request,AiScene scene,AiDocuments.FileInput file){
        if(file==null || !file.binary())return request;
        if(scene!=AiScene.HOMEWORK || !java.util.Set.of("image/png","image/jpeg").contains(file.mime())
                || file.bytes().length>2*1024*1024)throw AiErrors.file();
        var body=(com.fasterxml.jackson.databind.node.ObjectNode)request;
        String text=body.path("input").asText();
        var content=body.putArray("input").addObject().put("role","user").putArray("content");
        content.addObject().put("type","input_text").put("text",text);
        content.addObject().put("type","input_image").put("image_url",
            "data:"+file.mime()+";base64,"+java.util.Base64.getEncoder().encodeToString(file.bytes()));
        return body;
    }

    static DirectModelClient.Reply generate(String base,String key,AiScene scene,String prompt,String input,int seconds,int limit,AiDocuments.FileInput file){
        var body=withAttachment(requestBody(scene,prompt,input,limit),scene,file);
        if(API.equals(base))reserve();
        var data=send(key,HttpRequest.newBuilder(URI.create(endpoint(base)+"/responses"))
                .timeout(Duration.ofSeconds(seconds)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(),StandardCharsets.UTF_8)));
        if(data==null||!"completed".equals(data.path("status").asText())||data.hasNonNull("error"))throw AiErrors.invalid();
        String model=data.path("model").asText();
        if(!model.equals(MODEL)&&!model.startsWith(MODEL+"-"))throw AiErrors.invalid();
        var text=new StringBuilder();
        for(var item:data.path("output")){
            if(!"message".equals(item.path("type").asText()))continue;
            for(var piece:item.path("content")){
                if("refusal".equals(piece.path("type").asText()))throw AiErrors.blocked();
                if("output_text".equals(piece.path("type").asText()))text.append(piece.path("text").asText(""));
            }
        }
        var usage=data.path("usage");
        return new DirectModelClient.Reply(text.toString(), new DirectModelClient.Usage(
            DirectModelClient.number(usage,"input_tokens"),DirectModelClient.number(usage,"output_tokens"),
            DirectModelClient.number(usage.path("output_tokens_details"),"reasoning_tokens"),
            DirectModelClient.number(usage,"total_tokens")),200);
    }
}
