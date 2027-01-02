package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeachingAiSessionTest {
    private final SessionTokens sessions=new SessionTokens();
    private final ClassAccess access=mock(ClassAccess.class);
    private void use(String token){
        var auth=UsernamePasswordAuthenticationToken.authenticated(41001L,null,List.of());
        auth.setDetails(sessions.aiSession(token));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}

    @Test void ambientProviderAndSchoolKeyDoNotEnableInference(){
        use(sessions.issue(41001L));
        var settings=new PortableAi(access,Map.of("WENSHU_SCHOOL_DIFY_KEY","disabled-by-default"));
        var gateway=mock(DifyGatewayService.class);
        var direct=mock(DirectModelClient.class);
        var env=new MockEnvironment().withProperty("ai.provider","GEMINI").withProperty("ai.gemini.api-key","unused");
        var router=new AiRouter(env,access,gateway,direct);
        ReflectionTestUtils.setField(router,"portable",settings);
        for(var scene:AiScene.values()){
            assertThat(router.configured(scene)).isFalse();
            assertThatThrownBy(()->router.generate(scene,"prompt","input")).isInstanceOf(BusinessException.class);
        }
        assertThat(settings.state().getData()).containsOnlyKeys("active","scenes").containsEntry("active",false);
        verifyNoInteractions(gateway,direct);
    }

    @Test void onlySignedInSessionsCanUseThePlatformRoute(){
        String one=sessions.issue(41001L),two=sessions.issue(700001L);
        var settings=new PortableAi(access,Map.of("WENSHU_DEEPSEEK_API_KEY","course-test"));
        assertThat(settings.route()).isNull();
        use(one);
        assertThat(new PortableAi(access,Map.of("WENSHU_DEEPSEEK_API_KEY","provider-credential",
            "WENSHU_DEEPSEEK_BASE_URL","https://example.com/v1")).route()).isNull();
        assertThat(new PortableAi(access,Map.of("WENSHU_OPENAI_API_KEY","old-credential")).route()).isNull();
        assertThat(settings.route().toString()).doesNotContain("course-test");
        assertThat(settings.route().url()).isEqualTo(DeepSeekClient.API);
        sessions.revoke(one);
        assertThat(settings.route()).isNull();
        use(two);
        assertThat(settings.route().key()).isEqualTo("course-test");
        sessions.revokeAll(700001L);
        assertThat(settings.route()).isNull();
    }

    @Test void onlyOperatorMaySelectSchoolAndBadSettingsNeverFallBack(){
        use(sessions.issue(41001L));
        var env=new HashMap<>(Map.of("WENSHU_AI_PROVIDER","school","WENSHU_DIFY_URL","http://example.invalid/v1",
            "WENSHU_SCHOOL_DIFY_KEY","do-not-send","WENSHU_DEEPSEEK_API_KEY","other-test"));
        assertThat(new PortableAi(access,env).route()).isNull();
        env.put("WENSHU_DIFY_URL","https://example.invalid/v1");
        assertThat(new PortableAi(access,env).route().deepSeek()).isFalse();
        for(String value:List.of("personal","off","unknown")){
            env.put("WENSHU_AI_PROVIDER",value);
            assertThat(new PortableAi(access,env).route()).isNull();
        }
    }

    @Test void courseChatCoversGatewayDeadlineAndRespectsOperatorOverride(){
        use(sessions.issue(41001L));
        var env=new MockEnvironment();
        var router=new AiRouter(env,access,mock(DifyGatewayService.class),mock(DirectModelClient.class));
        ReflectionTestUtils.setField(router,"portable",new PortableAi(access,Map.of("WENSHU_DEEPSEEK_API_KEY","course-test")));
        assertThat(router.seconds(AiScene.CHAT)).isEqualTo(180);
        env.setProperty("ai.scenes.chat.timeout-seconds","12");
        assertThat(router.seconds(AiScene.CHAT)).isEqualTo(12);
    }

    @Test void stateIsReadOnlyAndDoesNotExposeProviderDetails() throws Exception {
        use(sessions.issue(41001L));
        var mock=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        mock.createContext("/v1/models/"+DeepSeekClient.MODEL, req->{
            var bytes=("{\"id\":\""+DeepSeekClient.MODEL+"\"}").getBytes();
            req.sendResponseHeaders(200,bytes.length);
            req.getResponseBody().write(bytes); req.close();
        });
        mock.start();
        try{
            var settings=new PortableAi(access,Map.of("WENSHU_DEEPSEEK_API_KEY","wc1_"+"0".repeat(64),
                "WENSHU_DEEPSEEK_BASE_URL","http://127.0.0.1:"+mock.getAddress().getPort()+"/v1"));
            var state=settings.state().getData();
            assertThat(state).containsOnlyKeys("active","scenes").containsEntry("active",true);
            assertThat(state.toString()).doesNotContain("course-test","127.0.0.1",DeepSeekClient.MODEL);
            assertThat((Map<?,?>)state.get("scenes")).hasSize(7);
        }finally{mock.stop(0);}
    }
    @Test void assessmentBindingsAreScopedToTheFourWorkflowsAndSession() {
        var env = new HashMap<String,String>();
        for (var s : AiScene.values()) env.put("WENSHU_ASSESSMENT_DIFY_"+s+"_KEY", "test-key-"+s);
        env.put("WENSHU_DEEPSEEK_API_KEY", "platform-test");
        var settings = new PortableAi(access,env);
        assertThat(settings.route(AiScene.PAPER)).isNull();
        String ticket=sessions.issue(41001L);
        use(ticket);
        for (var s : List.of(AiScene.CHAT,AiScene.GRAPH,AiScene.CATALOG)) {
            assertThat(settings.route(s)).isEqualTo(settings.route());
            assertThat(settings.route(s).deepSeek()).isTrue();
        }
        for (var s : List.of(AiScene.PAPER,AiScene.HOMEWORK,AiScene.EXAM,AiScene.RECOMMENDATION))
            assertThat(settings.route(s).workflow()).isEqualTo(s);
        env.put("WENSHU_ASSESSMENT_DIFY_URL","http://invalid.example/v1");
        assertThat(settings.route(AiScene.PAPER)).isNull();
        assertThat(settings.route(AiScene.CHAT)).isNotNull();
        env.remove("WENSHU_ASSESSMENT_DIFY_URL");
        env.put("WENSHU_AI_PROVIDER","off");
        assertThat(settings.route(AiScene.EXAM)).isNull();
        env.remove("WENSHU_AI_PROVIDER");
        sessions.revoke(ticket);
        assertThat(settings.route(AiScene.HOMEWORK)).isNull();
    }

    @Test void portableAssessmentUsesOriginalInputNamesAndDocumentUpload() {
        var env=new HashMap<String,String>();
        var gateway=mock(DifyGatewayService.class);
        var settings=spy(new PortableAi(access,env));
        doNothing().when(settings).verify(any());
        var router=new AiRouter(new MockEnvironment().withProperty("ai.per-user-minute","10"),access,gateway,null);
        ReflectionTestUtils.setField(router,"portable",settings);
        use(sessions.issue(700001L));
        var base="http://127.0.0.1/v1";
        var variables=Map.of(AiScene.PAPER,"paper_context",AiScene.HOMEWORK,"homework_context",
                AiScene.EXAM,"grading_context",AiScene.RECOMMENDATION,"recommendation_context");
        when(gateway.runWorkflow(anyString(),anyString(),anyMap())).thenReturn("answer");
        var path=java.nio.file.Path.of("example.docx");
        var file=new AiDocuments.FileInput(path,"example.docx","application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                new byte[0],"",false,List.of(),false);
        when(gateway.uploadFile(base,"test-key-HOMEWORK",path,file.name(),"smart-course-teacher")).thenReturn("file-id");
        for (var scene:variables.keySet()) {
            var key="test-key-"+scene;
            env.put("WENSHU_ASSESSMENT_DIFY_"+scene+"_KEY",key);
            var upload=scene==AiScene.HOMEWORK?file:null;
            assertThat(router.generate(scene,"prompt","context",upload,null)).isEqualTo("answer");
            var expected=new HashMap<String,Object>();
            expected.put("system_prompt","prompt"+AiRouter.GUARD);
            expected.put(variables.get(scene),"context");
            if(upload!=null)expected.put("homework_file_word",Map.of("transfer_method","local_file",
                    "type","document","upload_file_id","file-id"));
            verify(gateway).runWorkflow(base,key,expected);
        }
        assertThat(router.configured(AiScene.CHAT)).isFalse();
        verify(gateway,never()).chat(anyString(),anyString(),anyString(),anyString());
    }

    @Test void incorrectWorkflowBindingDoesNotDisableOtherScenesOrExposeKeys() throws Exception {
        use(sessions.issue(41001L));
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/parameters",req->{
            var bytes="""
                {"user_input_form":[{"paragraph":{"variable":"system_prompt"}},{"paragraph":{"variable":"paper_context"}}]}
                """.getBytes();
            req.sendResponseHeaders(200,bytes.length);
            req.getResponseBody().write(bytes);req.close();
        });
        server.start();
        try {
            var settings=new PortableAi(access,Map.of("WENSHU_ASSESSMENT_DIFY_URL","http://127.0.0.1:"+server.getAddress().getPort()+"/v1",
                    "WENSHU_ASSESSMENT_DIFY_PAPER_KEY","test-key-paper","WENSHU_ASSESSMENT_DIFY_EXAM_KEY","test-key-exam"));
            var result=settings.state().getData();
            assertThat(result).containsEntry("active",true);
            assertThat(result.get("scenes")).isEqualTo(Map.of("PAPER",true,"EXAM",false,"HOMEWORK",false,
                    "RECOMMENDATION",false,"GRAPH",false,"CHAT",false,"CATALOG",false));
            assertThat(result.toString()).doesNotContain("test-key","127.0.0.1");
            var gateway=mock(DifyGatewayService.class);
            var router=new AiRouter(new MockEnvironment(),access,gateway,null);
            ReflectionTestUtils.setField(router,"portable",settings);
            assertThatThrownBy(()->router.generate(AiScene.EXAM,"prompt","context")).isInstanceOf(BusinessException.class);
            verifyNoInteractions(gateway);
        } finally {server.stop(0);}
    }
}
