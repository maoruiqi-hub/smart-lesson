package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.ai.ExternalAiClient;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

class ExternalAiClientTest {
    @Test void offlineAndChatContract() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var auth=new AtomicReference<String>();
        var body=new AtomicReference<String>();
        var status=new AtomicInteger(200);
        var content=new AtomicReference<>("""
                {"choices":[{"message":{"content":"逐步推导"}}]}
                """);
        server.createContext("/v1/chat/completions",exchange->{
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(exchange.getRequestBody().readAllBytes()));
            byte[] data=content.get().getBytes();
            exchange.sendResponseHeaders(status.get(),data.length);
            try(var out=exchange.getResponseBody()){out.write(data);}
        });
        server.start();
        try {
            var json=new ObjectMapper();
            String url="http://127.0.0.1:"+server.getAddress().getPort()+"/v1///";
            assertThat(new ExternalAiClient(json,url," ","demo").complete("system","question")).isEmpty();
            assertThat(body.get()).isNull();
            var client=new ExternalAiClient(json,url,"test-token","demo");
            assertThat(client.complete("system","question")).contains("逐步推导");
            assertThat(auth.get()).isEqualTo("Bearer test-token");
            var sent=json.readTree(body.get());
            assertThat(sent.path("model").asText()).isEqualTo("demo");
            assertThat(sent.path("stream").asBoolean(true)).isFalse();
            assertThat(sent.at("/messages/0/role").asText()).isEqualTo("system");
            assertThat(sent.at("/messages/1/content").asText()).isEqualTo("question");
            for(int code:new int[]{429,500,200}) {
                status.set(code);
                if(code==200)content.set("{}");
                assertThatThrownBy(()->client.complete("x","y")).isInstanceOf(ResponseStatusException.class)
                        .hasMessageNotContaining("test-token");
            }
            content.set("""
                    {"choices":[{"finish_reason":"length","message":{"content":"截断"}}]}
                    """);
            assertThatThrownBy(()->client.complete("x","y")).isInstanceOf(ResponseStatusException.class);
        } finally {server.stop(0);}
    }
}
