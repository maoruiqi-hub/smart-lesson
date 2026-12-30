package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.AssistantRequests.*;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

/** Keep incomplete question rows for review. Every selected item is checked again before a handoff. */
final class ProposalRules {
    static final Set<String> TYPES = Set.of("HOMEWORK","READING","VIDEO","EXAM","CHECKIN");
    private static final Set<String> Q_TYPES = Set.of("SINGLE","MULTIPLE","JUDGE","FILL","SHORT","CODING");
    private static final Set<String> KINDS = Set.of("COURSE","PAPER","TASK","MEMO");
    private static final Set<String> SOURCES = Set.of("SYLLABUS","LESSON","EXERCISE","HISTORY","CODE","EXAMPLE","DEFERRED");
    private static final Pattern PRIVATE = Pattern.compile(
            "(?:学号|姓名|电话|密码|身份证号|API[_ ]?KEY|access_token)\\s*[:：=]\\s*\\S+|"
            + "[\\w.+-]+@[\\w.-]+\\.[a-z]{2,}|(?:^|\\D)1[3-9][0-9]{9}(?:\\D|$)|"
            + "sk-[\\w-]{16,}|cw_[\\w-]{40,}|-----BEGIN [A-Z ]*PRIVATE KEY", Pattern.CASE_INSENSITIVE);

    private ProposalRules() {}
    static void require(boolean ok,String message) {
        if (!ok) throw new BusinessException(400,message);
    }
    static String text(String s, int limit, boolean required) {
        String value = s == null ? "" : s.strip();
        require((!required || !value.isBlank()) && value.length() <= limit, "请检查必填内容与字数上限（" + limit + " 字）");
        String normalized = Normalizer.normalize(value,Normalizer.Form.NFKC).replaceAll("\\p{Cf}", "");
        require(!PRIVATE.matcher(normalized).find(),"发现疑似个人信息或密钥，请先脱敏");
        return value;
    }
    private static String location(String raw,int limit,boolean required) {
        var value=text(raw,limit,required);
        var clean=Normalizer.normalize(value,Normalizer.Form.NFKC);
        require(!clean.matches("(?s).*(?:[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]|[/\\\\]).*"),
                "来源只填写文件名与位置，不要上传本机路径");
        return value;
    }
    private static List<Long> ids(List<Long> input) {
        if (input == null) return List.of();
        require(input.size() <= 100 && input.stream().allMatch(i -> i != null && i > 0),"请核对知识点编号");
        return input.stream().distinct().sorted().toList();
    }
    static Proposal normalized(Proposal p) {
        require(p != null && p.kind() != null && KINDS.contains(p.kind()),"请选择草稿类型");
        require(p.graphVersion() != null && p.graphVersion() >= 0 && p.classId() != null,"请先核对教学班与图谱版本");
        String kind = p.kind();
        boolean paper = kind.equals("PAPER"), course = kind.equals("COURSE"), memo = kind.equals("MEMO");
        if (kind.equals("TASK")) require(p.taskType()!=null && TYPES.contains(p.taskType()),"请选择有效任务类型");
        if (paper) require(p.minutes()!=null && p.minutes()>0 && p.minutes()<=300,"测验时长应在 1 到 300 分钟内");
        var items = new ArrayList<QuestionDraft>();
        if (p.questions()!=null && !p.questions().isEmpty()) {
            require(paper && p.questions().size()<=100,"一份组卷草稿最多 100 道题");
            for (var q:p.questions()) {
                require(q!=null && q.type()!=null && Q_TYPES.contains(q.type()),"请核对题型");
                var options = q.options()==null ? List.<String>of() : q.options();
                require(options.size()<=10,"每题最多 10 个选项");
                var points=q.points()==null?BigDecimal.ZERO:q.points();
                require(points.scale()<=2 && points.scale()>=-3 && points.precision()<=7
                        && points.signum()>=0 && points.compareTo(BigDecimal.valueOf(1000))<=0,"分值应为 0 到 1000，最多两位小数");
                require(q.estimatedMinutes()==null || (q.estimatedMinutes()>=1 && q.estimatedMinutes()<=300),
                        "请核对单题预计作答时间");
                var origin=location(q.source(),240,false);
                items.add(new QuestionDraft(q.type(),text(q.stem(),6000,false),
                        options.stream().map(s->text(s,1000,false)).toList(),text(q.answer(),4000,false),
                        text(q.analysis(),4000,false),points,ids(q.knowledgeNodeIds()),origin,q.selected(),
                        text(q.reviewNote(),500,false),q.estimatedMinutes()));
            }
        }
        require(!paper || !items.isEmpty(),"请先准备候选题目");
        var sources=new ArrayList<SourceLine>();
        if (p.sources()!=null && !p.sources().isEmpty()) {
            require(course && p.sources().size()<=2000,"每份资料草稿最多 2000 条片段");
            int size=0;
            for (var f:p.sources()) {
                require(f!=null && f.role()!=null && SOURCES.contains(f.role()),"请核对材料用途");
                String body=text(f.text(),24000,true);
                size+=body.length();
                require(size<=200000,"请按章节拆分，正文不超过 20 万字");
                String fp=Objects.toString(f.fingerprint(),"").strip();
                require(fp.isEmpty() || fp.matches("[0-9a-f]{64}"),"材料指纹格式无效");
                sources.add(new SourceLine(location(f.source(),160,true),location(f.location(),100,true),f.role(),body,fp));
            }
        }
        require(!course || !sources.isEmpty(),"请至少保留一个可读片段");
        String until=memo?text(p.expiresOn(),10,false):"";
        if (!until.isEmpty()) {
            try { LocalDate.parse(until); }
            catch (DateTimeParseException e) { throw new BusinessException(400,"请使用有效的日期"); }
        }
        List<Long> topics=paper ? items.stream().filter(QuestionDraft::selected).flatMap(q->q.knowledgeNodeIds().stream()).distinct().sorted().toList() : ids(p.knowledgeNodeIds());
        require(topics.size()<=100,"请将知识点总数控制在 100 个以内");
        if (kind.equals("TASK")) require(!topics.isEmpty(),"任务必须关联至少一个正式知识点");
        return new Proposal(kind,text(p.title(),160,true),p.classId(),p.graphVersion(),text(p.description(),8000,memo),
                kind.equals("TASK")?p.taskType():paper?"EXAM":null,topics,items,sources,
                text(p.aiPolicy(),1000,false),text(p.probe(),2000,false),paper?p.minutes():null,until,memo&&p.share());
    }

