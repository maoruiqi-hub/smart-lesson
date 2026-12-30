package com.smartcourse.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.CourseChapterRepository;
import com.smartcourse.backend.repository.QuestionRepository;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
public class QuestionBankService {
    private final QuestionRepository questions;
    private final CourseChapterRepository chapters;
    private final KnowledgeBindingService bindings;
    private final PythonCourseService course;
    private final ClassAccess access;

    public QuestionBankService(QuestionRepository questions, CourseChapterRepository chapters,
            KnowledgeBindingService bindings, PythonCourseService course, ClassAccess access) {
        this.questions=questions;
        this.chapters=chapters;
        this.bindings=bindings;
        this.course=course;
        this.access=access;
    }

    public record BankResult(int added,int skipped) {}
    public record Batch(List<Long> questionIds,String difficulty,String status) {}
    public record ImportRow(int row,String stem,String questionType,List<String> errors) {}
    public record ImportReport(List<ImportRow> rows,int valid,int imported) {}
    private record Pending(Question question,List<Long> nodes) {}
    private record Seed(String code, String type, String chapter, String stem, List<String> options,
                        String answer, String analysis, String difficulty, BigDecimal score, String knowledge) {
        List<String> fields() {
            List<String> values=new ArrayList<>(List.of(type,chapter,stem));
            values.addAll(options);
            while (values.size()<9) values.add("");
            values.addAll(List.of(answer,analysis,difficulty,score.toPlainString(),knowledge,"",""));
            return values;
        }
    }

    private final class Catalog {
        final Long cid=course.courseId();
        final KnowledgeBindingService.Directory directory=bindings.directory();
        final Map<String,Long> codes=new HashMap<>(), sections=new HashMap<>();
        final Map<Long,String> titles=new HashMap<>();
        Catalog() {
            for (var ch : chapters.findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(cid)) {
                if (ch.getCode()==null || ch.getCode().isBlank()) continue;
                String code=key(ch.getCode());
                sections.merge(code,ch.getId(),(a,b)->-1L);
                titles.put(ch.getId(),ch.getCode());
            }
            for (var n : directory.byId().values()) {
                if (directory.valid(n.getId()) && n.getNodeCode()!=null)
                    codes.merge(key(n.getNodeCode()),n.getId(),(a,b)->-1L);
            }
        }

        Pending parse(List<String> row, Long owner, String code) {
            var q=new Question();
            q.setCreatedBy(owner);
            q.setBankCode(code);
            q.setCourseId(cid);
            q.setStatus("PUBLISHED");
            q.setStem(row.get(2));
            q.setQuestionType(switch (key(row.get(0))) {
                case "单选题","单选" -> "SINGLE";
                case "多选题","多选" -> "MULTIPLE";
                case "判断题","判断" -> "JUDGE";
                case "简答题","简答" -> "SHORT";
                case "填空题","填空" -> "FILL";
                case "编程题","编程" -> "CODING";
                default -> key(row.get(0));
            });
            String chapter=key(row.get(1));
            Long cid=sections.get(chapter);
            if (cid==null || cid<1) throw bad("章节编码不存在或不唯一 "+chapter);
            q.setCatalogNodeId(cid);
            var options = new ArrayList<String>();
            for (int i=3;i<=8;i++) {
                if (row.get(i).isBlank()) continue;
                if (options.size()!=i-3) throw bad("选项必须从 A 开始连续填写");
                options.add(row.get(i));
            }
            q.setOptionsJson(QuestionRules.json(options));
            q.setAnswerJson(QuestionRules.json(row.get(9)));
            q.setAnalysis(row.get(10));
            q.setDifficulty(switch(key(row.get(11))) {
                case "简单" -> "EASY";
                case "中等" -> "MEDIUM";
                case "困难" -> "HARD";
                default -> key(row.get(11));
            });
            try { q.setScore(new BigDecimal(row.get(12).strip())); }
            catch (NumberFormatException invalid) { throw bad("建议分值格式无效"); }
            if (!row.get(14).isBlank()) q.setCodingLanguage(row.get(14).strip());
            if (!row.get(15).isBlank()) q.setJudgeConfigJson(row.get(15));
            QuestionRules.prepare(q);
            Set<Long> ids=new LinkedHashSet<>();
            for (String raw : row.get(13).split("[,，;；\\s]+")) {
                if (raw.isBlank()) continue;
                Long id=codes.get(key(raw));
                if (id==null || id<1) throw bad("知识点编码 "+raw+" 不存在、未确认或不可用");
                ids.add(id);
            }
            if (code!=null && ids.stream().noneMatch(i->cid.equals(directory.byId().get(i).getCatalogNodeId())))
                throw bad("公共题目知识点与所属章节不符 "+code);
            return new Pending(q,directory.validate(List.copyOf(ids),List.of(),true));
        }
    }

