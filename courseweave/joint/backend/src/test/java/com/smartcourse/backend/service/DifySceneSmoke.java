package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import java.math.BigDecimal;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.StandardEnvironment;

/** Opt-in integration check with synthetic records only. No business DB or direct model fallback. */
public final class DifySceneSmoke {
    private static final String BASE = "http://127.0.0.1/v1";
    private static final List<AiScene> SCENES = List.of(AiScene.CHAT, AiScene.EXAM, AiScene.CATALOG,
            AiScene.GRAPH, AiScene.PAPER, AiScene.RECOMMENDATION);

    private DifySceneSmoke() {}

    private static String chat(AiRouter router) {
        String answer = new AiChatService(router).chat(
                "Python 中，列表 [3, 7, 11] 的索引从多少开始？表达式 [3, 7, 11][1] 的结果是多少？"
                + "用一句话回答，起始索引和结果都写成阿拉伯数字。", "");
        if (!answer.contains("0") || !answer.contains("7") || answer.length() < 6) {
            throw new IllegalStateException("Unexpected answer");
        }
        return "chars=" + answer.length() + " index=0 value=7";
    }

    static GradingEngine.Input examSample() {
        var five = BigDecimal.valueOf(5);
        var question = new GradingRules.QuestionInput(92001L, "SHORT",
                "简述 Python 列表和元组在可变性上的区别，并各给出一个字面量示例。",
                "列表可变，如 [1, 2]。元组不可变，如 (1, 2)。",
                "按类型分别核对可变性和示例。",
                "列表可变，示例 [1, 2]。元组不可变，示例 (1, 2)。", BigDecimal.TEN,
                List.of(92002L), List.of("列表与元组"),
                List.of(new GradingRules.Point("列表可变性与示例", five),
                        new GradingRules.Point("元组可变性与示例", five)));
        return GradingEngine.examInput(List.of(question), GradingRules.defaults(), BigDecimal.TEN);
    }

    static String verifyExam(GradingEngine.Input input, GradingEngine.Result result) {
        var question = input.questions().get(0);
        if (!"DIFY".equals(result.meter().provider()) || !"EXAM".equals(result.value().get("gradingType"))
                || !(result.value().get("questions") instanceof List<?> rows) || rows.size() != 1
                || !(rows.get(0) instanceof GradingRules.Item row) || row.questionId() != question.questionId()
                || row.gradingPoints().size() != 2 || row.comment().isBlank()
                || row.score().compareTo((BigDecimal) result.value().get("score")) != 0
                || (input.interactive() && (!(result.value().get("teacherReply") instanceof String reply) || reply.isBlank()))
                || row.gradingPoints().stream().anyMatch(p -> p.evidence().isBlank())) {
            throw new IllegalStateException("Missing feedback");
        }
        return "points=2 evidence=ok score=" + row.score().toPlainString() + "/10"
                + (input.interactive() ? " teacherReply=ok" : "");
    }

    private static String exam(AiRouter router) {
        var input = examSample();
        return verifyExam(input, new GradingEngine(router).run(input));
    }

    static GradingEngine.Input examFollowUp(GradingEngine.Result first) {
        var value = first.value();
        var item = (GradingRules.Item) ((List<?>) value.get("questions")).get(0);
        var question = Map.of("questionId", item.questionId(), "score", item.score(), "comment", item.comment());
        return GradingEngine.interactive(examSample(), "请复核第 1 题，元组示例和不可变性的说明是否足够？说明维持或调整的依据。",
                List.of(Map.of("teacherNote", "", "teacherReply", value.get("teacherReply"),
                        "score", value.get("score"), "overallComment", value.get("overallComment"),
                        "questions", List.of(question))));
    }

    private static void examDialogue(StandardEnvironment env) {
        if (!BASE.equals(env.getProperty("dify.base-url"))) throw new IllegalStateException();
        var gateway = new GuardedGateway(true, env);
        gateway.scene = AiScene.EXAM;
        var identity = new ClassAccess(null, null, null) {
            @Override public Long userId() { return 91001L; }
        };
        var router = new AiRouter(env, identity, gateway, null);
        if (router.provider(AiScene.EXAM) != AiRouter.Provider.DIFY) throw new IllegalStateException();
        var engine = new GradingEngine(router);
        var input = GradingEngine.interactive(examSample(), "", List.of());
        for (int round = 1; round <= 2; round++) {
            gateway.prepared = gateway.received = false;
            var result = engine.run(input);
            if (!gateway.received || router.calls().getOrDefault(AiScene.EXAM, 0) != round)
                throw new IllegalStateException("Unexpected request count");
            System.out.println("SCENE EXAM PASS round=" + round + " " + verifyExam(input, result));
            if (round == 1) input = examFollowUp(result);
        }
    }

