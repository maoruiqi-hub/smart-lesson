package com.neu.CoursePlatform.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CompletableFuture;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@Component
public class ExternalAiClient {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ObjectMapper json;
    private final String url, key, model;

    public ExternalAiClient(ObjectMapper json,
            @Value("${ai.external.base-url}") String base,
            @Value("${ai.external.api-key}") String key,
            @Value("${ai.external.model}") String model) {
        this.json=json;
        this.url=base.strip().replaceFirst("/+$","")+"/chat/completions";
        this.key=key.strip();
        this.model=model;
    }

    // Empty means deliberately offline. A configured provider failure must never look like success.
    public Optional<String> complete(String instruction, String input) {
        if (key.isBlank()) return Optional.empty();
        CompletableFuture<HttpResponse<String>> pending=null;
        try {
            var body=Map.of("model",model,"stream",false,"messages",List.of(
                    Map.of("role","system","content",instruction),Map.of("role","user","content",input)));
            var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                    .header("Authorization","Bearer "+key).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
            pending=http.sendAsync(request,HttpResponse.BodyHandlers.ofString());
            var response=pending.get(16,TimeUnit.SECONDS);
            if (response.statusCode()==200) {
                var root=json.readTree(response.body());
                var choice=root.path("choices").path(0);
                var text=choice.path("message").path("content");
                if (!root.hasNonNull("error") && "stop".equals(choice.path("finish_reason").asText("stop"))
                        && !choice.path("message").hasNonNull("refusal")
                        && text.isTextual() && !text.asText().isBlank() && text.asText().length()<=4000)
                    return Optional.of(text.asText().strip());
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Upstream errors can contain private prompts or credentials.
        }
        if (pending!=null) pending.cancel(true);
        throw new ResponseStatusException(BAD_GATEWAY,"导师暂时无法回复，请稍后重试");
    }
}
