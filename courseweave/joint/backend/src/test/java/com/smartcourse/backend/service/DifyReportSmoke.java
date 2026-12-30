package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.math.BigDecimal;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/** Standalone, opt-in check. No database, file uploads, real reports or direct model fallback. */
public final class DifyReportSmoke {
    private static final String BASE = "http://127.0.0.1/v1";
    private static final String CREDENTIAL = "SMART_COURSE_DIFY_HOMEWORK_GRADING_WORKFLOW_KEY";

    private DifyReportSmoke() {}

    static GradingEngine.Input sample() {
        var report = new AiDocuments.Block("提交正文第 1 段",
                "实验目标是统计列表中的正数。用列表推导式筛选正数，再计算长度。"
                + "代码为 count = len([x for x in values if x > 0])。"
                + "输入 [-1, 0, 2, 2] 得到 2，说明零被排除，重复的正数分别计数。"
                + "空列表返回零。还可以使用生成器表达式求和，避免创建中间列表。");
        return GradingEngine.reportInput("Python 列表筛选实验",
                "使用列表推导式统计正数，解释零、重复值与空列表的处理，并讨论一种替代方案。",
                GradingRules.defaults(), BigDecimal.valueOf(50), Map.of(1L, "列表推导式"),
                List.of(report), null);
    }

    // Same Dify inputs as GradingEngine.run + AiRouter.workflow, without constructing a client.
    static Map<String, Object> inputs(GradingEngine.Input sample) {
        String prompt = sample.prompt() + "\n仅输出符合以下结构的 JSON " + sample.scene().schema + AiRouter.GUARD;
        return Map.of("system_prompt", prompt, sample.scene().variable, sample.context());
    }

    static GradingEngine engine(String key, DifyGatewayService gateway) {
        return engine(key, gateway, 1);
    }

    private static GradingEngine engine(String key, DifyGatewayService gateway, int limit) {
        var env = new StandardEnvironment();
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        env.getPropertySources().addFirst(new MapPropertySource("local-only", Map.of(
                "ai.provider", "DIFY", "ai.daily-limit", Integer.toString(limit),
                "dify.base-url", BASE, "dify.homework-grading-workflow-key", key)));
        var syntheticUser = new ClassAccess(null, null, null) {
            @Override public Long userId() { return 1L; }
        };
        return new GradingEngine(new AiRouter(env, syntheticUser, gateway, null));
    }

    static BigDecimal verify(GradingEngine.Input input, GradingEngine.Result result) {
        var value = result.value();
        // GradingRules.report already checks each quoted excerpt against the submitted text
        // and computes the total independently of any score supplied by the workflow.
        if (!"DIFY".equals(result.meter().provider()) || !"REPORT".equals(value.get("gradingType"))
                || !(value.get("dimensions") instanceof List<?> rows) || rows.size() != 4
                || !rows.stream().allMatch(row -> row instanceof GradingRules.Dimension d
                        && !d.reason().isBlank() && !d.evidence().isBlank() && !d.location().isBlank())
                || !(value.get("knowledgePoints") instanceof List<?> points) || points.size() != input.nodes().size()
                || !(value.get("overallComment") instanceof String comment) || comment.isBlank()
                || (input.interactive() && (!(value.get("teacherReply") instanceof String reply) || reply.isBlank()))
                || !(value.get("score") instanceof BigDecimal score)
                || score.signum() < 0 || score.compareTo(input.max()) > 0) {
            throw new IllegalStateException("Invalid grading result");
        }
        return score;
    }

    static GradingEngine.Input firstRound() {
        return GradingEngine.interactive(sample(), "请重点看空列表和零值的处理是否有依据。", List.of());
    }

    static GradingEngine.Input followUp(GradingEngine.Input first, GradingEngine.Result result) {
        var value = result.value();
        var note = AiOutput.object(first.context()).path("teacherNote").asText();
        var dimensions = ((List<?>) value.get("dimensions")).stream().map(GradingRules.Dimension.class::cast)
                .map(d -> Map.of("dimensionCode", d.dimensionCode(), "score", d.score(), "reason", d.reason())).toList();
        return GradingEngine.interactive(sample(), "结合上一轮的边界分析，复核对重复正数的说明是否充分，解释维持或调整评分的原因。",
                List.of(Map.of("teacherNote", note, "teacherReply", value.get("teacherReply"),
                               "score", value.get("score"), "overallComment", value.get("overallComment"),
                               "dimensions", dimensions)));
    }

    private static GradingEngine.Result run(GradingEngine engine, GradingEngine.Input input, int round) {
        var result = engine.run(input);
        BigDecimal score = verify(input, result);
        System.out.println("VALIDATED DIFY REPORT dimensions=4 evidence=ok comment=ok coverage=ok score="
                + score.toPlainString() + "/" + input.max().toPlainString()
                + (input.interactive() ? " round=" + round + " teacherReply=ok" : ""));
        return result;
    }

    public static void main(String[] args) {
        if (args.length == 1 && List.of("--offline", "--offline-dialogue").contains(args[0])) {
            var input = "--offline-dialogue".equals(args[0]) ? firstRound() : sample();
            System.out.writeBytes((ReviewLedger.encode(inputs(input)) + "\n").getBytes(StandardCharsets.UTF_8));
            System.out.flush();
            return;
        }
        boolean dialogue = args.length == 1 && "--dialogue".equals(args[0]);
        if (!dialogue && (args.length != 1 || !"--once".equals(args[0]))) {
            System.out.println("Disabled. Use --offline, --offline-dialogue, --once or --dialogue.");
            return;
        }
        String key = System.getenv(CREDENTIAL);
        if (key == null || key.isBlank()) {
            System.err.println("Missing local Dify workflow credential. 0 requests.");
            System.exit(1);
            return;
        }
        System.setProperty("jdk.httpclient.disableRetryConnect", "true");
        System.setProperty("jdk.httpclient.enableAllMethodRetry", "false");
        try {
            var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                    .proxy(ProxySelector.of(null)).followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(Duration.ofSeconds(10)).build();
            var engine = engine(key.strip(), new DifyGatewayService(client), dialogue ? 2 : 1);
            var input = dialogue ? firstRound() : sample();
            var result = run(engine, input, 1);
            if (dialogue) run(engine, followUp(input, result), 2);
        } catch (BusinessException e) {
            System.err.println("NOT_VALIDATED code=" + e.getCode() + " no retry");
            System.exit(2);
        } catch (Exception e) {
            System.err.println("NOT_VALIDATED no retry");
            System.exit(3);
        }
    }
}
