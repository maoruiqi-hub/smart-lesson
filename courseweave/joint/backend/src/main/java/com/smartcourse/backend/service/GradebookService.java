package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.*;
import com.smartcourse.backend.repository.*;
import com.smartcourse.backend.service.GradeSource.Key;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static com.smartcourse.backend.service.GradeMath.*;
import static com.smartcourse.backend.service.GradeSource.*;

@Service
@Transactional(readOnly=true)
public class GradebookService {
    private final ClassAccess access;
    private final GradeItemRepository grades;
    private final LearningTaskRepository tasks;
    private final ClassStudentRepository members;
    private final UserRepository users;
    private final EntityManager em;
    private final GradeWeights settings;
    private final GradeFeedback feedback;

    public GradebookService(ClassAccess access, GradeItemRepository grades, LearningTaskRepository tasks,
                            ClassStudentRepository members, UserRepository users, EntityManager em,
                            GradeWeights settings, GradeFeedback feedback) {
        this.access=access;
        this.grades=grades;
        this.tasks=tasks;
        this.members=members;
        this.users=users;
        this.em=em;
        this.settings=settings;
        this.feedback=feedback;
    }
    public record Filter(String keyword, String taskType, Long taskId, String status, BigDecimal minScore,
                         BigDecimal maxScore, Long studentId, Integer page, Integer pageSize, String sort) {
        public static Filter all() { return new Filter(null,null,null,null,null,null,null,null,null,null); }
        boolean matches(LearningTask t) {
            return (taskId==null || taskId.equals(t.getId())) && (empty(taskType) || taskType.equals(t.getTaskType()));
        }
        boolean matches(Entry e) {
            if(!empty(taskType) && !taskType.equals(e.taskType()) || taskId!=null && !taskId.equals(e.taskId())) return false;
            if(empty(status)) return true;
            return switch(status) {
                case "PUBLISHED" -> e.published();
                case "UNPUBLISHED" -> !e.published();
                default -> status.equals(e.status());
            };
        }
        private static boolean empty(String s){ return s==null || s.isBlank(); }
        boolean restricted() { return taskId!=null || !empty(status) || !empty(taskType); }
        boolean scoreInRange(BigDecimal v) {
            return (minScore==null || v!=null && v.compareTo(minScore)>=0)
                    && (maxScore==null || v!=null && v.compareTo(maxScore)<=0);
        }
    }
    public record Entry(Long taskId,String taskTitle,String taskType,String component,boolean published,boolean counted,
                        String status,BigDecimal score,BigDecimal totalScore,BigDecimal percent,Long sourceId,Long gradeId,
                        LocalDateTime submittedAt,LocalDateTime gradedAt,LocalDateTime publishedAt,LocalDateTime correctedAt,String comment) {}
    public record Student(Long studentId,String studentNo,String name,BigDecimal stageScore,BigDecimal finalScore,
                          BigDecimal completedWeight,int publishedCount,List<Component> components,
                          List<Entry> records,Entry record) {}
    public record Summary(BigDecimal stageScore,BigDecimal finalScore,BigDecimal completedWeight,int publishedCount) {}
    public record Task(Long taskId,String taskTitle,String taskType,String component,BigDecimal totalScore,
                       boolean published,LocalDateTime startAt,LocalDateTime deadlineAt,Long paperId,
                       int expected,int submitted,int pending,int graded,int released,
                       BigDecimal average,BigDecimal highest,BigDecimal lowest,BigDecimal passRate,BigDecimal excellentRate) {}
    public record Trend(Long taskId,String taskTitle,String taskType,LocalDateTime date,BigDecimal average,
                        BigDecimal passRate,BigDecimal excellentRate,BigDecimal score) {}
    public record Book(Long classId,String className,String semester,int version,List<Weight> weights,List<Weight> defaults,
                       List<Student> students,int total,int page,int pageSize,Stats stats,List<Task> tasks,List<Trend> trend) {}

