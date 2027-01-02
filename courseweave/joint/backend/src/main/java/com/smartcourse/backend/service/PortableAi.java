package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Only the operator configures a provider. A login ticket never contains model credentials. */
@RestController
@RequestMapping("/api/teacher/portable-ai")
public class PortableAi {
    private final ClassAccess access;
    private final Map<String,String> env;
    private final String url;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    @org.springframework.beans.factory.annotation.Value("${ai.enabled:true}")
    private boolean assessmentEnabled = true;
    record Route(String url,String key,boolean deepSeek,AiScene workflow) {
        Route(String url,String key,boolean deepSeek){this(url,key,deepSeek,null);}
        @Override public String toString(){return deepSeek?"DeepSeek":"Dify";}
    }
    @org.springframework.beans.factory.annotation.Autowired
    public PortableAi(ClassAccess access){this(access,System.getenv());}
    PortableAi(ClassAccess access,Map<String,String> env){
        this.access=access;
        this.env=env;
        url=env.getOrDefault("WENSHU_DIFY_URL","https://api.dify.ai/v1").replaceAll("/+$","");
    }
    private boolean signedIn(){
        var auth=SecurityContextHolder.getContext().getAuthentication();
        return auth!=null && auth.isAuthenticated() && auth.getDetails() instanceof SessionTokens.AiSession a && a.active();
    }

    // Only an explicit per-scene binding selects a course assessment workflow.
    // Other scenes keep the shared platform route, including its existing provider policy.
    private static final Set<AiScene> ASSESSMENTS = Set.of(
        AiScene.PAPER, AiScene.HOMEWORK, AiScene.EXAM, AiScene.RECOMMENDATION);

    private String assessmentKey(AiScene scene) {
        if (!ASSESSMENTS.contains(scene)) return "";
        return env.getOrDefault("WENSHU_ASSESSMENT_DIFY_" + scene.name() + "_KEY", "").strip();
    }

    Route route(AiScene scene) {
        String key = assessmentKey(scene);
        if (key.isEmpty()) return route();
        if (!signedIn() || !assessmentEnabled ||
                !Set.of("course", "school").contains(env.getOrDefault("WENSHU_AI_PROVIDER", "course"))) return null;
        String base = env.getOrDefault("WENSHU_ASSESSMENT_DIFY_URL", "http://127.0.0.1/v1").replaceAll("/+$", "");
        if (!validEndpoint(base) || !key.matches("[a-zA-Z0-9._~-]{8,500}")) return null;
        return new Route(base, key, false, scene);
    }

    Route route(){
        if(!signedIn())return null;
        String provider=env.getOrDefault("WENSHU_AI_PROVIDER","course");
        if("school".equals(provider)){
            String key=env.getOrDefault("WENSHU_SCHOOL_DIFY_KEY","").strip();
            return key.isEmpty() || !validEndpoint(url)?null:new Route(url,key,false);
        }
        if(!"course".equals(provider))return null;
        String key=env.getOrDefault("WENSHU_DEEPSEEK_API_KEY","").strip();
        if(key.isEmpty())return null;
        try{
            String base=DeepSeekClient.endpoint(env.getOrDefault("WENSHU_DEEPSEEK_BASE_URL",DeepSeekClient.API));
            // A custom gateway receives only an invitation, never a provider credential.
            if(!DeepSeekClient.API.equals(base) && !key.matches("wc1_[a-f0-9]{64}"))return null;
            return new Route(base,key,true);
        }catch(BusinessException invalid){return null;}
    }
    private static boolean validEndpoint(String url){
        try{
            URI u=URI.create(url);
            if(u.getHost()!=null && u.getUserInfo()==null && u.getQuery()==null && u.getFragment()==null
                && u.getPath().endsWith("/v1") && ("https".equals(u.getScheme()) ||
                ("http".equals(u.getScheme()) && Set.of("localhost","127.0.0.1").contains(u.getHost()))))return true;
        }catch(Exception ignored){}
        return false;
    }

    @GetMapping
    public ApiResponse<Map<String,Object>> state(){
        access.teacherId();
        if(!signedIn())throw new BusinessException(401,"请重新登录");
        boolean platformReady = ready(route());
        var scenes = new java.util.LinkedHashMap<String,Boolean>();
        for (var scene : AiScene.values()) {
            boolean available = assessmentKey(scene).isEmpty() ? platformReady : ready(route(scene));
            scenes.put(scene.name(), available);
        }
        return ApiResponse.success(Map.of("active", scenes.containsValue(true), "scenes", scenes));
    }

    private boolean ready(Route route) {
        if (route == null) return false;
        try {
            verify(route);
            return true;
        } catch (BusinessException ignored) {
            // A failed check only disables the affected binding. Never expose provider details.
            return false;
        }
    }

    void verify(Route route){
        String next=route.key();
        if(next==null||!next.matches("[a-zA-Z0-9._~-]{8,500}"))
            throw new BusinessException(400,"请核对 API Key");
        if(route.deepSeek()){
            DeepSeekClient.check(route.url(),next);
            return;
        }
        try{
            var request=HttpRequest.newBuilder(URI.create(route.url()+"/parameters")).timeout(Duration.ofSeconds(8))
                .header("Authorization","Bearer "+next).GET().build();
            var res=client.send(request,HttpResponse.BodyHandlers.ofInputStream());
            try(var in=res.body()){
                if(res.statusCode()!=200)throw new BusinessException(400,"无法验证密钥，请核对应用是否已发布并开启了 API 访问");
                var fields=new HashSet<String>();
                for(var item:new ObjectMapper().readTree(in.readNBytes(1024*1024)).path("user_input_form"))
                    for(var control:item)fields.add(control.path("variable").asText());
                var scene = route.workflow();
                var expected = scene == AiScene.HOMEWORK
                    ? Set.of("system_prompt","homework_context","homework_file","homework_file_word")
                    : Set.of("system_prompt", scene == null ? "chat_context" : scene.variable);
                if(!fields.equals(expected))
                    throw new BusinessException(400,"这个应用与文枢不匹配，请使用文枢教学助手的应用密钥");
            }
        }catch(BusinessException e){throw e;}
        catch(Exception e){
            if(e instanceof InterruptedException)Thread.currentThread().interrupt();
            throw new BusinessException(503,"暂时无法连接 Dify，请检查网络后重试");
        }
    }
}