    private static String key(String value) { return value.strip().toUpperCase(Locale.ROOT); }
    private static BusinessException bad(String message) { return new BusinessException(400,message); }

    private Question insert(Pending pending) {
        Question q=questions.save(pending.question());
        bindings.append(q.getId(), pending.nodes());
        return q;
    }

    public BankResult initialize() {
        course.requireEditor(access.teacherId());
        bindings.lock();
        var catalog=new Catalog();
        Set<String> existing = new HashSet<>(), seen = new HashSet<>(), stems = new HashSet<>();
        questions.findByCourseIdAndBankCodeIsNotNull(catalog.cid).forEach(q -> existing.add(q.getBankCode()));
        Seed[] entries;
        try (var in = new ClassPathResource("questions/python-bank.json").getInputStream()) {
            entries=new ObjectMapper().readValue(in,Seed[].class);
        } catch (java.io.IOException ex) { throw new BusinessException(500,"无法读取基础题库文件"); }
        List<Pending> batch=new ArrayList<>();
        for (Seed seed:entries) {
            if (!seen.add(seed.code()) || !stems.add(seed.stem().strip())) throw bad("清单中存在重复编码或题干 "+seed.code());
            if (existing.contains(seed.code())) continue;
            try { batch.add(catalog.parse(seed.fields(),null,seed.code())); }
            catch (BusinessException ex) { throw bad(seed.code()+" "+ex.getMessage()); }
        }
        batch.forEach(this::insert);
        return new BankResult(batch.size(),entries.length-batch.size());
    }

    private List<Question> select(List<Long> ids,boolean personalOnly) {
        Long uid=access.teacherId(), cid=course.courseId();
        Set<Long> classes=access.classIds();
        if (ids==null || ids.isEmpty() || ids.stream().anyMatch(i->i==null || i<=0)) throw bad("请先选择有效题目");
        var loaded=questions.findAllById(new LinkedHashSet<>(ids));
        if (loaded.size()!=new HashSet<>(ids).size() || loaded.stream().anyMatch(q->
                Boolean.TRUE.equals(q.getDeleted()) || personalOnly && q.getBankCode()!=null ||
                !QuestionRules.readable(q,uid,cid,classes))) throw ClassAccess.denied();
        return loaded;
    }

    private List<Question> visible() {
        Long uid=access.teacherId(), cid=course.courseId();
        var classes=access.classIds();
        var records=new ArrayList<>(questions.findByCreatedByAndDeletedFalse(uid));
        records.addAll(questions.findByCourseIdAndBankCodeIsNotNullAndDeletedFalse(cid));
        records.removeIf(q->!QuestionRules.readable(q,uid,cid,classes));
        return records;
    }

    public int update(Batch request) {
        access.teacherId();
        bindings.lock();
        if (request.status()==null && request.difficulty()==null) throw bad("请指定要更新的字段");
        if (request.status()!=null && !Set.of("PUBLISHED","DISABLED").contains(request.status())) throw bad("题目状态无效");
        var list=select(request.questionIds(),true);
        if ("PUBLISHED".equals(request.status())) bindings.displayQuestions(list);
        for (var q:list) {
            if (request.difficulty()!=null) {
                if (!Set.of("EASY","MEDIUM","HARD").contains(request.difficulty())) throw bad("难度无效");
                q.setDifficulty(request.difficulty());
            }
            if ("PUBLISHED".equals(request.status())) {
                QuestionRules.validate(q);
                if (q.getValidKnowledgeNodeIds().isEmpty()) throw bad("请先补充知识点再启用题目");
            }
            if (request.status()!=null) q.setStatus(request.status());
        }
        return list.size();
    }

