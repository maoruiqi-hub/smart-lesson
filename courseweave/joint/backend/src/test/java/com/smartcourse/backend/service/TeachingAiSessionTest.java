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
}
