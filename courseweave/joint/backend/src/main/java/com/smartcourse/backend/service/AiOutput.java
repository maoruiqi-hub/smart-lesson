package com.smartcourse.backend.service;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import java.math.BigDecimal;

final class AiOutput {
    private static final ObjectMapper JSON=new ObjectMapper()
        .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private AiOutput(){}
    static JsonNode object(String raw){
        try{
            String body=raw.strip().replaceFirst("(?i)^```(?:json)?","").replaceFirst("```$","").strip();
            JsonNode node=JSON.readTree(body);
            if(!node.isObject())throw AiErrors.invalid();
            return node;
        }catch(Exception ex){throw AiErrors.invalid();}
    }
    static String text(JsonNode node,String name,int max){
        var value=node.path(name);
        if(!value.isTextual()||value.asText().isBlank()||value.asText().length()>max)throw AiErrors.invalid();
        return value.asText().strip();
    }
    static JsonNode array(JsonNode node,String name,int max){
        JsonNode list=node.path(name);
        if(!list.isArray()||list.size()>max)throw AiErrors.invalid();
        return list;
    }
    static long id(JsonNode node,String name){
        var v=node.path(name);
        if(!v.isIntegralNumber()||!v.canConvertToLong()||v.asLong()<=0)throw AiErrors.invalid();
        return v.asLong();
    }
    static BigDecimal score(JsonNode node,String field,BigDecimal max){
        var v=node.path(field);
        if(!v.isNumber()||max==null||max.signum()<=0)throw AiErrors.invalid();
        BigDecimal score=v.decimalValue();
        if(score.signum()<0||score.compareTo(max)>0||score.stripTrailingZeros().scale()>2)throw AiErrors.invalid();
        return score;
    }
    static List<String> strings(JsonNode node,String field,int count){
        List<String> result=new ArrayList<>();
        for(var item:array(node,field,count)){
            if(!item.isTextual()||item.asText().isBlank()||item.asText().length()>500||result.contains(item.asText().strip()))throw AiErrors.invalid();
            result.add(item.asText().strip());
        }
        return result;
    }
    static void draft(JsonNode root,boolean graph){
        if(root.has("courseId")||root.has("knowledgeNodeIds"))throw AiErrors.invalid();
        var ids=new HashSet<String>();var names=new HashSet<String>();
        Map<String,Set<String>> next=new HashMap<>();
        int chapter=0,section=0;
        var nodes=array(root,"nodes",250);
        if(nodes.isEmpty())throw AiErrors.invalid();
        for(var n:nodes){
            String code=text(n,"code",64);
            String title=text(n,graph?"name":"title",150);
            if(!ids.add(code)||!names.add(title.toLowerCase(Locale.ROOT))||n.has("id")||n.has("knowledgeNodeId")||n.has("courseId")||n.has("knowledgeNodeIds")||n.has("parentId")
                ||title.contains("<")||title.contains(">"))throw AiErrors.invalid();
            String parent=n.hasNonNull("parentCode")?text(n,"parentCode",64):null;
            if(parent!=null)next.computeIfAbsent(parent,k->new HashSet<>()).add(code);
            if(!graph){
                if(!n.has("parentCode"))throw AiErrors.invalid();
                if(parent==null){
                    section=0;
                    if(!code.equals(""+(++chapter))||!"章".equals(text(n,"nodeType",4)))throw AiErrors.invalid();
                }else if(!parent.equals(""+chapter)||!code.equals(chapter+"."+(++section))||!"节".equals(text(n,"nodeType",4)))throw AiErrors.invalid();
                strings(n,"knowledgePoints",5);
            }else{
                if((parent==null && n.path("level").asInt()!=0)||!n.path("difficulty").isTextual()||!n.path("level").isIntegralNumber()||n.path("level").asLong()<0||n.path("level").asLong()>20
                    ||!n.path("description").isTextual()||n.path("description").asText().length()>1200)throw AiErrors.invalid();
            }
        }
        if(!ids.containsAll(next.keySet()))throw AiErrors.invalid();
        if(!graph)return;
        var edges=new HashSet<List<String>>();
        for(var e:array(root,"edges",800)){
            String a=text(e,"sourceCode",64),b=text(e,"targetCode",64),kind=text(e,"relationType",25);
            if(a.equals(b)||!ids.contains(a)||!ids.contains(b)||!edges.add(List.of(a,b,kind))
                ||!Set.of("RELATED","CONTAINS","PREREQUISITE").contains(kind)||!e.path("weight").isIntegralNumber()
                ||e.path("weight").asInt()<1||e.path("weight").asInt()>100)throw AiErrors.invalid();
            if(!kind.equals("RELATED"))next.computeIfAbsent(a,k->new HashSet<>()).add(b);
        }
        var done=new HashSet<String>();
        for(String code:ids)visit(code,next,done,new HashSet<>());
    }
    private static void visit(String id,Map<String,Set<String>> next,Set<String> done,Set<String> path){
        if(done.contains(id))return;
        if(!path.add(id))throw AiErrors.invalid();
        for(String child:next.getOrDefault(id,Set.of()))visit(child,next,done,path);
        path.remove(id);done.add(id);
    }
}
