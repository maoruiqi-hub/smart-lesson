package com.smartcourse.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.ExamPaper;
import com.smartcourse.backend.entity.ExamPaperQuestion;
import com.smartcourse.backend.entity.Question;
import com.smartcourse.backend.repository.ExamPaperQuestionRepository;
import com.smartcourse.backend.repository.ExamPaperRepository;
import com.smartcourse.backend.repository.QuestionKnowledgeRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class AiPaperGenerateService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_CANDIDATE_QUESTIONS = 100;
    private static final Set<String> TYPES=Set.of("single","multiple","fill","short","coding","judge");
    private static final Set<String> LEVELS=Set.of("easy","medium","hard");
    private final Set<String> pending=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final String SYSTEM_PROMPT = """
            你是智能组卷助手。请根据教师设置的课程、题型数量、难度比例、知识点范围，
            从候选题库中选择最合适的题目组成一张试卷。
            只允许选择候选题库中存在的 questionId，不能编造题目 ID，不能生成新题。
            优先保证题型数量匹配、知识点覆盖均衡、难度分布合理，并避免重复题目。
            只输出 JSON，不要 Markdown，不要解释，不要代码块。
            JSON 格式：
            {"paperTitle":"试卷标题","durationMinutes":60,"totalScore":100,
             "questions":[{"questionId":1,"questionScore":5,"reason":"选择理由"}]}
            """;

    @org.springframework.beans.factory.annotation.Autowired private org.springframework.transaction.support.TransactionTemplate transactions;
    private final AiRouter router;
    private final QuestionRepository questionRepository;
    private final ExamPaperRepository examPaperRepository;
    private final ExamPaperQuestionRepository examPaperQuestionRepository;
    @org.springframework.beans.factory.annotation.Autowired private KnowledgeBindingService bindings;
    @org.springframework.beans.factory.annotation.Autowired private PaperKnowledgeService paperKnowledge;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;

    public AiPaperGenerateService(
            AiRouter router,
            QuestionRepository questionRepository,
            QuestionKnowledgeRepository questionKnowledgeRepository,
            ExamPaperRepository examPaperRepository,
            ExamPaperQuestionRepository examPaperQuestionRepository
    ) {
        this.router = router;
        this.questionRepository = questionRepository;
        this.examPaperRepository = examPaperRepository;
        this.examPaperQuestionRepository = examPaperQuestionRepository;
    }

    public ExamPaper generatePaper(Map<String, Object> request) {
        return generateCoursePaper(request, null, Set.of());
    }

    public ExamPaper generateCoursePaper(Map<String, Object> request, Long courseId, Set<Long> teacherClasses) {
        Long classId = longValue(request.get("classId"));
        Long createdBy = longValue(request.get("createdBy"));
        if (classId == null && courseId == null) {
            throw new BusinessException(400, "请选择课程");
        }
        if (createdBy == null) {
            throw new BusinessException(400, "缺少创建人信息");
        }

        String operation=createdBy+"/"+AiSuggestions.digest("paper",toJson(new java.util.TreeMap<>(request)),null);
        if(!pending.add(operation))throw new BusinessException(409,"相同试卷正在生成，请稍候。");
        try{
            List<Question> candidates = loadCandidateQuestions(request,classId, longList(request.get("knowledgeNodeIds")), courseId, createdBy, teacherClasses);
            if (candidates.isEmpty()) {
                throw new BusinessException(400, "当前课程题库中暂无可用于 AI 组卷的题目");
            }

            boolean ranked=request.get("totalScore")!=null && request.get("difficultyRatios")!=null
                    && request.get("questionTypeCounts")!=null;
            JsonNode result=ranked ? rank(request,candidates) :
                AiOutput.object(router.generate(AiScene.PAPER,SYSTEM_PROMPT,buildPaperContext(request,candidates)));
            AiOutput.text(result,"paperTitle",120);
            if(AiOutput.id(result,"durationMinutes")>1440)throw AiErrors.invalid();
            List<SelectedQuestion> selectedQuestions=parseSelectedQuestions(result,candidates);
            validate(request,selectedQuestions,candidates);
            return transactions.execute(status -> save(request,courseId,classId,createdBy,result,selectedQuestions,teacherClasses));
        }finally{pending.remove(operation);}
    }

    static String rankingPrompt(int count){
        return "你是智能组卷助手。按试卷主题、题型、难度和知识点覆盖面选出最适合的 "+count+
            " 道题。仅输出一个 JSON 对象，唯一字段 order 的值为候选 questionId 整数数组，按推荐顺序排列，不重复，不输出理由。";
    }

    // Keep prose and arithmetic out of the model response. An invalid ranking never creates a paper.
    private JsonNode rank(Map<String,Object> request,List<Question> candidates){
        var data=MAPPER.valueToTree(request);
        Map<String,PaperSelection.Quota> types=new LinkedHashMap<>();
        Map<String,BigDecimal> levels=new LinkedHashMap<>();
        data.get("questionTypeCounts").fields().forEachRemaining(e->types.put(e.getKey().toUpperCase(java.util.Locale.ROOT),
                new PaperSelection.Quota(e.getValue().asInt(),BigDecimal.ONE)));
        data.get("difficultyRatios").fields().forEachRemaining(e->levels.put(e.getKey().toUpperCase(java.util.Locale.ROOT),
                e.getValue().decimalValue().movePointRight(2)));
        int count=types.values().stream().mapToInt(PaperSelection.Quota::count).sum();
        int cents=data.get("totalScore").decimalValue().movePointRight(2).intValueExact();
        if(cents<count || cents>100000*count)throw badRules();
        var nodes=longList(request.get("knowledgeNodeIds"));
        var rules=new PaperSelection.Rules("GENERATE",BigDecimal.valueOf(count),types,levels,null,
                nodes,nodes,null,null,null,null,false,false,1L,null,null);
        var weights=new LinkedHashMap<Long,Integer>();
        solve(rules,candidates,weights); // Detect infeasible combinations before spending a model call.
        var response=AiOutput.object(router.generate(AiScene.PAPER,
            rankingPrompt(count),
            buildPaperContext(request,candidates)));
        var order=response.path("order");
        if(!order.isArray()||order.isEmpty()||order.size()>candidates.size())throw AiErrors.invalid();
        for(var id:order){
            if(!id.isIntegralNumber()||!id.canConvertToLong()||candidates.stream().noneMatch(q->q.getId().equals(id.longValue()))
                ||weights.putIfAbsent(id.longValue(),weights.size())!=null)throw AiErrors.invalid();
        }
        var rows=solve(rules,candidates,weights).questions().stream().sorted(java.util.Comparator.comparingInt(
            row->weights.getOrDefault(row.id(),MAX_CANDIDATE_QUESTIONS))).toList();
        var result=MAPPER.createObjectNode().put("paperTitle",text(request.get("paperTitle"),"AI 智能组卷"))
            .put("durationMinutes",intValue(request.get("durationMinutes"),60));
        var list=result.putArray("questions");
        for(int i=0;i<count;i++)list.addObject().put("questionId",rows.get(i).id())
            .put("questionScore",BigDecimal.valueOf(cents/count+(i<cents%count?1:0),2));
        return result;
    }

    private static PaperSelection.Result solve(PaperSelection.Rules rules,List<Question> candidates,Map<Long,Integer> rank){
        var pool=candidates.stream().map(q->new PaperSelection.Candidate(q.getId(),
                q.getQuestionType().toUpperCase(java.util.Locale.ROOT),q.getDifficulty().toUpperCase(java.util.Locale.ROOT),
                null,q.getValidKnowledgeNodeIds()==null?List.of():q.getValidKnowledgeNodeIds(),
                0)).toList();
        var result=new PaperSelection(rules,pool,Map.of(),rank).solve();
        if(!result.feasible())throw new BusinessException(400,String.join(" ",result.messages()));
        return result;
    }

    private ExamPaper save(Map<String,Object> request, Long courseId, Long classId, Long createdBy,
                           JsonNode result,List<SelectedQuestion> selectedQuestions,Set<Long> teacherClasses) {
        // Lock only for persistence and re-read ownership and current tags after the external call.
        bindings.lock();
        entityManager.clear();
        validate(request,selectedQuestions,loadCandidateQuestions(request,classId,longList(request.get("knowledgeNodeIds")),
                courseId,createdBy,teacherClasses));
        var snapshots = paperKnowledge.snapshots(selectedQuestions.stream().map(SelectedQuestion::questionId).toList());
        var frozen = paperKnowledge.contentSnapshots(snapshots.keySet());
        ExamPaper paper = new ExamPaper();
        paper.setCourseId(courseId);
        if (courseId == null) paper.setClassId(classId);
        paper.setPaperTitle(text(result.path("paperTitle").asText(null), text(request.get("paperTitle"), "AI 智能组卷")));
        paper.setGenerateType("AI");
        paper.setDurationMinutes(intValue(request.get("durationMinutes"),result.get("durationMinutes").asInt()));
        paper.setCreatedBy(createdBy);
        paper.setTotalScore(selectedQuestions.stream()
                .map(SelectedQuestion::questionScore)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        paper.setRuleJson(toJson(Map.of(
                "request", request,
                "aiResult", Map.of("paperTitle",paper.getPaperTitle(),"questions",selectedQuestions)
        )));
        ExamPaper savedPaper = examPaperRepository.save(paper);

        int sortOrder = 1;
        for (SelectedQuestion selectedQuestion : selectedQuestions) {
            ExamPaperQuestion relation = new ExamPaperQuestion();
            relation.setPaperId(savedPaper.getId());
            relation.setQuestionId(selectedQuestion.questionId());
            relation.setKnowledgeNodeIdsJson(toJson(snapshots.get(selectedQuestion.questionId())));
            relation.setQuestionSnapshotJson(frozen.get(selectedQuestion.questionId()));
            relation.setQuestionScore(selectedQuestion.questionScore());
            relation.setSortOrder(sortOrder++);
            examPaperQuestionRepository.save(relation);
        }

        return savedPaper;
    }

    List<Question> loadCandidateQuestions(Map<String,Object> request,Long classId, List<Long> knowledgeNodeIds, Long courseId,
                                                  Long teacherId, Set<Long> teacherClasses) {
        List<Question> questions = new ArrayList<>(courseId == null
                ? questionRepository.findByClassIdAndDeletedFalse(classId)
                : questionRepository.findByCreatedByAndDeletedFalse(teacherId));
        if (courseId != null) {
            boolean includePublic=Boolean.TRUE.equals(request.get("includePublic"));
            if(includePublic)questions.addAll(questionRepository.findByCourseIdAndBankCodeIsNotNullAndDeletedFalse(courseId));
            var seen=new java.util.HashSet<Long>();
            questions.removeIf(q -> (!includePublic && q.getBankCode()!=null) || Boolean.TRUE.equals(q.getDeleted())
                || !QuestionRules.readable(q,teacherId,courseId,teacherClasses) || !seen.add(q.getId()));
        }
        bindings.restrictCandidates(questions, knowledgeNodeIds);
        var rules=MAPPER.valueToTree(request);
        if(rules.hasNonNull("durationMinutes")&&(!rules.get("durationMinutes").isIntegralNumber()
            ||!rules.get("durationMinutes").canConvertToInt()||rules.get("durationMinutes").asInt()<1
            ||rules.get("durationMinutes").asInt()>1440))throw badRules();
        if(rules.hasNonNull("totalScore")&&(!rules.get("totalScore").isNumber()
            ||!PaperSelection.validPoints(rules.get("totalScore").decimalValue())))throw badRules();
        questions.sort(java.util.Comparator.comparing(Question::getId));
        var ratios=rules.path("difficultyRatios");
        if(!ratios.isMissingNode()){
            if(!ratios.isObject())throw badRules();
            BigDecimal sum=BigDecimal.ZERO;
            var entries=ratios.fields();
            while(entries.hasNext()){
                var e=entries.next();
                if(!LEVELS.contains(e.getKey())||!e.getValue().isNumber()||e.getValue().decimalValue().signum()<0)throw badRules();
                sum=sum.add(e.getValue().decimalValue());
            }
            if(sum.compareTo(BigDecimal.ONE)!=0)throw badRules();
            questions.removeIf(q->ratios.path(q.getDifficulty().toLowerCase(java.util.Locale.ROOT)).asDouble()==0);
        }
        var counts=rules.path("questionTypeCounts");
        if(counts.isMissingNode())return questions.stream().limit(MAX_CANDIDATE_QUESTIONS).toList();
        if(!counts.isObject())throw badRules();
        int needed=0;
        var entries=counts.fields();
        var selected=new LinkedHashSet<Question>();
        while(entries.hasNext()){
            var entry=entries.next();
            var quota=entry.getValue();
            if(!TYPES.contains(entry.getKey())||!quota.isIntegralNumber()||!quota.canConvertToInt()
                ||quota.asInt()<0||quota.asInt()>MAX_CANDIDATE_QUESTIONS)throw badRules();
            needed+=quota.asInt();
            var matching=questions.stream().filter(q->entry.getKey().equalsIgnoreCase(q.getQuestionType()))
                    .limit(quota.asInt()).toList();
            if(matching.size()!=quota.asInt())throw new BusinessException(400,"当前题型或知识点范围内可用题目不足，请调整组卷条件。");
            selected.addAll(matching);
        }
        if(needed<1||needed>MAX_CANDIDATE_QUESTIONS)throw badRules();
        // Reserve room for every requested type before adding alternative candidates.
        int cap=MAX_CANDIDATE_QUESTIONS;
        for(var q:questions){
            if(selected.size()>=cap)break;
            if(counts.path(q.getQuestionType().toLowerCase(java.util.Locale.ROOT)).asInt()>0)selected.add(q);
        }
        return List.copyOf(selected);
    }

    private static BusinessException badRules(){
        return new BusinessException(400,"请检查试卷时长、题型数量、总分与难度比例，最多选择 100 题。");
    }

    private String buildPaperContext(Map<String, Object> request, List<Question> candidates) {
        List<Map<String, Object>> candidateItems = candidates.stream()
                .map(question -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("questionId", question.getId());
                    item.put("type", question.getQuestionType());
                    item.put("difficulty", question.getDifficulty());
                    item.put("score", question.getScore());
                    item.put("stem", trim(question.getStem(), candidates.size()>40?100:240));
                    item.put("knowledgeNodeIds",question.getValidKnowledgeNodeIds());
                    return item;
                })
                .toList();

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("paperTitle", request.get("paperTitle"));

        context.put("durationMinutes", request.get("durationMinutes"));
        context.put("totalScore", request.get("totalScore"));
        context.put("questionTypeCounts", request.get("questionTypeCounts"));
        context.put("difficultyRatios", request.get("difficultyRatios"));
        context.put("knowledgeNodeIds", request.get("knowledgeNodeIds"));
        context.put("candidateQuestions", candidateItems);
        return toJson(context);
    }

    static List<SelectedQuestion> parseSelectedQuestions(JsonNode result, List<Question> candidates) {
        Map<Long, Question> candidateById = new LinkedHashMap<>();
        for (Question candidate : candidates) {
            candidateById.put(candidate.getId(), candidate);
        }

        List<SelectedQuestion> selected = new ArrayList<>();
        Set<Long> seenIds = new LinkedHashSet<>();
        JsonNode questions = result.path("questions");
        if (!questions.isArray()) {
            return selected;
        }

        for (JsonNode node : questions) {
            long questionId=AiOutput.id(node,"questionId");
            if(!seenIds.add(questionId)||!candidateById.containsKey(questionId))throw AiErrors.invalid();
            var score=AiOutput.score(node,"questionScore",BigDecimal.valueOf(1000));
            if(score.signum()<=0)throw AiErrors.invalid();
            selected.add(new SelectedQuestion(questionId,score));
        }
        return selected;
    }

    static void validate(Map<String,Object> request,List<SelectedQuestion> selected,List<Question> candidates){
        var ids=selected.stream().map(SelectedQuestion::questionId).toList();
        var actual=candidates.stream().filter(q->ids.contains(q.getId())).toList();
        if(actual.isEmpty()||actual.size()!=selected.size())throw AiErrors.invalid();
        var total=selected.stream().map(SelectedQuestion::questionScore).reduce(BigDecimal.ZERO,BigDecimal::add);
        var rules=MAPPER.valueToTree(request);
        if(!PaperSelection.validPoints(total))throw AiErrors.invalid();
        if(rules.hasNonNull("totalScore")&&total.compareTo(AiOutput.score(rules,"totalScore",BigDecimal.valueOf(10000)))!=0)
            throw AiErrors.invalid();
        if(rules.hasNonNull("questionTypeCounts")){
            var counts=rules.get("questionTypeCounts");
            int n=0;
            for(String key:TYPES){
                int expected=counts.path(key).asInt(0);
                if(expected!=actual.stream().filter(q->key.equalsIgnoreCase(q.getQuestionType())).count())throw AiErrors.invalid();
                n+=expected;
            }
            if(n!=actual.size())throw AiErrors.invalid();
        }
        if(rules.hasNonNull("difficultyRatios")){
            var ratios=rules.get("difficultyRatios");double sum=0;
            for(String key:LEVELS){
                double portion=ratios.path(key).asDouble(0);
                long number=actual.stream().filter(q->key.equalsIgnoreCase(q.getDifficulty())).count();
                if(portion<0||Math.abs(number-portion*actual.size())>=0.99999999)throw AiErrors.invalid();
                sum+=portion;
            }
            if(Math.abs(sum-1)>0.000001)throw AiErrors.invalid();
        }
        var tags=new LinkedHashSet<Long>();
        for(var q:actual)if(q.getValidKnowledgeNodeIds()!=null)tags.addAll(q.getValidKnowledgeNodeIds());
        for(var node:rules.path("knowledgeNodeIds"))
            if(!node.isIntegralNumber()||!tags.contains(node.asLong()))throw AiErrors.invalid();
    }

    private static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new BusinessException(500, "AI 组卷上下文序列化失败");
        }
    }

    private static String trim(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String normalized = value.replaceAll("\\s+", " ").trim();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength) + "...";
    }

    private static String text(Object value, String fallback) {
        String text = value == null ? "" : String.valueOf(value).trim();
        return text.isBlank() ? fallback : text;
    }

    private static Long longValue(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return value instanceof Number number ? number.longValue() : Long.valueOf(String.valueOf(value));
    }

    private static Integer intValue(Object value, int fallback) {
        if (value == null || String.valueOf(value).isBlank()) {
            return fallback;
        }
        return value instanceof Number number ? number.intValue() : Integer.valueOf(String.valueOf(value));
    }

    @SuppressWarnings("unchecked")
    private static List<Long> longList(Object value) {
        if (!(value instanceof List<?> values)) {
            return List.of();
        }
        return values.stream()
                .map(AiPaperGenerateService::longValue)
                .filter(item -> item != null)
                .toList();
    }

    record SelectedQuestion(Long questionId, BigDecimal questionScore) {
    }
}
