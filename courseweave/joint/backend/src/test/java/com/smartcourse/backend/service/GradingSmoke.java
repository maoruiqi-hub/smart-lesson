package com.smartcourse.backend.service;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.*;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.MapPropertySource;
import static com.smartcourse.backend.service.GradingRules.*;
import static com.smartcourse.backend.service.GradingEngine.*;

/** Manual, synthetic material only. Never executed by Surefire or at application startup. */
public final class GradingSmoke {
    static final Path SAMPLES=Path.of("../docs/TASK-07/samples");
    static GradingEngine engine(String key,DirectModelClient client){
        var env=new StandardEnvironment();
        env.getPropertySources().remove("systemEnvironment");
        env.getPropertySources().remove("systemProperties");
        env.getPropertySources().addFirst(new MapPropertySource("fixed",Map.of("ai.provider","GEMINI",
            "ai.gemini.api-key",key,"ai.scenes.exam.max-output-tokens","512","ai.scenes.homework.max-output-tokens","1536")));
        var identity=new ClassAccess(null,null,null){@Override public Long userId(){return 1L;}};
        return new GradingEngine(new AiRouter(env,identity,null,client));
    }
    static Input sample(boolean shortAnswer) throws Exception{
        if(shortAnswer){
            var points=List.of(new Point("可变性",BigDecimal.valueOf(4)),new Point("创建方式",BigDecimal.valueOf(3)),
                new Point("适用场景",BigDecimal.valueOf(3)));
            var question=new QuestionInput(1,"SHORT","Python 列表和元组有哪些主要区别？",
                "列表可增删，元组元素引用不可替换。列表用方括号，元组通常用圆括号和逗号。分别用于动态序列和固定记录。",
                "可变性、创建方式、适用场景。","列表可以修改，元组创建后不能直接修改。列表使用方括号，元组通常使用圆括号。",
                BigDecimal.TEN,List.of(),List.of(),points);
            return examInput(List.of(question),defaults(),BigDecimal.TEN);
        }
        var file=SAMPLES.resolve("Python数据清洗实验报告.docx");
        var parsed=AiDocuments.parse(file,file.getFileName().toString(),Files.readAllBytes(file));
        if(parsed.incomplete())throw new IllegalStateException();
        return reportInput("Python 数据清洗实验","用 Pandas 处理缺失值和重复值，比较结果，说明局限。",
                defaults(),BigDecimal.valueOf(50),Map.of(1L,"缺失值处理",2L,"重复值处理"),parsed.blocks(),null);
    }
    public static void main(String[] args) throws Exception{
        if(args.length!=1||!Set.of("short","report").contains(args[0]))throw new IllegalArgumentException();
        var key=System.getenv("GEMINI_API_KEY");
        if(key==null||key.isBlank())throw new IllegalStateException("missing credentials");
        var input=sample("short".equals(args[0]));
        var engine=engine(key,new DirectModelClient());
        var folder=Path.of("target/task07");
        Files.createDirectories(folder);
        Files.createFile(folder.resolve(args[0]+".started"));
        try{
            var result=engine.run(input,m->System.out.println("METER "+ReviewLedger.encode(m)));
            Files.writeString(folder.resolve(args[0]+".verified.json"),ReviewLedger.encode(result.value()),StandardOpenOption.CREATE_NEW);
            System.out.println("VALIDATED "+input.scene());
        }catch(com.smartcourse.backend.common.BusinessException e){
            System.out.println("NOT_VALIDATED "+e.getCode());
            System.exit(2);
        }
    }
}