    private static String probe(AiScene scene, AiRouter router) throws Exception {
        return switch (scene) {
            case CHAT -> chat(router);
            case EXAM -> exam(router);
            case CATALOG -> DifyOutlineProbe.catalog(router);
            case GRAPH -> DifyOutlineProbe.graph(router);
            case PAPER -> DifyPaperProbe.run(router);
            case RECOMMENDATION -> DifyAdviceProbe.run(router);
            default -> throw new IllegalArgumentException();
        };
    }

    /** All requests must go to the correct local app. Preflight stops before the network. */
    private static final class GuardedGateway extends DifyGatewayService {
        final boolean live;
        final StandardEnvironment env;
        AiScene scene;
        boolean prepared, received;

        GuardedGateway(boolean live, StandardEnvironment env) {
            super(HttpClient.newBuilder().proxy(ProxySelector.of(null)).version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build());
            this.live = live;
            this.env = env;
        }

        void check(String base, String key, String variable) {
            String property = scene == AiScene.CHAT ? "dify.api-key" : "dify." + scene.workflow + "-workflow-key";
            if (prepared || !BASE.equals(base) || !key.equals(env.getProperty(property))
                    || !java.util.Objects.equals(scene.variable, variable)) {
                throw new IllegalStateException("Unexpected route");
            }
            prepared = true;
            if (!live) throw new BusinessException(400, "Stopped before dispatch");
        }

        @Override public String chat(String base, String key, String prompt, String input) {
            if (prompt.isBlank() || input.isBlank()) throw new IllegalArgumentException();
            check(base, key, null);
            String response = super.chat(base, key, prompt, input);
            received = true;
            return response;
        }

        @Override public String runWorkflow(String base, String key, Map<String, Object> inputs) {
            if (inputs.size() != 2 || !(inputs.get("system_prompt") instanceof String system) || system.isBlank()
                    || !(inputs.get(scene.variable) instanceof String context) || context.isBlank()) {
                throw new IllegalArgumentException();
            }
            check(base, key, scene.variable);
            String response = super.runWorkflow(base, key, inputs);
            received = true;
            return response;
        }
    }

    private static boolean run(boolean live, List<AiScene> scenes, StandardEnvironment env) throws InterruptedException {
        if (!BASE.equals(env.getProperty("dify.base-url"))) throw new IllegalStateException();
        var gateway = new GuardedGateway(live, env);
        var identity = new ClassAccess(null, null, null) {
            @Override public Long userId() { return 91001L; }
        };
        var router = new AiRouter(env, identity, gateway, null);
        int passed = 0;
        int limit = env.getProperty("ai.per-user-minute", Integer.class, 3);
        if (limit < 1) throw new IllegalStateException();
        for (int i = 0; i < scenes.size(); i++) {
            if (i != 0 && i % limit == 0) {
                if (live) {
                    System.out.println("SCENE WAIT rate-limit");
                    Thread.sleep(61000);
                } else {
                    // No API requests are made during preflight.
                    router = new AiRouter(env, identity, gateway, null);
                }
            }
            AiScene scene = scenes.get(i);
            gateway.scene = scene;
            gateway.prepared = gateway.received = false;
            try {
                if (router.provider(scene) != AiRouter.Provider.DIFY) throw new IllegalStateException();
                String summary = probe(scene, router);
                if (!live || !gateway.received || router.calls().getOrDefault(scene, 0) != 1) {
                    throw new IllegalStateException();
                }
                System.out.println("SCENE " + scene + " PASS " + summary);
                passed++;
            } catch (Exception ex) {
                if (!live && gateway.prepared && !gateway.received) {
                    System.out.println("SCENE " + scene + " READY");
                    passed++;
                } else {
                    String step = !gateway.prepared ? "input" : gateway.received ? "validator" : "gateway";
                    String code = ex instanceof BusinessException be ? String.valueOf(be.getCode()) : ex.getClass().getSimpleName();
                    System.out.println("SCENE " + scene + " FAIL step=" + step + " type=" + code);
                }
            }
        }
        return passed == scenes.size();
    }

    public static void main(String[] args) {
        if (args.length != 1) return;
        boolean live = "--once".equals(args[0]) || "--exam-once".equals(args[0]);
        List<AiScene> selected = switch (args[0]) {
            case "--exam-preflight", "--exam-once", "--exam-dialogue" -> List.of(AiScene.EXAM);
            case "--preflight", "--once" -> SCENES;
            default -> List.of();
        };
        if (selected.isEmpty()) {
            System.out.println("Disabled. Use --exam-preflight, --exam-once or --exam-dialogue for EXAM alone.");
            return;
        }
        System.setProperty("jdk.httpclient.disableRetryConnect", "true");
        System.setProperty("jdk.httpclient.enableAllMethodRetry", "false");
        try {
            var env = DifyBindingCheck.checkedEnvironment();
            if ("--exam-dialogue".equals(args[0])) examDialogue(env);
            else if (!run(live, selected, env)) System.exit(2);
        } catch (Exception ex) {
            System.err.println("SCENE STOP " + ex.getClass().getSimpleName()
                    + (ex instanceof BusinessException be ? " code=" + be.getCode() : ""));
            System.exit(3);
        }
    }
}