    public Question copy(Long id) {
        Long teacher=access.teacherId();
        bindings.lock();
        var source=select(List.of(id),false).get(0);
        var q=new Question();
        q.setCreatedBy(teacher);
        q.setCourseId(course.courseId());
        q.setCatalogNodeId(source.getCatalogNodeId());
        access.chapter(q.getCatalogNodeId());
        q.setQuestionType(source.getQuestionType());
        q.setStem(source.getStem());
        q.setAnalysis(source.getAnalysis());
        q.setOptionsJson(source.getOptionsJson());
        q.setAnswerJson(source.getAnswerJson());
        q.setDifficulty(source.getDifficulty());
        q.setScore(source.getScore());
        q.setCodingLanguage(source.getCodingLanguage());
        q.setJudgeConfigJson(source.getJudgeConfigJson());
        q.setStatus("PUBLISHED");
        QuestionRules.prepare(q);
        bindings.displayQuestions(List.of(source));
        questions.save(q);
        bindings.saveQuestion(q,source.getValidKnowledgeNodeIds(),true);
        return q;
    }

    public ImportReport upload(MultipartFile file,boolean confirm) {
        Long owner=access.teacherId();
        var inputs=QuestionWorkbook.read(file);
        if (confirm) bindings.lock();
        var catalog=new Catalog();
        Set<String> stems=new HashSet<>();
        visible().forEach(q->stems.add(q.getStem().strip()));
        var report=new ArrayList<ImportRow>();
        var accepted=new ArrayList<Pending>();
        for (var input:inputs) {
            var values=input.values();
            var errors=new ArrayList<>(input.errors());
            String stem=values.get(2);
            if (errors.isEmpty()) {
                try {
                    var candidate=catalog.parse(values,owner,null);
                    if (!stems.add(stem.strip())) errors.add("题干与现有题目或本批其他行重复");
                    else accepted.add(candidate);
                } catch (BusinessException ex) { errors.add(ex.getMessage()); }
            }
            report.add(new ImportRow(input.row(),stem,values.get(0),errors));
        }
        if (confirm) accepted.forEach(this::insert);
        return new ImportReport(report,accepted.size(),confirm ? accepted.size():0);
    }

    @Transactional(readOnly=true)
    public byte[] export(List<Long> ids) {
        var list=ids==null || ids.isEmpty() ? visible() : select(ids,false);
        var catalog=new Catalog();
        var nodes=bindings.questionNodes(list.stream().map(Question::getId).toList());
        var rows=new ArrayList<List<String>>();
        for (var q:list) {
            var row=new ArrayList<>(Collections.nCopies(QuestionWorkbook.HEADINGS.size(),""));
            row.set(0,q.getQuestionType());
            row.set(1,catalog.titles.get(q.getCatalogNodeId()));
            row.set(2,q.getStem());
            var choices=QuestionRules.options(q);
            if (choices.size()>6) throw bad("历史题目 "+q.getId()+" 的选项数超出模板范围");
            for (int i=0;i<choices.size();i++) row.set(i+3,choices.get(i));
            row.set(9,QuestionRules.answer(q));
            row.set(10,q.getAnalysis());
            row.set(11,q.getDifficulty());
            row.set(12,q.getScore().toPlainString());
            var codes=nodes.getOrDefault(q.getId(),List.of()).stream().map(catalog.directory.byId()::get)
                    .filter(Objects::nonNull).map(KnowledgeNode::getNodeCode).toList();
            row.set(13,String.join(",",codes));
            row.set(14,q.getCodingLanguage());
            row.set(15,q.getJudgeConfigJson());
            rows.add(row);
        }
        return QuestionWorkbook.write(rows);
    }
}
