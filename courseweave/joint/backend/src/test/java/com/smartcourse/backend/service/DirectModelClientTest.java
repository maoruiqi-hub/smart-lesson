package com.smartcourse.backend.service;
import com.smartcourse.backend.common.BusinessException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.*;
import com.smartcourse.backend.repository.AiResultRepository;
import com.smartcourse.backend.entity.*;
import java.net.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.math.BigDecimal;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DirectModelClientTest {
    private static final String CREDENTIAL="loopback-fixture";
    private HttpServer server;
    private DirectModelClient client;
    private MockEnvironment env;
    private AiRouter router;
    private final AtomicInteger requests=new AtomicInteger();
    private final CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
    private volatile String path,header,body,auth;
    private volatile int status=200;
    private volatile boolean pause;
    private volatile String answer="""
        {"candidates":[{"content":{"parts":[{"thought":true,"text":"private"},{"text":"O"},{"text":"K"}]},"finishReason":"STOP"}],
        "usageMetadata":{"promptTokenCount":6,"candidatesTokenCount":2,"totalTokenCount":8}}
        """;
    @BeforeEach void start() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",ex->{
            try(ex){
                requests.incrementAndGet();
                path=ex.getRequestURI().toString();
                header=ex.getRequestHeaders().getFirst("x-goog-api-key");
                auth=ex.getRequestHeaders().getFirst("Authorization");
                body=new String(ex.getRequestBody().readAllBytes(),UTF_8);
                started.countDown();
                if(pause)try{release.await(4,TimeUnit.SECONDS);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}
                byte[] data=answer.getBytes(UTF_8);
                ex.sendResponseHeaders(status,data.length);
                for(byte next:data){ex.getResponseBody().write(next);ex.getResponseBody().flush();}
            }
        });
        server.start();
        String base="http://127.0.0.1:"+server.getAddress().getPort();
        client=new DirectModelClient(URI.create(base+"/v1beta/models/"));
        env=new MockEnvironment().withProperty("ai.base-url",base+"/v1").withProperty("dify.base-url",base+"/v1")
                .withProperty("ai.provider","GEMINI").withProperty("ai.per-user-minute","20")
                .withProperty("ai.gemini.api-key",CREDENTIAL);
        router=new AiRouter(env,TestAiRouter.access(),new DifyGatewayService(),client);
    }
    @AfterEach void stop(){release.countDown();server.stop(0);RequestContextHolder.resetRequestAttributes();}
    @Test void requestAndUsage() throws Exception {
        var result=client.generate(true,"",CREDENTIAL,new DirectModelClient.Options(DirectModelClient.DEFAULT_MODEL,96,3,true,true),
                AiScene.EXAM,"规则","答案",null,null);
        assertThat(path).isEqualTo("/v1beta/models/gemini-3.1-flash-lite:generateContent");
        assertThat(header).isEqualTo(CREDENTIAL);assertThat(auth).isNull();
        assertThat(body).doesNotContain(CREDENTIAL);
        var json=DirectModelClient.JSON.readTree(body);
        assertThat(json.at("/systemInstruction/parts/0/text").asText()).isEqualTo("规则");
        assertThat(json.at("/contents/0/parts/0/text").asText()).isEqualTo("答案");
        assertThat(json.at("/generationConfig/maxOutputTokens").asInt()).isEqualTo(96);
        assertThat(json.at("/generationConfig/thinkingConfig/thinkingLevel").asText()).isEqualTo("MINIMAL");
        assertThat(json.at("/generationConfig/responseJsonSchema/properties/questions/items/properties/questionId/type").asText()).isEqualTo("integer");
        assertThat(result.text()).isEqualTo("OK");assertThat(result.usage()).isEqualTo(new DirectModelClient.Usage(6,2,null,8));
    }
    @Test void splitChinese() {
        answer="data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"你好\"}]}}]}\n\n"+
               "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\" 世界\"}]},\"finishReason\":\"STOP\"}]}\n\n";
        var out=new ArrayList<String>();
        assertThat(router.generate(AiScene.CHAT,"system","question",null,out::add)).isEqualTo("你好 世界");
        assertThat(path).endsWith(":streamGenerateContent?alt=sse");
        assertThat(out).containsExactly("你好"," 世界");
    }
    @Test void switchProviderAndDisable(){
        env.setProperty("ai.scenes.chat.provider","SILICONFLOW");
        env.setProperty("ai.api-key",CREDENTIAL);
        env.setProperty("ai.scenes.chat.model","local-chat");
        answer="{\"choices\":[{\"message\":{\"content\":\"reply\"}}]}";
        assertThat(router.generate(AiScene.CHAT,"prompt","input")).isEqualTo("reply");
        assertThat(auth).isEqualTo("Bearer "+CREDENTIAL);assertThat(path).isEqualTo("/v1/chat/completions");
        assertThat(body).contains("messages","local-chat","max_tokens","prompt","input");
        assertThat(router.provider(AiScene.EXAM)).isEqualTo(AiRouter.Provider.GEMINI);
        env.setProperty("ai.gemini.api-key","");
        env.setProperty("GOOGLE_API_KEY",CREDENTIAL);
        assertThatThrownBy(()->router.generate(AiScene.EXAM,"p","x")).isInstanceOf(BusinessException.class);
        env.setProperty("ai.provider","DISABLED");
        assertThatThrownBy(()->router.generate(AiScene.CHAT,"p","x")).isInstanceOf(BusinessException.class);
        assertThat(requests.get()).isEqualTo(1);
    }
    @ParameterizedTest @EnumSource(AiScene.class)
    void difyContract(AiScene scene) {
        env.setProperty("ai.provider","DIFY");env.setProperty(scene==AiScene.CHAT?"dify.api-key":"dify."+scene.workflow+"-workflow-key",CREDENTIAL);
        answer=scene==AiScene.CHAT?"{\"answer\":\"OK\"}":"{\"data\":{\"status\":\"succeeded\",\"outputs\":{\"text\":\"OK\"}}}";
        assertThat(router.generate(scene,"prompt","data")).isEqualTo("OK");
        assertThat(path).endsWith(scene==AiScene.CHAT?"/chat-messages":"/workflows/run");
        assertThat(auth).isEqualTo("Bearer "+CREDENTIAL);
        assertThat(body).contains("prompt","data","blocking");
        if(scene!=AiScene.CHAT)assertThat(body).contains("system_prompt",scene.variable);
    }
    @Test void multipart(@TempDir Path root) throws Exception {
        answer="{\"id\":\"local-id\"}";var file=Files.writeString(root.resolve("input.txt"),"文字");
        assertThat(new DifyGatewayService().uploadFile(env.getProperty("dify.base-url"),CREDENTIAL,file,"input.txt","teacher")).isEqualTo("local-id");
        assertThat(path).endsWith("/files/upload");assertThat(body).contains("input.txt","文字","teacher","name=\"file\"");
    }
    @ParameterizedTest @ValueSource(ints={400,401,403,404,429,500,503})
    void safeError(int code) {
        status=code;answer=CREDENTIAL;
        var logger=(ch.qos.logback.classic.Logger)org.slf4j.LoggerFactory.getLogger(AiRouter.class);
        var log=new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        log.start();logger.addAppender(log);
        try{
            assertThatThrownBy(()->router.generate(AiScene.CHAT,"p","private-work")).isInstanceOf(BusinessException.class)
                .hasMessageContaining("HTTP "+code).hasMessageNotContaining(CREDENTIAL);
            assertThat(log.list).isNotEmpty().allSatisfy(e->assertThat(e.getFormattedMessage()).doesNotContain(CREDENTIAL,"private-work"));
        }finally{logger.detachAppender(log);}
        assertThat(requests.get()).isEqualTo(1);
    }
    @Test void timeout(){
        pause=true;env.setProperty("ai.scenes.chat.timeout-seconds","1");
        assertThatThrownBy(()->router.generate(AiScene.CHAT,"p","q")).hasMessageContaining("超时");
        assertThat(requests.get()).isOne();
    }
    @Test void cancelAndRemove() throws Exception {
        pause=true;var error=new AtomicReference<Throwable>();
        var thread=new Thread(()->{try{router.generate(AiScene.CHAT,"p","q",null,s->{});}catch(Throwable ex){error.set(ex);}});
        thread.start();assertThat(started.await(3,TimeUnit.SECONDS)).isTrue();thread.interrupt();thread.join(2500);
        assertThat(thread.isAlive()).isFalse();assertThat(error.get()).isInstanceOf(BusinessException.class);
        pause=false;release.countDown();
        assertThat(router.generate(AiScene.CHAT,"p","q")).isEqualTo("OK");
    }
    @Test void concurrentAndRate() throws Exception {
        env.setProperty("ai.per-user-minute","1");pause=true;
        var work=CompletableFuture.supplyAsync(()->router.generate(AiScene.CHAT,"p","q"));
        assertThat(started.await(3,TimeUnit.SECONDS)).isTrue();
        assertThatThrownBy(()->router.generate(AiScene.CHAT,"p","q",null,s->{})).hasMessageContaining("正在生成");
        release.countDown();assertThat(work.get(4,TimeUnit.SECONDS)).isEqualTo("OK");
        assertThatThrownBy(()->router.generate(AiScene.EXAM,"p","q")).hasMessageContaining("上限");
        assertThat(requests.get()).isOne();
    }
    @ParameterizedTest @ValueSource(strings={"{}","{\"candidates\":[]}","{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",
        "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"partial\"}]},\"finishReason\":\"MAX_TOKENS\"}]}","{"})
    void invalidContent(String raw){
        answer=raw;assertThatThrownBy(()->router.generate(AiScene.CHAT,"p","q")).isInstanceOf(BusinessException.class);
    }
    @ParameterizedTest @ValueSource(strings={"{}","{\"score\":\"1\"}","{\"score\":-1}","{\"score\":11}","{\"score\":0.111}","{\"score\":2,\"score\":3}"})
    void invalidScore(String json){
        assertThatThrownBy(()->AiOutput.score(AiOutput.object(json),"score",BigDecimal.TEN)).isInstanceOf(BusinessException.class);
    }
    @Test void savedReadAndExplicitRegeneration(){
        var repo=mock(AiResultRepository.class);var service=new AiSuggestions(repo,TestAiRouter.access());
        var row=new AtomicReference<AiResult>();
        when(repo.save(any())).thenAnswer(inv->{row.set(inv.getArgument(0));return row.get();});
        when(repo.findFirstByClassIdAndStudentIdAndResultTypeAndTargetTypeAndTargetIdAndStatusOrderByIdDesc(
                1L,2L,"ADVICE_HOMEWORK","OWNER_1",3L,"SUCCEEDED")).thenAnswer(inv->Optional.ofNullable(row.get()));
        var count=new AtomicInteger();var req=new MockHttpServletRequest();req.setMethod("GET");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        java.util.function.Supplier<Map<String,Object>> run=()->service.resolve(AiScene.HOMEWORK,1L,2L,3L,"v1",()->Map.of("score",count.incrementAndGet()));
        assertThat(run.get()).isEmpty();req.setMethod("POST");assertThat(run.get()).containsEntry("score",1);
        assertThat(run.get()).containsEntry("score",1);req.setMethod("GET");assertThat(run.get()).containsEntry("score",1);
        req.addParameter("regenerate","true");assertThat(run.get()).containsEntry("score",1);
        req.setMethod("POST");assertThat(run.get()).containsEntry("score",2);
        req.setMethod("GET");assertThat(service.resolve(AiScene.HOMEWORK,1L,5L,3L,"v1",()->{throw new AssertionError();})).isEmpty();
    }
    @Test void documents() throws Exception {
        var out=new ByteArrayOutputStream();
        try(var doc=new PDDocument()){
            var page=new PDPage();doc.addPage(page);
            try(var stream=new PDPageContentStream(doc,page)){
                stream.beginText();stream.setFont(PDType1Font.HELVETICA,12);stream.showText("Python file");stream.endText();
            }
            doc.save(out);
        }
        assertThat(AiDocuments.parse(null,"work.pdf",out.toByteArray()).text()).contains("Python file");
        out.reset();
        try(var doc=new XWPFDocument()){
            doc.createParagraph().createRun().setText("报告文字");doc.write(out);
        }
        var word=AiDocuments.parse(null,"work.docx",out.toByteArray());
        assertThat(word.text()).contains("报告文字");assertThat(word.binary()).isFalse();
        router.generate(AiScene.HOMEWORK,"p",word.text(),word,null);
        assertThat(body).contains("报告文字").doesNotContain("inlineData","work.docx");
        out.reset();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2,3,1),"png",out);
        router.generate(AiScene.HOMEWORK,"p","test",AiDocuments.parse(null,"work.png",out.toByteArray()),null);
        assertThat(body).contains("inlineData","image/png",Base64.getEncoder().encodeToString(out.toByteArray()));
        var sub=new TaskSubmission();sub.setStudentId(3L);sub.setSubmitFileName("work.png");sub.setSubmitFileUrl("/uploads/users/4/2026/02/file.png");
        assertThatThrownBy(()->AiDocuments.load(".",sub)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->AiDocuments.parse(null,"work.pdf",out.toByteArray())).isInstanceOf(BusinessException.class);
    }
    @Test void unknownIds(){
        var data=AiOutput.object("{\"resources\":[{\"resourceId\":11,\"reason\":\"x\"}]}");
        assertThatThrownBy(()->AiLearningRecommendationService.checked(data,"resources","resourceId",Map.of())).isInstanceOf(BusinessException.class);
        var graph=AiOutput.object("{\"nodes\":[{\"name\":\"p\",\"level\":1,\"code\":\"P\",\"description\":\"\",\"knowledgeNodeId\":-7}],\"edges\":[]}");
        assertThatThrownBy(()->AiOutput.draft(graph,true)).isInstanceOf(BusinessException.class);
    }

    @ParameterizedTest
    @ValueSource(strings={"[{\"questionId\":999,\"questionScore\":5}]",
        "[{\"questionId\":1,\"questionScore\":5},{\"questionId\":1,\"questionScore\":5}]",
        "[{\"questionId\":1,\"questionScore\":0}]"})
    void paperMustRejectInvalidRows(String rows){
        var question=new Question();question.setId(1L);
        var raw=AiOutput.object("{\"questions\":"+rows+"}");
        assertThatThrownBy(()->AiPaperGenerateService.parseSelectedQuestions(raw,List.of(question)))
                .isInstanceOf(BusinessException.class);
    }
    @Test void perSceneAndDailyCap(){
        env.setProperty("ai.daily-limit","1");
        env.setProperty("ai.scenes.graph.model","test-model");
        env.setProperty("ai.scenes.graph.max-output-tokens","120");
        env.setProperty("ai.scenes.graph.max-input-chars","3");
        assertThatThrownBy(()->router.generate(AiScene.GRAPH,"p","long")).isInstanceOf(BusinessException.class);
        router.generate(AiScene.GRAPH,"p","q");
        assertThat(path).endsWith("test-model:generateContent");
        assertThat(body).contains("\"maxOutputTokens\":120").doesNotContain("thinkingConfig");
        assertThatThrownBy(()->router.generate(AiScene.CHAT,"p","q")).hasMessageContaining("上限");
        assertThat(router.calls()).containsEntry(AiScene.GRAPH,1);assertThat(requests.get()).isOne();
    }
    @Test void graphCannotLoopOrReferenceUnknownNode(){
        var raw=AiOutput.object("""
            {"nodes":[{"name":"A","level":1,"code":"a","parentCode":"b","description":"a","difficulty":"基础"},
                      {"name":"B","level":2,"code":"b","parentCode":"a","description":"b","difficulty":"基础"}],"edges":[]}
            """);
        assertThatThrownBy(()->AiOutput.draft(raw,true)).isInstanceOf(BusinessException.class);
        ((com.fasterxml.jackson.databind.node.ObjectNode)raw.at("/nodes/0")).put("parentCode","outside");
        assertThatThrownBy(()->AiOutput.draft(raw,true)).isInstanceOf(BusinessException.class);
    }
}