    static String key(String value) {
        return Normalizer.normalize(value,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ").strip();
    }
    static List<String> questionIssues(QuestionDraft q) {
        var issues=new ArrayList<String>();
        if (q.stem().isBlank()) issues.add("缺题干");
        if (q.source().isBlank()) issues.add("缺来源");
        if (q.answer().isBlank()) issues.add("缺答案");
        if (q.points().signum()<=0) issues.add("缺分值");
        if (q.knowledgeNodeIds().isEmpty()) issues.add("待关联本课知识点");
        if (!q.reviewNote().isBlank()) issues.add("尚有待核问题");
        if (q.type().equals("SINGLE")||q.type().equals("MULTIPLE")) {
            var options=q.options();
            var clean=options.stream().map(s->key(s).replaceFirst("^[a-j][.、:)]\\s*","")).toList();
            if (clean.size()<2 || clean.contains("") || clean.stream().distinct().count()!=clean.size())
                issues.add("选项不足、空白或重复");
            String answer=q.answer().toUpperCase(Locale.ROOT).replaceAll("[,，、\\s]","");
            if (answer.isEmpty() || (q.type().equals("SINGLE")?answer.length()!=1:answer.length()<2)
                    || answer.chars().distinct().count()!=answer.length()
                    || answer.chars().anyMatch(ch->ch<'A'||ch>='A'+options.size()))
                issues.add("答案与选项不符");
        }
        return issues;
    }
    static void approvable(Proposal p) {
        if (p.kind().equals("TASK")) {
            require(!p.description().isBlank() && !p.aiPolicy().isBlank() && !p.probe().isBlank(),
                    "交接前请补全任务说明、AI 使用规则和独立验证要求");
        }
        if (p.kind().equals("MEMO")) require(p.expiresOn().isEmpty() || !LocalDate.parse(p.expiresOn()).isBefore(LocalDate.now()), "偏好已过期");
        if (p.kind().equals("COURSE"))
            require(p.sources().stream().anyMatch(s->!Set.of("DEFERRED","HISTORY").contains(s.role())),
                    "请至少选用一条当前学期的材料");
        if (!p.kind().equals("PAPER")) return;
        require(!p.aiPolicy().isBlank() && !p.probe().isBlank(),"交接前请补全 AI 使用规则和独立验证要求");
        var stems=new HashSet<String>();
        for (var q:p.questions()) if (q.selected()) {
            var issues=questionIssues(q);
            require(issues.isEmpty(),"所选题目需要核对："+String.join("、",issues));
            require(stems.add(key(q.stem())),"同题干有多个版本，请比较答案并只保留一个");
        }
        require(!stems.isEmpty(),"至少选择一道核对过的题目");
        long minutes=p.questions().stream().filter(QuestionDraft::selected)
                .map(QuestionDraft::estimatedMinutes).filter(Objects::nonNull).mapToLong(Integer::longValue).sum();
        require(minutes<=p.minutes(),"已选题目预计用时超过测验时长");
    }
}