    public record Submission(Long id,Long taskId,Long studentId,String status,LocalDateTime submittedAt,
                             BigDecimal score,LocalDateTime gradedAt,String comment) {}
    private record Scope(TeachingClass tc, List<LearningTask> tasks, Set<Long> ids, Map<Key,GradeItem> grades,
                         Map<Key,Submission> work,GradeWeights.Configuration config,boolean teacher) {}

    private List<LearningTask> tasks(Long id) {
        return tasks.findByClassIdAndDeletedFalse(id).stream().filter(t->!"DRAFT".equals(t.getStatus()))
                .sorted(Comparator.comparing(GradebookService::date,Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(LearningTask::getId)).toList();
    }
    private static LocalDateTime date(LearningTask t) {
        return t.getStartAt()!=null?t.getStartAt():t.getCreatedAt()!=null?t.getCreatedAt():t.getDeadlineAt();
    }

    // Project statuses only. Answer JSON and submitted text are fetched exclusively for an authorised detail.
    private Map<Key,Submission> work(List<LearningTask> list, Set<Long> roster) {
        Map<Key,Submission> found=new HashMap<>();
        if(list.isEmpty() || roster.isEmpty()) return found;
        for (boolean exam:List.of(true,false)) {
            var ids=list.stream().filter(t->exam=="EXAM".equals(t.getTaskType())).map(LearningTask::getId).toList();
            if(ids.isEmpty()) continue;
            String query=exam ?
                    "select a.id,a.taskId,a.studentId,a.status,a.submittedAt,a.totalScore,a.submittedAt,cast(null as string) from ExamAttempt a where a.taskId in :tasks" :
                    "select a.id,a.taskId,a.studentId,a.status,a.submitAt,a.score,a.gradedAt,a.teacherComment from TaskSubmission a where a.taskId in :tasks and a.deleted=false";
            for (var s:em.createQuery(query+" order by a.id",Submission.class).setParameter("tasks",ids).getResultList()) {
                if(roster.contains(s.studentId())) found.put(new Key(s.taskId(),s.studentId()),s);
            }
        }
        return found;
    }

    private Scope scope(Long classId,Long studentId,boolean summaryOnly) {
        TeachingClass tc=access.read(classId);
        boolean teacher=access.isTeacher();
        if(!teacher && studentId!=null && !studentId.equals(access.studentId())) throw ClassAccess.denied();
        if(studentId!=null) access.studentIn(classId,studentId);
        List<LearningTask> list=tasks(classId);
        var config=GradeWeights.read(tc,list);
        Set<Long> roster=new TreeSet<>();
        if(summaryOnly && studentId!=null) roster.add(studentId);
        else members.findByClassIdAndDeletedFalse(classId).stream().filter(m->"ACTIVE".equals(m.getStatus()))
                .map(ClassStudent::getStudentId).forEach(roster::add);
        List<GradeItem> candidates=summaryOnly && studentId!=null ? grades.findByClassIdAndStudentId(classId,studentId)
                : grades.findByClassId(classId);
        Map<Key,GradeItem> rows=new HashMap<>();
        for(var g:official(candidates,list,classId)) if(roster.contains(g.getStudentId()))
            rows.put(new Key(g.getTaskId(),g.getStudentId()),g);
        includeHistoricalExams(list,roster,rows,summaryOnly ? studentId : null);
        return new Scope(tc,list,roster,rows,summaryOnly ? Map.of():work(list,roster),config,teacher);
    }

    private static String state(LearningTask t, GradeItem g, Submission s, LocalDateTime now) {
        if(g!=null) {
            if("EXEMPT".equals(g.getOutcome())) return "EXEMPT";
            if(!valid(g)) return "UNKNOWN";
            if(g.getCorrectedAt()!=null) return "CORRECTED";
            if("MISSING".equals(g.getOutcome()) || "ABSENT".equals(g.getOutcome())) return g.getOutcome();
            return "PUBLISHED";
        }
        if(published(t)) return "UNKNOWN";
        if(t.getStartAt()!=null && now.isBefore(t.getStartAt())) return "UPCOMING";
        if(s!=null) {
            if("IN_PROGRESS".equals(s.status())) return "IN_PROGRESS";
            if("GRADED".equals(s.status()) && s.score()!=null) return "READY";
            if(s.submittedAt()!=null) return "PENDING";
        }
        return t.getDeadlineAt()!=null && !now.isBefore(t.getDeadlineAt())
                ? "EXAM".equals(t.getTaskType())?"ABSENT":"MISSING":"NOT_SUBMITTED";
    }
    private Entry entry(Scope sc,LearningTask t,Long uid,LocalDateTime now) {
        Key key=new Key(t.getId(),uid);
        var g=sc.grades.get(key);
        var s=sc.work.get(key);
        String status=state(t,g,s,now);
        boolean marked=sc.teacher && "READY".equals(status);
        BigDecimal score=valid(g)?g.getScore():marked?s.score():null;
        BigDecimal max=g==null?t.getTotalScore():g.getTotalScore();
        String component=component(t);
        boolean counted=valid(g) && sc.config.weights().stream().anyMatch(w->w.label().equals(component)&&w.value().signum()>0);
        return new Entry(t.getId(),t.getTaskTitle(),t.getTaskType(),component,g!=null,counted,status,
                score,max,out(ratio(score,max)),g!=null?g.getSourceId():s!=null?s.id():null,
                g==null?null:g.getId(),s==null?null:s.submittedAt(),g!=null?g.getGradedAt():marked?s.gradedAt():null,
                g==null?null:g.getPublishedAt(),g==null?null:g.getCorrectedAt(),
                s!=null && (sc.teacher || valid(g) && Objects.equals(g.getSourceId(),s.id()))?s.comment():null);
    }
    private static Scores scores(Scope scope,Long uid) {
        List<Mark> marks=new ArrayList<>();
        for(var t:scope.tasks) {
            var g=scope.grades.get(new Key(t.getId(),uid));
            if(g!=null) marks.add(new Mark(component(t),g.getScore(),g.getTotalScore(),"EXEMPT".equals(g.getOutcome())));
        }
        return calculate(scope.config.weights(),marks);
    }
    public Summary studentSummary(Long classId,Long studentId) {
        Scope sc=scope(classId,studentId,true);
        Scores score=scores(sc,studentId);
        return new Summary(score.stageScore(),score.finalScore(),score.completedWeight(),
                (int)sc.grades.values().stream().filter(GradeSource::valid).count());
    }

    private static final class Totals {
        int submitted,pending,graded,released;
        List<BigDecimal> scores=new ArrayList<>();
        void add(Entry e) {
            if(e.submittedAt()!=null) submitted++;
            if("PENDING".equals(e.status())) pending++;
            if(e.submittedAt()!=null && e.score()!=null) graded++;
            if(e.published()) released++;
            if(e.percent()!=null) scores.add(e.percent());
        }
        Task task(LearningTask t, int size) {
            Stats x=stats(scores,size,0,0);
            return new Task(t.getId(),t.getTaskTitle(),t.getTaskType(),component(t),t.getTotalScore(),published(t),
                    t.getStartAt(),t.getDeadlineAt(),t.getPaperId(),size,submitted,pending,graded,released,
                    x.average(),x.highest(),x.lowest(),x.passRate(),x.excellentRate());
        }
    }
    private static BigDecimal metric(Student row,Filter f) {
        return f.taskId()==null?row.stageScore():row.record()==null?null:row.record().percent();
    }
    public Book read(Long classId,Filter filter) { return read(classId,filter,false); }

    public Book read(Long classId,Filter f,boolean export) {
        if(export) access.manage(classId);
        Scope sc=scope(classId,f.studentId(),false);
        Long target=sc.teacher?f.studentId():access.studentId();
        if(f.taskId()!=null && sc.tasks.stream().noneMatch(t->t.getId().equals(f.taskId()))) throw ClassAccess.denied();
        int page=f.page()==null?1:f.page(), limit=f.pageSize()==null?20:f.pageSize();
        if(page<1 || limit<1 || limit>1000 || f.minScore()!=null && f.maxScore()!=null && f.minScore().compareTo(f.maxScore())>0)
            throw invalid("分页或分数范围无效");
        if(!sc.teacher && (!Filter.empty(f.keyword()) || f.minScore()!=null || f.maxScore()!=null))
            throw invalid("学生仅可查看本人成绩");
        Set<Long> names=target==null?sc.ids:Set.of(target);
        Map<Long,User> roster=users.findAllById(names).stream().collect(Collectors.toMap(User::getId,u->u));
        Map<Long,String> numbers=new HashMap<>();
        if(!names.isEmpty()) {
            for(var p:em.createQuery("select s from StudentProfile s where s.deleted=false and s.userId in :ids",StudentProfile.class)
                    .setParameter("ids",names).getResultList()) numbers.put(p.getUserId(),p.getStudentNo());
        }
        String term=Objects.toString(f.keyword(),"").strip().toLowerCase(Locale.ROOT);
        LocalDateTime now=ExamClock.now();
        Map<Long,Totals> totals=new LinkedHashMap<>();
        sc.tasks.forEach(t->totals.put(t.getId(),new Totals()));
        List<Student> rows=new ArrayList<>();
        List<Trend> trend=new ArrayList<>();
        Map<Long,Entry> individual=new HashMap<>();
        int pending=0,ready=0;
        for(Long uid:sc.ids) {
            boolean include=target==null || target.equals(uid);
            var person=roster.get(uid);
            String name=person==null?"":Objects.toString(person.getRealName(),"");
            String number=Objects.toString(numbers.get(uid),person==null?"":Objects.toString(person.getUsername(),""));
            if(!(name+" "+number).toLowerCase(Locale.ROOT).contains(term)) include=false;
            List<Entry> entries=new ArrayList<>();
            Entry record=null;
            int nPublished=0;
            for(var task:sc.tasks) {
                var e=entry(sc,task,uid,now);
                totals.get(task.getId()).add(e);
                if(!include) continue;
                if(e.published() && e.score()!=null) nPublished++;
                if(target!=null) individual.put(e.taskId(),e);
                if(!f.matches(e)) continue;
                if(sc.teacher || !"UPCOMING".equals(e.status()) || "EXAM".equals(e.taskType())) entries.add(e);
                if(f.restricted()) record=e;
            }
            if(!include || f.restricted() && entries.isEmpty()) continue;
            var scores=scores(sc,uid);
            Collections.reverse(entries);
            Student row=new Student(uid,number,name,scores.stageScore(),scores.finalScore(),scores.completedWeight(),
                    nPublished,scores.components(),target==null&&!export?null:entries,record);
            if(!f.scoreInRange(metric(row,f))) continue;
            for(var e:entries) {
                if("PENDING".equals(e.status())) pending++;
                if("READY".equals(e.status())) ready++;
            }
            rows.add(row);
        }
        if("asc".equals(f.sort()) || "desc".equals(f.sort())) {
            Comparator<BigDecimal> cmp="asc".equals(f.sort())? Comparator.naturalOrder():Comparator.reverseOrder();
            rows.sort(Comparator.comparing(r->metric(r,f),Comparator.nullsLast(cmp)));
        } else rows.sort(Comparator.comparing(Student::studentNo).thenComparing(Student::studentId));
        var summary=stats(rows.stream().map(r->metric(r,f)).toList(),sc.teacher?sc.ids.size():1,pending,ready);
        List<Task> taskRows=new ArrayList<>();
        for(var t:sc.tasks) {
            var task=totals.get(t.getId()).task(t,sc.ids.size());
            if(sc.teacher) taskRows.add(task);
            if(!Filter.empty(f.taskType()) && !f.taskType().equals(t.getTaskType())) continue;
            if(task.average()==null || !task.published() && !sc.teacher) continue;
            var e=individual.get(t.getId());
            if(!sc.teacher && (e==null || !e.published())) continue;
            trend.add(new Trend(t.getId(),t.getTaskTitle(),t.getTaskType(),date(t),task.average(),task.passRate(),
                    task.excellentRate(),e==null?null:e.percent()));
        }
        var slice=export?rows:rows.stream().skip((long)(page-1)*limit).limit(limit).toList();
        return new Book(classId,sc.tc.getClassName(),sc.tc.getSemester(),sc.config.version(),sc.config.weights(),
                sc.config.defaults(),slice,rows.size(),page,limit,summary,taskRows,trend);
    }

    public Map<String,Object> record(Long classId,Long taskId,Long studentId) {
        Long target=access.isTeacher()?studentId:access.self(studentId);
        if(target==null) throw invalid("请选择学生");
        Scope sc=scope(classId,target,false);
        var t=sc.tasks.stream().filter(q->q.getId().equals(taskId)).findFirst().orElseThrow(ClassAccess::denied);
        var e=entry(sc,t,target,ExamClock.now());
        if(!sc.teacher && !e.published()) throw new BusinessException(409,"成绩暂未发布");
        return feedback.detail(t,e,target,sc.teacher);
    }

    @Transactional
    public Book save(Long classId, List<Weight> weights, Integer version) {
        var tc=access.manage(classId);
        if(version==null) throw invalid("未提供配置版本");
        settings.save(tc,access.teacherId(),version,weights,tasks(classId));
        em.flush();
        return read(classId,Filter.all());
    }

    public List<GradeItem> officialFor(Long classId,Long studentId) {
        var sc=scope(classId,studentId,true);
        Map<Long,String> titles=new HashMap<>();
        sc.tasks.forEach(t->titles.put(t.getId(),t.getTaskTitle()));
        return sc.grades.values().stream().filter(GradeSource::valid)
                .filter(g->studentId==null || g.getStudentId().equals(studentId))
                .peek(g->g.setTaskTitle(titles.get(g.getTaskId())))
                .sorted(Comparator.comparing(GradeItem::getGradedAt,Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public record ExamScore(Long id,Long taskId,Long paperId,Long studentId,LocalDateTime submittedAt,BigDecimal score) {}

    // A few legacy releases only stored a graded exam attempt. Read it in bulk, without answer JSON.
    private void includeHistoricalExams(List<LearningTask> list, Set<Long> roster, Map<Key,GradeItem> rows, Long studentId) {
        if(roster.isEmpty()) return;
        Map<Long,LearningTask> missing=new HashMap<>();
        for(var task:list) {
            if(!published(task) || !"EXAM".equals(task.getTaskType()) || task.getPaperId()==null) continue;
            if(roster.stream().anyMatch(id->!rows.containsKey(new Key(task.getId(),id)))) missing.put(task.getId(),task);
        }
        if(missing.isEmpty()) return;
        String query="select a.id,a.taskId,a.paperId,a.studentId,a.submittedAt,a.totalScore from ExamAttempt a "
                +"where a.taskId in :tasks and a.status='GRADED' and a.submittedAt is not null";
        if(studentId!=null) query+=" and a.studentId=:student";
        var statement=em.createQuery(query,ExamScore.class).setParameter("tasks",missing.keySet());
        if(studentId!=null) statement.setParameter("student",studentId);
        Map<Key,ExamScore> candidates=new HashMap<>();
        Set<Key> ambiguous=new HashSet<>();
        for(var a:statement.getResultList()) {
            var key=new Key(a.taskId(),a.studentId());
            if(!roster.contains(a.studentId()) || rows.containsKey(key)) continue;
            if(candidates.put(key,a)!=null) ambiguous.add(key);
        }
        candidates.forEach((key,a)->{
            var task=missing.get(a.taskId());
            if(ambiguous.contains(key) || task==null || !task.getPaperId().equals(a.paperId())) return;
            GradeItem g=new GradeItem();
            g.setClassId(task.getClassId());
            g.setTaskId(task.getId());
            g.setStudentId(a.studentId());
            g.setSourceType("EXAM");
            g.setSourceId(a.id());
            g.setScore(a.score());
            g.setTotalScore(task.getTotalScore());
            g.setWeight(BigDecimal.ONE);
            g.setGradedAt(a.submittedAt());
            if(valid(g)) rows.put(key,g);
        });
    }

    public record Released(List<GradeItem> records, Scores scores) {}

    /** Same release and weight snapshot for both the old student list and its CSV download. */
    public Released studentRelease(Long classId,Long studentId) {
        if(studentId==null) throw invalid("请选择学生");
        Scope sc=scope(classId,studentId,true);
        List<GradeItem> result=new ArrayList<>();
        for(var t:sc.tasks) {
            var item=sc.grades.get(new Key(t.getId(),studentId));
            if(item==null) continue;
            if("EXEMPT".equals(item.getOutcome())) {
                // score is non-null in storage. Never expose the database placeholder as a real zero.
                GradeItem exempt=new GradeItem();
                exempt.setId(item.getId());
                exempt.setClassId(classId);
                exempt.setTaskId(t.getId());
                exempt.setStudentId(studentId);
                exempt.setSourceType(t.getTaskType());
                exempt.setTotalScore(item.getTotalScore());
                exempt.setOutcome("EXEMPT");
                exempt.setGradedAt(item.getGradedAt());
                exempt.setPublishedAt(item.getPublishedAt());
                item=exempt;
            } else if(!valid(item)) continue;
            item.setTaskTitle(t.getTaskTitle());
            result.add(item);
        }
        result.sort(Comparator.comparing(GradeItem::getGradedAt,Comparator.nullsLast(Comparator.reverseOrder())));
        return new Released(result,scores(sc,studentId));
    }

    /** Anonymous aggregate only. Teacher preview marks must never enter this calculation. */
    public Map<String,Object> releasedSummary(Long classId) {
        Scope sc=scope(classId,null,true);
        Stats x=stats(sc.ids.stream().map(uid->scores(sc,uid).stageScore()).toList(),sc.ids.size(),0,0);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("count",x.count());
        result.put("averageScore",x.average());
        result.put("maxScore",x.highest());
        result.put("minScore",x.lowest());
        result.put("passRate",x.passRate());
        result.put("distribution",x.distribution());
        long eligible=0, completed=0;
        List<Trend> trend=new ArrayList<>();
        for(var task:sc.tasks) {
            if(!published(task)) continue;
            List<BigDecimal> marks=new ArrayList<>();
            for(var uid:sc.ids) {
                var g=sc.grades.get(new Key(task.getId(),uid));
                if(!valid(g)) continue;
                eligible++;
                if(!"MISSING".equals(g.getOutcome()) && !"ABSENT".equals(g.getOutcome())) completed++;
                marks.add(out(ratio(g.getScore(),g.getTotalScore())));
            }
            if(marks.isEmpty()) continue;
            Stats byTask=stats(marks,sc.ids.size(),0,0);
            trend.add(new Trend(task.getId(),task.getTaskTitle(),task.getTaskType(),date(task),byTask.average(),
                    byTask.passRate(),byTask.excellentRate(),null));
        }
        result.put("trend",trend);
        result.put("taskCompletionRate",out(ratio(BigDecimal.valueOf(completed),BigDecimal.valueOf(eligible))));
        return result;
    }
}
