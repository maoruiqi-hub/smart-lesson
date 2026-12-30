package com.smartcourse.backend.controller;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.service.AiChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.*;
import org.springframework.security.core.context.SecurityContextHolder;
import com.smartcourse.backend.common.BusinessException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "AI 助理")
@RestController
@RequestMapping("/api/ai")
public class AiChatController {

    private final ExecutorService workers=new ThreadPoolExecutor(0,8,30L,TimeUnit.SECONDS,
            new SynchronousQueue<>(),r->{var t=new Thread(r,"ai-chat");t.setDaemon(true);return t;});
    @jakarta.annotation.PreDestroy
    public void close(){workers.shutdownNow();}

    private final AiChatService aiChatService;

    public AiChatController(AiChatService aiChatService) {
        this.aiChatService = aiChatService;
    }

    @Operation(summary = "AI 聊天")
    @PostMapping("/chat")
    public ApiResponse<Map<String, String>> chat(@RequestBody Map<String, String> request) {
        String message = request.get("message");
        String context = request.get("context");
        if (message == null || message.isBlank()) {
            throw new com.smartcourse.backend.common.BusinessException(400, "消息不能为空");
        }
        String reply = aiChatService.chat(message.trim(), context);
        return ApiResponse.success(Map.of("reply", reply));
    }

    @Operation(summary = "AI 流式聊天")
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestBody Map<String, String> request) {
        String message = request.get("message");
        String context = request.get("context");
        if (message == null || message.isBlank()) {
            throw new com.smartcourse.backend.common.BusinessException(400, "消息不能为空");
        }

        SseEmitter emitter = new SseEmitter(Math.max(60L,aiChatService.timeout()+5L)*1000);
        var security=SecurityContextHolder.getContext();
        var work=new FutureTask<Void>(() -> {
            SecurityContextHolder.setContext(security);
            try {
                aiChatService.chatStream(message.trim(), context, chunk -> {
                    try {
                        emitter.send(SseEmitter.event().name("message").data(chunk));
                    } catch (IOException e) {
                        throw new IllegalStateException("AI 流式响应发送失败", e);
                    }
                });
                emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                emitter.complete();
            } catch (Exception e) {
                if(!Thread.currentThread().isInterrupted()){
                    String detail=e instanceof BusinessException b?b.getMessage():"回复中断，请稍后再试。";
                    try{emitter.send(SseEmitter.event().name("error").data(detail));}
                    catch(IOException|IllegalStateException ignored){/* disconnected */}
                    emitter.complete();
                }
            }finally{SecurityContextHolder.clearContext();}
            return null;
        });
        emitter.onTimeout(()->work.cancel(true));
        emitter.onError(error->work.cancel(true));
        emitter.onCompletion(()->work.cancel(true));
        try{workers.execute(work);}
        catch(RejectedExecutionException ex){throw new BusinessException(429,"对话较多，请稍后再试。");}
        return emitter;
    }
}
