package com.smartcourse.backend.service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Locale;

/** The workflow variable, schema and conservative defaults are defined together. */
public enum AiScene {
    CHAT("chat","chat_context",6000,768,55,null),
    GRAPH("knowledge-graph","course_context",14000,4096,85,
        "nodes:[name:s,code:s,description:s,difficulty:s,level:i,parentCode:?],edges:[sourceCode:s,targetCode:s,relationType:s,weight:i]"),
    CATALOG("course-catalog","catalog_context",14000,4096,85,
        "nodes:[title:s,nodeType:s,code:s,parentCode:?,knowledgePoints:a]"),
    PAPER("paper-generate","paper_context",40000,3072,90,
        "paperTitle:s,durationMinutes:i,questions:[questionId:i,questionScore:n]"),
    RECOMMENDATION("learning-recommendation","recommendation_context",18000,1200,65,
        "summary:s,priority:s,weakPoints:a,resources:[resourceId:i,title:s,type:s,reason:s],tasks:[taskId:i,title:s,reason:s],actions:a"),
    EXAM("exam-grading","grading_context",24000,3072,120,
        "questions:[questionId:i,comment:s,analysis:s,missingPoints:a,improvements:a,reviewFlags:a],overallComment:s"),
    HOMEWORK("homework-grading","homework_context",24000,2600,120,
        "dimensions:[dimensionCode:s,score:n,reason:s,strengths:s,issues:s,evidence:s,improvement:s],knowledgePoints:[knowledgeNodeId:i,coverageStatus:s,evidence:s,suggestion:s],overallComment:s,strengths:a,issues:a,improvements:a,reviewFlags:a");

    final String workflow,variable;
    final int input,output,timeout;
    final JsonNode schema;
    AiScene(String workflow,String variable,int input,int output,int timeout,String fields){
        this.workflow=workflow;this.variable=variable;this.input=input;this.output=output;this.timeout=timeout;
        this.schema=fields==null?null:object(fields);
        if("homework-grading".equals(workflow)||"exam-grading".equals(workflow)){
            // Only interactive reviews require a private reply. Batch responses may omit it.
            ((com.fasterxml.jackson.databind.node.ObjectNode)schema.path("properties")).putObject("teacherReply").put("type","string");
        }
        if("homework-grading".equals(workflow)){
            var dims=(com.fasterxml.jackson.databind.node.ObjectNode)schema.at("/properties/dimensions");
            dims.put("minItems",4).put("maxItems",4);
            var fieldsNode=dims.at("/items/properties");
            ((com.fasterxml.jackson.databind.node.ObjectNode)fieldsNode.get("dimensionCode")).putArray("enum")
                .add("R").add("L").add("K").add("I");
            ((com.fasterxml.jackson.databind.node.ObjectNode)fieldsNode.get("score")).put("minimum",0).put("maximum",100);
            ((com.fasterxml.jackson.databind.node.ObjectNode)schema.at("/properties/knowledgePoints/items/properties/coverageStatus"))
                .putArray("enum").add("CORRECT").add("PARTIAL").add("MISSING").add("ERROR").add("UNCERTAIN");
        }
        if("exam-grading".equals(workflow)){
            var q=schema.at("/properties/questions/items");
            ((com.fasterxml.jackson.databind.node.ArrayNode)q.path("required")).add("gradingPoints");
            ((com.fasterxml.jackson.databind.node.ObjectNode)q.path("properties")).putObject("gradingPoints")
                .put("type","array").set("items",object("name:s,maxScore:n,score:n,reason:s,evidence:s,issue:s"));
        }
    }
    String prefix(){return "ai.scenes."+name().toLowerCase(Locale.ROOT)+".";}
    private static JsonNode object(String fields){
        var root=new ObjectMapper().createObjectNode().put("type","object");
        var props=root.putObject("properties");
        var required=root.putArray("required");
        for(String entry:fields.split(",(?![^\\[]*\\])")){
            int i=entry.indexOf(':');
            String key=entry.substring(0,i),type=entry.substring(i+1);
            required.add(key);
            var field=props.putObject(key);
            switch(type){
                case "s" -> field.put("type","string");
                case "n" -> field.put("type","number");
                case "i" -> field.put("type","integer");
                case "?" -> field.putArray("type").add("string").add("null");
                case "a" -> field.put("type","array").putObject("items").put("type","string");
                default -> field.put("type","array").set("items",object(type.substring(1,type.length()-1)));
            }
        }
        return root;
    }
}
