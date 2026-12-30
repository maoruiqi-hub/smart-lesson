package com.smartcourse.backend.service;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.AiResult;
import com.smartcourse.backend.repository.AiResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.*;
import com.fasterxml.jackson.core.type.TypeReference;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Supplier;

@Service
public class AiSuggestions {
    private final AiResultRepository results;
    private final ClassAccess access;
    private final Set<String> busy=ConcurrentHashMap.newKeySet();
    public AiSuggestions(AiResultRepository results,ClassAccess access){this.results=results;this.access=access;}
    static String digest(String system,String input,AiDocuments.FileInput file){
        try{
            var d=MessageDigest.getInstance("SHA-256");
            d.update(system.getBytes(StandardCharsets.UTF_8));d.update((byte)0);
            d.update(input.getBytes(StandardCharsets.UTF_8));
            if(file!=null)d.update(file.bytes());
            return HexFormat.of().formatHex(d.digest());
        }catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException();}
    }
    static String actor(long uid){return "OWNER_"+uid;}
    Map<String,Object> resolve(AiScene scene,Long cid,Long sid,Long target,String version,
                               Supplier<Map<String,Object>> generate){
        long user=access.userId();
        String type="ADVICE_"+scene.name(),owner=actor(user);
        var attrs=RequestContextHolder.getRequestAttributes();
        boolean lookup=false,force=false;
        if(attrs instanceof ServletRequestAttributes web){
            var req=web.getRequest();lookup="GET".equals(req.getMethod());
            force="true".equals(req.getParameter("regenerate"));
        }
        if(lookup||!force){
            var last=results.findFirstByClassIdAndStudentIdAndResultTypeAndTargetTypeAndTargetIdAndStatusOrderByIdDesc(
                    cid,sid,type,owner,target,"SUCCEEDED");
            if(last.isPresent()){
                try{
                    var node=DirectModelClient.JSON.readTree(last.get().getResultJson());
                    if(node.isTextual())node=DirectModelClient.JSON.readTree(node.asText());
                    if(version.equals(node.path("version").asText())&&node.path("value").isObject())
                        return DirectModelClient.JSON.convertValue(node.get("value"),new TypeReference<Map<String,Object>>(){});
                }catch(Exception ignored){/* stale or legacy records cannot be reused */}
            }
        }
        if(lookup)return Map.of();
        String operation=owner+":"+cid+":"+type+":"+target;
        if(!busy.add(operation))throw new BusinessException(409,"相同内容正在处理，请勿重复提交。");
        try{
            var value=generate.get();
            var row=new AiResult();row.setClassId(cid);row.setStudentId(sid);
            row.setTargetType(owner);row.setTargetId(target);row.setResultType(type);row.setStatus("SUCCEEDED");
            row.setCreatedAt(LocalDateTime.now());row.setUpdatedAt(row.getCreatedAt());
            try{row.setResultJson(DirectModelClient.JSON.writeValueAsString(Map.of("version",version,"value",value)));}
            catch(Exception ex){throw AiErrors.invalid();}
            results.save(row);return value;
        }finally{busy.remove(operation);}
    }
}
