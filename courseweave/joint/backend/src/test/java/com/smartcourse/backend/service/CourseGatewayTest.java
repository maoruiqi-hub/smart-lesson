package com.smartcourse.backend.service;

import static com.smartcourse.backend.service.AiScene.*;
import static com.smartcourse.backend.service.GradingRules.*;
import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Export only public teaching request templates. No runtime settings, accounts or samples. */
class CourseGatewayTest {
    private final ObjectMapper json=new ObjectMapper();
    private final List<Object> templates=new ArrayList<>();

    private void template(AiScene scene,String prompt) {
        var body=DeepSeekClient.requestBody(scene,prompt+AiRouter.GUARD,"",scene.output);
        templates.add(Map.of("scene",scene.name(),"inputLimit",scene.input,"body",body));
    }
    private void from(AiScene scene,Class<?> owner,String name) throws Exception {
        var field=owner.getDeclaredField(name);
        field.setAccessible(true);
        template(scene,(String)field.get(null));
    }
    @Test void gatewayMatchesJava() throws Exception {
        from(CHAT,AiChatService.class,"SYSTEM_PROMPT");
        from(CATALOG,AiChatService.class,"COURSE_CATALOG_SYSTEM_PROMPT");
        from(GRAPH,AiChatService.class,"KNOWLEDGE_GRAPH_SYSTEM_PROMPT");
        from(GRAPH,LessonExtraction.class,"PROMPT");
        from(PAPER,AiPaperGenerateService.class,"LEGACY_PROMPT");
        from(PAPER,AiPaperGenerateService.class,"SYSTEM_PROMPT");
        template(PAPER,AiPaperGenerateService.REVISION_PROMPT);
        template(PAPER,AiPaperGenerateService.scoredPrompt(0,"[]"));
        template(PAPER,AiPaperGenerateService.rankingPrompt(0));
        from(RECOMMENDATION,AiLearningRecommendationService.class,"SYSTEM_PROMPT");
        from(EXAM,AiExamGradingService.class,"SYSTEM_PROMPT");
        from(HOMEWORK,AiHomeworkGradingService.class,"SYSTEM_PROMPT");
        for(String prompt:List.of(REPORT,REPORT+DIALOGUE+"始终返回完整四维评分。"))
            template(HOMEWORK,prompt+"\n仅输出符合以下结构的 JSON "+HOMEWORK.schema);
        for(String prompt:List.of(SHORT,SHORT+EXAM_DIALOGUE))
            template(EXAM,prompt+"\n仅输出符合以下结构的 JSON "+EXAM.schema);
        var file=Path.of("../delivery/gateway/templates.json");
        if(Boolean.getBoolean("wenshu.exportTemplates")){
            Files.createDirectories(file.getParent());
            Files.writeString(file,json.writerWithDefaultPrettyPrinter().writeValueAsString(templates)+"\n");
        }
        assertEquals(json.readTree(file.toFile()),json.valueToTree(templates),
            "Regenerate the teaching gateway templates after changing the prompts");
        assertEquals(16,templates.size());
    }
}
