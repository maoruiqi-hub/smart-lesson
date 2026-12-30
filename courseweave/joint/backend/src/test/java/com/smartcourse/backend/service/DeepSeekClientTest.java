package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class DeepSeekClientTest {
    @Test void timeoutIncludesStalledBodyAfterHeadersWithoutRetry() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var calls=new AtomicInteger();
        var release=new java.util.concurrent.CountDownLatch(1);
        server.createContext("/responses",x->{
            calls.incrementAndGet();
            x.getRequestBody().readAllBytes();
            x.sendResponseHeaders(200,0);
            try(var out=x.getResponseBody()){
                out.write('{');
                out.flush();
                release.await(4,java.util.concurrent.TimeUnit.SECONDS);
            }catch(InterruptedException ex){Thread.currentThread().interrupt();}
        });
        server.start();
        try{
            var base="http://127.0.0.1:"+server.getAddress().getPort();
            long start=System.nanoTime();
            assertThatThrownBy(()->DeepSeekClient.generate(base,"test-only",AiScene.CHAT,"system","chat",1,1200))
                    .isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getCode()).isEqualTo(504));
            assertThat(java.time.Duration.ofNanos(System.nanoTime()-start)).isLessThan(java.time.Duration.ofSeconds(3));
            assertThat(calls.get()).isEqualTo(1);
        }finally{release.countDown();server.stop(0);}
    }

    @Test void allowOneInlineImageOnlyForHomework(){
        var image=new AiDocuments.FileInput(null,"demo.png","image/png",new byte[]{1,2,3},"",true,java.util.List.of(),true);
        var req=DeepSeekClient.requestBody(AiScene.HOMEWORK,"system","作业",9000);
        assertThat(req.path("max_output_tokens").asInt()).isEqualTo(4096);
        assertThatThrownBy(()->DeepSeekClient.withAttachment(req,AiScene.CHAT,image)).isInstanceOf(BusinessException.class);
        var body=DeepSeekClient.withAttachment(req,AiScene.HOMEWORK,image);
        assertThat(body.at("/input/0/content/1/image_url").asText()).isEqualTo("data:image/png;base64,AQID");
        assertThat(body.at("/input/0/content/0/text").asText()).contains("作业");
    }

    @Test void onlyRequestedModelAndStructuredInputWithoutStorageOrRetries() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var calls=new AtomicInteger();
        var body=new AtomicReference<String>();
        server.createContext("/v1/models/deepseek-flash",x->{
            var data="{\"id\":\"deepseek-flash\"}".getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200,data.length);
            try(var out=x.getResponseBody()){out.write(data);}
        });
        server.createContext("/v1/responses",x->{
            body.set(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            var data="""
                {"status":"completed","model":"deepseek-flash","usage":{"input_tokens":123,"output_tokens":4,"total_tokens":127},
                 "output":[{"type":"reasoning"},{"type":"message","content":[{"type":"output_text","text":"{}"}]}]}
                """.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(calls.incrementAndGet()==1?200:429,data.length);
            try(var out=x.getResponseBody()){out.write(data);}
        });
        server.start();
        try{
            String base="http://127.0.0.1:"+server.getAddress().getPort()+"/v1";
            DeepSeekClient.check(base,"test-only");
            assertThat(calls.get()).isEqualTo(0);
            var result=DeepSeekClient.generate(base,"test-only",AiScene.PAPER,"system","questions",5,3072);
            var sent=AiOutput.object(body.get());
            assertThat(sent.path("model").asText()).isEqualTo("deepseek-flash");
            assertThat(sent.path("input").asText()).contains("JSON","questions");
            assertThat(sent.path("store").asBoolean(true)).isFalse();
            assertThat(sent.at("/text/format/type").asText()).isEqualTo("json_object");
            assertThat(result.text()).isEqualTo("{}");
            assertThat(result.usage().total()).isEqualTo(127);
            assertThatThrownBy(()->DeepSeekClient.generate(base,"test-only",AiScene.CHAT,"system","chat",5,1200))
                .isInstanceOf(BusinessException.class);
            assertThat(calls.get()).isEqualTo(2);
            assertThat(AiOutput.object(body.get()).has("text")).isFalse();
        }finally{server.stop(0);}
    }
}
