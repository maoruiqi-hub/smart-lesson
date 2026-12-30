package com.smartcourse.backend.service;
import static org.mockito.Mockito.*;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import com.smartcourse.backend.repository.AiResultRepository;

public final class TestAiRouter {
    static ClassAccess access(){
        var a=mock(ClassAccess.class);when(a.userId()).thenReturn(1L);return a;
    }
    public static AiRouter router(DifyGatewayService d){
        return new AiRouter(new MockEnvironment().withProperty("ai.per-user-minute","100"),access(),d,new DirectModelClient());
    }
    static AiSuggestions history(){return new AiSuggestions(mock(AiResultRepository.class),access());}
    static void set(Object service,String name,String value){
        var router=ReflectionTestUtils.getField(service,"router");
        ((MockEnvironment)ReflectionTestUtils.getField(router,"env")).setProperty(name,value);
    }
}
