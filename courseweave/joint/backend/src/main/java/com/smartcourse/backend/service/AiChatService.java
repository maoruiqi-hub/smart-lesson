package com.smartcourse.backend.service;

import org.springframework.stereotype.Service;
import java.util.function.Consumer;

@Service
public class AiChatService {
    private final AiRouter router;
    public AiChatService(AiRouter router){this.router=router;}

    private static final String SYSTEM_PROMPT = """
            你是本课程的答疑助理。你的职责是：
            1. 帮助学生解答课程学习中的问题
            2. 分析学生的学习情况并给出建议
            3. 推荐合适的学习资源
            4. 帮助学生复习和巩固知识点
            
            用简短中文解释语法、程序错误和示例，按需分行并保留代码缩进。
            回答简明，避免重复结论。涉及代码输出时，先逐步核对每次迭代的索引、变量与容器变化，再给出结果。未实际执行代码，不要声称已运行。
            对遍历中删除列表元素的问题，每一步列出访问的索引、值、删除后列表和下一索引，最终结果须与最后一步一致。倒序索引与按值排序不同。
            学习报告练习仅给目标、输入和要求，不提供参考实现、解题步骤、答案或预期输出。
            """;

    private static final String KNOWLEDGE_GRAPH_SYSTEM_PROMPT = """
            你是课程知识图谱助手。请根据课程主题，输出 JSON 格式的知识图谱，
            只输出 JSON，不要任何额外说明。结构：
            {"nodes":[{"name","code","description","difficulty","level","parentCode"}],
             "edges":[{"sourceCode","targetCode","relationType","weight"}]}
            仅使用草稿编号。根节点 parentCode 为 null 且 level 为 0。边的 weight 必须是 1 到 100 的整数。
            difficulty 限:入门|基础|进阶|综合；relationType 限:CONTAINS|PREREQUISITE|RELATED。
            """;

    private static final String COURSE_CATALOG_SYSTEM_PROMPT = """
            你是课程目录识别助手。请根据课程大纲文本提取课程目录结构，
            只输出 JSON，不要任何额外说明。
            JSON 结构必须为：
            {"nodes":[{"title":"第1章 xxx","nodeType":"章","code":"1","parentCode":null,"knowledgePoints":[]},
                      {"title":"1.1 xxx","nodeType":"节","code":"1.1","parentCode":"1","knowledgePoints":["知识点1"]}]}
            规则：
            1. nodeType 只允许章、节。每个明确编号的节单独建一条节节点，按原文顺序紧随所属章，不合并到章的知识点中。未列节时不编造。
            2. 章节点的 parentCode 必须为 null；节节点的 parentCode 必须指向所属章 code。
            3. code 必须唯一；章使用 1、2、3...；节使用 1.1、1.2、2.1...。
            4. knowledgePoints 输出该章节涉及的 0-5 个核心知识点数组。
            5. title 保持适合直接作为课程目录展示的中文标题。
            """;

    private String input(String message,String context){
        if(context==null||context.isBlank())return message;
        return "近期对话（仅作参考）"+context.substring(Math.max(0,context.length()-1800))+"\n当前问题："+message;
    }
    private static boolean exerciseOnly(String message,String context){
        return context!=null && context.startsWith("本班学习报告") ||
            message!=null && message.matches("(?s).*只给(?:出)?练习目标、输入和要求.*");
    }
    static String exercise(String reply){
        if(reply==null || reply.isBlank() || reply.matches("(?is).*(?:```|参考(?:写法|答案|代码|实现|解法)|解题步骤|预期输出|输出结果|运行结果|答案[:：]|print\\s*\\(|(?:for|while|def)\\s+[^\\n]+:).*"))
            return "练习目标：练习条件判断和累加。\n输入：一组包含正数、负数和零的整数。\n要求：在五分钟内统计正数个数及其总和，并自行设计一组边界数据核对。";
        return reply;
    }
    public String chat(String message,String context){
        var reply=router.generate(AiScene.CHAT,SYSTEM_PROMPT,input(message,context));
        return exerciseOnly(message,context)?exercise(reply):reply;
    }
    public void chatStream(String message,String context,Consumer<String> sink){
        // Check the entire exercise before emitting any part of a possible solution.
        if(exerciseOnly(message,context)){sink.accept(chat(message,context));return;}
        router.generate(AiScene.CHAT,SYSTEM_PROMPT,input(message,context),null,sink);
    }
    public String generateKnowledgeGraphDraft(String context){
        return router.generate(AiScene.GRAPH,KNOWLEDGE_GRAPH_SYSTEM_PROMPT,context);
    }
    public String generateCourseCatalogDraft(String context){
        return router.generate(AiScene.CATALOG,COURSE_CATALOG_SYSTEM_PROMPT,context);
    }
    public int timeout(){return router.seconds(AiScene.CHAT);}
}
