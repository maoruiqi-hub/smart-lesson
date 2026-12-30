package com.smartcourse.backend.service;

import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.TeachingRecord;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.TeachingController.LessonData;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Stream;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import static com.smartcourse.backend.service.TeachingWorkspace.*;

/** Short formative questions are lesson snapshots. They never change the gradebook. */
@RestController
@RequestMapping("/api")
public class ClassroomChecks {
    private final TeachingWorkspace ws;
    private final ClassStudentRepository members;
    private final TeachingScope scope;

    private final UserRepository users;

    ClassroomChecks(UserRepository users, TeachingWorkspace ws, ClassStudentRepository members, TeachingScope scope) {
        this.users=users;
        this.ws=ws;
        this.members=members;
        this.scope=scope;
    }

    public record Draft(Long classId,String lessonKey,long revision,Long taskId,String type,
                        List<Integer> first,List<Integer> retest) {}
    public record Publish(Draft draft,String stamp) {}
    public record Exercise(String question,int expected,int alternative,String mistake,String hint,String reasoning) {}
    public record Preview(String stamp,Draft draft,String title,Long nodeId,String node,String sourceTask,
                          Exercise first,Exercise retest,boolean distinguishable) {}
    record Activity(Preview preview,String opened,String closed,String feedback,String plannedStart,String sourceCheck) {}
    public record Feedback(Long classId,String text) {}
    public record Answer(Long classId,String stage,Integer value,String confidence,boolean example,List<Integer> outputRows,List<Integer> steps) {
        public Answer(Long classId,String stage,Integer value,String confidence,boolean example,List<Integer> outputRows){
            this(classId,stage,value,confidence,example,outputRows,null);
        }
    }
    public record Mark(int value,boolean correct,String confidence,String time,boolean example,
                       List<Integer> outputRows,String evidence,List<Integer> steps) {}
    public record Learner(Long studentId,String name,Mark first,Mark support,Mark retest) {}

    static List<Integer> states(String type,List<Integer> input){
        if(TraceExercises.supports(type))return TraceExercises.run(type,input).correct();
        var result=new ArrayList<Integer>();
        int state=0;
        var seen=new HashSet<Integer>();
        for(int n:input){
            switch(type){
                case "SUM" -> state+=n;
                case "UNIQUE" -> {seen.add(n);state=seen.size();}
                case "POSITIVE" -> {if(n>0)state++;}
                default -> throw new BusinessException(400,"不支持该推演类型");
            }
            result.add(state);
        }
        return result;
    }

    static String explainSteps(String type,List<Integer> input,List<Integer> steps){
        if(TraceExercises.supports(type))return TraceExercises.run(type,input).explain(steps);
        var target=states(type,input);
        int i=0;
        while(i<input.size() && steps.get(i).equals(target.get(i)))i++;
        if(i==input.size())return "各步正确";
        String why="填了 "+steps.get(i)+"，预期 "+target.get(i)+"，待追问";
        if("SUM".equals(type)&&steps.equals(input))why="每轮覆盖累加值";
        if("UNIQUE".equals(type)&&steps.equals(java.util.stream.IntStream.rangeClosed(1,input.size()).boxed().toList()))
            why="重复值也计数";
        if("POSITIVE".equals(type)){
            var includingZero=states(type,input.stream().map(n->n==0?1:n).toList());
            if(steps.equals(includingZero))why="零也计为正数";
            else if(steps.equals(states(type,input.stream().map(Math::abs).toList())))why="非零都计数";
        }
        return "第 "+(i+1)+" 步起不符，"+why;
    }

    static Mark evaluate(Answer a,Preview p){
        boolean retest="RETEST".equals(a.stage());
        int expected=(retest?p.retest():p.first()).expected();
        boolean correct=expected==a.value();
        var out=a.outputRows();
        String evidence=null;
        var input=retest?p.draft().retest():p.draft().first();
        var type=p.draft().type();
        var steps=a.steps();
        check(steps!=null||out!=null,"请逐行或逐步填写作答过程");
        if(steps!=null){
            check(!"JOIN".equals(type) && out==null && steps.size()==input.size()
                && steps.stream().allMatch(v->v!=null && v>=-999 && v<=999),"每一步请填写 -999 至 999 的整数");
            check(steps.get(steps.size()-1).equals(a.value()),"末步应与最终答案一致");
            evidence=explainSteps(type,input,steps);
            correct=correct && steps.equals(states(type,input));
        }
        if(out!=null){
            check("JOIN".equals(p.draft().type()) && out.size()==input.size()
                && out.stream().allMatch(n->n!=null && n>=0 && n<=99),"每个左表行请填写 0 至 99 的输出行数");
            var target=input.stream().map(n->Math.max(n,1)).toList();
            if(out.stream().mapToInt(Integer::intValue).sum()!=a.value()) evidence="合计与逐行不符";
            else if(out.equals(target)) evidence="逐行正确";
            else if(out.equals(input)) evidence="漏留未匹配行";
            else if(out.stream().allMatch(n->n==1)) evidence="漏展开重复匹配";
            else if(out.equals(input.stream().map(n->Math.min(1,n)).toList())) evidence="漏留且漏展开";
            else evidence="其他配对，待核对";
            correct=correct && out.equals(target);
        }
        return new Mark(a.value(),correct,a.confidence(),LocalDateTime.now().toString(),a.example(),out,evidence,steps);
    }
    record Attempt(Mark first,Mark support,Mark retest) {
        String stage(){
            if(first==null)return "FIRST";
            if((!first.correct() || "UNSURE".equals(first.confidence()) || first.example()) && support==null && retest==null)return "SUPPORT";
            return retest==null?"RETEST":"DONE";
        }
        Attempt submit(Answer a,Preview p){
            if(!stage().equals(a.stage()))throw new BusinessException(409,"作答阶段已更新，请刷新");
            check(a.value()!=null && Math.abs((long)a.value())<=100000,"请填写有效整数");
            check("SURE".equals(a.confidence()) || "UNSURE".equals(a.confidence()),"请说明是否有把握");
            var mark=evaluate(a,p);
            return switch(stage()){
                case "FIRST" -> new Attempt(mark,null,null);
                case "SUPPORT" -> new Attempt(first,mark,null);
                case "RETEST" -> new Attempt(first,support,mark);
                default -> throw new BusinessException(409,"已经完成复测");
            };
        }
    }
    public record StudentCard(String id,Long classId,Long taskId,String title,Long nodeId,String node,String stage,
                              String question,String hint,Boolean firstCorrect,Boolean supportCorrect,
                              Boolean retestCorrect,String review,String feedback,List<Integer> matches,String type,List<Integer> inputs) {}
    public record Counts(long submitted,long correct,long unsure) {}
    public record Report(Preview preview,String opened,String closed,int enrolled,Counts first,Counts support,
                         Counts retest,long recovered,long missedAgain,long alternativeAnswers,int unanswered,long examples,String feedback,List<Learner> learners,String plannedStart,String sourceCheck) {}

    static Exercise exercise(String type,List<Integer> numbers){
        if(TraceExercises.supports(type)){
            int limit="PAIR".equals(type)?2999:99;
            check(numbers!=null&&numbers.size()>=2&&numbers.size()<=8&&numbers.stream().allMatch(n->n!=null&&Math.abs((long)n)<=limit),"请核对输入范围，每题 2 至 8 步");
            return TraceExercises.run(type,numbers).exercise();
        }
        check(numbers!=null && numbers.size()>=2 && numbers.size()<=8 &&
            numbers.stream().allMatch(n->n!=null && n>=-99 && n<=99),"每题需要 2 至 8 个整数，范围为 -99 到 99");
        var sum=numbers.stream().mapToInt(Integer::intValue).sum();
        var text=numbers.toString();
        if("JOIN".equals(type)){
            check(numbers.stream().allMatch(n->n>=0),"匹配次数不能为负");
            var missing=Collections.frequency(numbers,0);
            return new Exercise("左表各行在右表的匹配次数依次为 "+text+"。执行 left join 后共有多少行？",
                sum+missing,sum,"只累加匹配次数，漏掉未匹配的左表行。","逐行检查匹配次数为 0 的情况。左连接会保留左表中的每一行。",
                "逐行输出 "+numbers.stream().map(n->Math.max(1,n)).toList()+"。匹配产生 "+sum+" 行，另有 "+missing+" 行没有匹配，合计 "+(sum+missing)+" 行。");
        }
        if("SUM".equals(type)){
            var last=numbers.get(numbers.size()-1);
            return new Exercise("初始 s = 0，依次遍历 "+text+"，每轮执行 s += n。结束时 s 是多少？",
                sum,last,"把 s += n 误写成 s = +n，仅留下最后一个数。","把 += 展开为 s = s + n，记录每一轮的 s。",
                "各项相加为 "+sum+"，直接覆盖才会得到末项 "+last+"。");
        }
        if("POSITIVE".equals(type)){
            int count=(int)numbers.stream().filter(n->n>0).count();
            return new Exercise("初始 count = 0，依次遍历 "+text+"，只在 n > 0 时执行 count += 1。结束时 count 是多少？",
                count,count+Collections.frequency(numbers,0),"把 n > 0 看成 n >= 0，或把所有非零值都计入。","逐项代入条件，特别检查 0 和负数。",
                "逐步计数 "+states(type,numbers)+"。含零计数为 "+(count+Collections.frequency(numbers,0))+
                "，非零计数为 "+(numbers.size()-Collections.frequency(numbers,0))+"。");
        }
        check("UNIQUE".equals(type),"请选择可验算的题型");
        int count=new HashSet<>(numbers).size();
        return new Exercise("给定 values = "+text+"，len(set(values)) 的结果是多少？",
            count,numbers.size(),"把原列表长度当作去重后的长度。","相同的值在集合中只保留一份。",
            "不同的值有 "+new TreeSet<>(numbers)+"，共 "+count+" 个。");
    }

    // The same checks apply at preview and publication, including custom input.
    static boolean discriminates(String type,List<Integer> ns,Exercise q){
        if(TraceExercises.supports(type))return TraceExercises.run(type,ns).distinct();
        if(q.expected()==q.alternative())return false;
        return switch(type){
            case "JOIN" -> q.expected()!=ns.size();
            case "POSITIVE" -> Collections.min(ns)<0 && Collections.max(ns)>1;
            case "UNIQUE" -> {
                int runs=1;
                for(int i=1;i<ns.size();i++)if(!ns.get(i).equals(ns.get(i-1)))runs++;
                yield runs!=q.expected();
            }
            case "SUM" -> ns.size()>=3 && Collections.min(ns)<0 && Collections.max(ns)>0
                && q.expected()!=ns.get(ns.size()-1)+ns.get(ns.size()-2)
                && q.expected()!=ns.stream().mapToLong(Integer::longValue).reduce(1L,(a,b)->a*b);
            default -> false;
        };
    }

    static boolean sameData(List<Integer> a,List<Integer> b){
        return a.stream().sorted().toList().equals(b.stream().sorted().toList());
    }

    private Preview build(Draft draft){
        check(draft!=null && draft.lessonKey()!=null && !draft.lessonKey().isBlank(),"请选择课次");
        var teacher=ws.access.teacherId();
        check("OPEN".equals(ws.access.manage(draft.classId()).getStatus()),"请选择开放教学班");
        var row=ws.find(teacher,"LESSON",draft.lessonKey());
        var lesson=JSON.convertValue(data(row),LessonData.class);
        if(!draft.classId().equals(lesson.classId()))throw ClassAccess.denied();
        if(lesson.revision()!=draft.revision())throw new BusinessException(409,"课次已变更，请刷新");
        check(lesson.nodeId()!=null,"请先为课次关联知识点");
        ws.binding.directory().validate(List.of(lesson.nodeId()),List.of(),true);
        var node=ws.binding.directory().byId().get(lesson.nodeId()).getNodeName();
        String task="";
        if(draft.taskId()!=null){
            var t=scope.manage(draft.taskId());
            check(t.getClassId().equals(draft.classId()) && !"DRAFT".equals(t.getStatus())
                && KnowledgeBindingService.parse(t.getKnowledgeNodeIdsJson()).contains(lesson.nodeId()),"请选择本班同知识点的正式任务");
            task=t.getTaskTitle();
        }
        var a=exercise(draft.type(),draft.first());
        var b=exercise(draft.type(),draft.retest());
        boolean valid=!sameData(draft.first(),draft.retest()) && a.expected()!=b.expected() && discriminates(draft.type(),draft.first(),a)
            && discriminates(draft.type(),draft.retest(),b);
        var stamp=digest(encode(List.of(teacher,draft,lesson.nodeId(),node,task,a,b)));
        return new Preview(stamp,draft,lesson.title(),lesson.nodeId(),node,task,a,b,valid);
    }

    @PostMapping("/teacher/teaching/checks/preview")
    @Transactional(readOnly=true)
    public ApiResponse<Preview> preview(@RequestBody Draft request){return ApiResponse.success(build(request));}

    @PostMapping("/teacher/teaching/checks")
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public ApiResponse<String> publish(@RequestBody Publish request){
        ws.binding.lock();
        var p=build(request.draft());
        if(!p.stamp().equals(request.stamp()))throw new BusinessException(409,"请再次验题");
        check(p.distinguishable(),"两题都要能区分常见错误，复测答案也必须改变");
        var teacher=ws.access.teacherId();
        var existing=ws.records.findByTeacherAndCourseAndKindAndRecordKey(teacher,ws.course.courseId(),"CHECK",p.stamp());
        if(existing.isEmpty()){
            var next=p.draft();
            boolean reused=inClass(teacher,next.classId()).stream().map(a->a.preview().draft())
                .filter(d->next.type().equals(d.type()))
                .anyMatch(d->sameData(next.retest(),d.first()) || sameData(next.retest(),d.retest()));
            check(!reused,"本班已用过这组复测数据，请更换后重新验题");
            var lesson=JSON.convertValue(data(ws.find(teacher,"LESSON",next.lessonKey())),LessonData.class);
            ws.save(teacher,"CHECK",p.stamp(),new Activity(p,LocalDateTime.now().toString(),null,null,
                lesson.start(),lesson.sourceCheck()),null);
        }
        return ApiResponse.success(p.stamp());
    }

    private Activity decode(TeachingRecord r){
        var a=JSON.convertValue(data(r),Activity.class);
        var p=a.preview();
        if(p.nodeId()!=null)return a;
        // Early local snapshots stored the node name only. Resolve the exact revision, never a newer lesson.
        var d=p.draft();
        var prior=ws.records.findByTeacherAndCourseAndKindAndRecordKey(r.teacher,r.course,"LESSON",d.lessonKey())
            .filter(l->data(l).path("revision").asLong()==d.revision())
            .or(()->ws.records.findByTeacherAndCourseAndKindAndRecordKey(r.teacher,r.course,
                "LESSON_HISTORY",d.lessonKey()+"-"+d.revision()));
        if(prior.isEmpty())return a;
        var lesson=JSON.convertValue(data(prior.get()),LessonData.class);
        if(!lesson.classId().equals(d.classId()) || lesson.revision()!=d.revision())return a;
        return new Activity(new Preview(p.stamp(),d,p.title(),lesson.nodeId(),p.node(),p.sourceTask(),
            p.first(),p.retest(),p.distinguishable()),a.opened(),a.closed(),a.feedback(),a.plannedStart(),a.sourceCheck());
    }
    private Attempt attempt(TeachingRecord r){return JSON.convertValue(data(r),Attempt.class);}
    private List<Activity> inClass(Long teacher,Long room){
        return ws.mine(teacher,"CHECK").stream().map(this::decode).filter(a->room.equals(a.preview().draft().classId())).toList();
    }

    private Counts counts(Stream<Mark> items){
        var marks=items.filter(Objects::nonNull).toList();
        return new Counts(marks.size(),marks.stream().filter(Mark::correct).count(),
            marks.stream().filter(m->"UNSURE".equals(m.confidence())).count());
    }
    @GetMapping("/teacher/teaching/checks")
    @Transactional(readOnly=true)
    public ApiResponse<List<Report>> reports(@RequestParam Long classId){
        var teacher=ws.access.manage(classId).getTeacherId();
        var enrolled=members.findByClassIdAndDeletedFalse(classId).stream().filter(m->"ACTIVE".equals(m.getStatus())).toList();
        var names=new HashMap<Long,String>();
        users.findAllById(enrolled.stream().map(m->m.getStudentId()).toList())
            .forEach(u->names.put(u.getId(),u.getRealName()));
        var activities=inClass(teacher,classId);
        var byCheck=new HashMap<String,Map<String,Attempt>>();
        if(!activities.isEmpty()){
            var stamps=new HashSet<String>();
            for(var activity:activities)stamps.add(activity.preview().stamp());
            for(var row:ws.mine(teacher,"RESPONSE")){
                int dash=row.recordKey.lastIndexOf('-');
                if(dash<=0)continue;
                String stamp=row.recordKey.substring(0,dash);
                if(!stamps.contains(stamp))continue;
                byCheck.computeIfAbsent(stamp,x->new HashMap<>()).put(row.recordKey,attempt(row));
            }
        }
        var results=new ArrayList<Report>();
        for(var activity:activities){
            var p=activity.preview();
            var attempts=byCheck.getOrDefault(p.stamp(),Map.of());
            var rows=new ArrayList<Attempt>();
            var learners=new ArrayList<Learner>();
            for(var member:enrolled){
                var id=member.getStudentId();
                var r=attempts.get(p.stamp()+"-"+id);
                if(r!=null)rows.add(r);
                else r=new Attempt(null,null,null);
                learners.add(new Learner(id,names.get(id),r.first(),r.support(),r.retest()));
            }
            results.add(new Report(p,activity.opened(),activity.closed(),enrolled.size(),
                counts(rows.stream().map(Attempt::first)),counts(rows.stream().map(Attempt::support)),
                counts(rows.stream().map(Attempt::retest)),
                rows.stream().filter(r->!r.first().correct() && r.retest()!=null && r.retest().correct()).count(),
                rows.stream().filter(r->!r.first().correct() && r.retest()!=null && !r.retest().correct()).count(),
                rows.stream().filter(r->r.first().value()==p.first().alternative()).count(),
                enrolled.size()-rows.size(),
                rows.stream().filter(r->Stream.of(r.first(),r.support(),r.retest()).anyMatch(m->m!=null && m.example())).count(),
                activity.feedback(),learners,activity.plannedStart(),activity.sourceCheck()));
        }
        return ApiResponse.success(results);
    }

    private TeachingRecord locked(Long teacher,Long room,String id){
        var record=ws.records.findLockedByTeacherAndCourseAndKindAndRecordKey(teacher,ws.course.courseId(),"CHECK",id)
            .orElseThrow(()->new BusinessException(404,"找不到课堂练习"));
        if(!room.equals(decode(record).preview().draft().classId()))throw ClassAccess.denied();
        return record;
    }

    @PostMapping("/teacher/teaching/checks/{id}/close")
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public ApiResponse<Void> close(@PathVariable String id,@RequestParam Long classId){
        var record=locked(ws.access.manage(classId).getTeacherId(),classId,id);
        var a=decode(record);
        if(a.closed()==null)record.payload=encode(new Activity(a.preview(),a.opened(),LocalDateTime.now().toString(),a.feedback(),a.plannedStart(),a.sourceCheck()));
        return ApiResponse.success();
    }

    @PostMapping("/teacher/teaching/checks/{id}/feedback")
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public ApiResponse<Void> feedback(@PathVariable String id,@RequestBody Feedback request){
        var record=locked(ws.access.manage(request.classId()).getTeacherId(),request.classId(),id);
        var a=decode(record);
        check(request.text()!=null && !request.text().isBlank() && request.text().length()<=300,"请填写 1 至 300 字的讲评");
        record.payload=encode(new Activity(a.preview(),a.opened(),a.closed(),request.text().strip(),a.plannedStart(),a.sourceCheck()));
        return ApiResponse.success();
    }

    private static String trace(Mark m){
        if(m==null)return "";
        if(m.steps()!=null)return " 你的记录 "+m.steps()+"（"+m.evidence()+"）。";
        return " 你填了 "+m.value()+(m.outputRows()==null?"":"，逐行 "+m.outputRows()+"（"+m.evidence()+"）")+"。";
    }

    private static String solution(String type,List<Integer> input){
        return switch(type){
            case "SUM","UNIQUE" -> " 各步结果 "+states(type,input)+"。";
            default -> "";
        };
    }

    private StudentCard card(Activity activity,Attempt result){
        var p=activity.preview();
        boolean partial=activity.closed()!=null && result.first()!=null && result.retest()==null;
        var stage=partial?"CLOSED":result.stage();
        var done=partial||stage.equals("DONE");
        var d=p.draft();
        return new StudentCard(p.stamp(),d.classId(),d.taskId(),p.title(),p.nodeId(),p.node(),stage,
            done?null:stage.equals("RETEST")?p.retest().question():p.first().question(),
            stage.equals("SUPPORT")?p.first().hint():null,
            result.first()==null?null:result.first().correct(),
            result.support()==null?null:result.support().correct(),
            result.retest()==null?null:result.retest().correct(),
            done?"首题"+p.first().question()+" "+p.first().reasoning()+solution(d.type(),d.first())+trace(result.first())+(result.support()==null?"":" 提示后"+trace(result.support()))
                +(partial?"\n复测未完成，未计为错误。":"\n复测"+p.retest().question()+" "+p.retest().reasoning()+solution(d.type(),d.retest())+trace(result.retest())):null,done?activity.feedback():null,
            done || !"JOIN".equals(d.type())?null:stage.equals("RETEST")?d.retest():d.first(),
            d.type(),done || "JOIN".equals(d.type())?null:stage.equals("RETEST")?d.retest():d.first());
    }
    @GetMapping("/student/checks")
    @Transactional(readOnly=true)
    public ApiResponse<List<StudentCard>> available(@RequestParam Long classId){
        var student=ws.access.studentId();
        var teacher=ws.access.read(classId).getTeacherId();
        var activities=inClass(teacher,classId);
        var byKey=new HashMap<String,Attempt>();
        if(!activities.isEmpty()){
            var keys=activities.stream().map(a->a.preview().stamp()+"-"+student).toList();
            for(var row:ws.records.findByTeacherAndCourseAndKindAndRecordKeyInAndDeletedFalse(
                teacher,ws.course.courseId(),"RESPONSE",keys))byKey.put(row.recordKey,attempt(row));
        }
        var cards=new ArrayList<StudentCard>();
        for(var a:activities){
            var p=a.preview();
            var response=byKey.get(p.stamp()+"-"+student);
            if(a.closed()==null || (response!=null && response.first()!=null))
                cards.add(card(a,response!=null?response:new Attempt(null,null,null)));
        }
        return ApiResponse.success(cards);
    }
    @PostMapping("/student/checks/{id}/answers")
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public ApiResponse<StudentCard> answer(@PathVariable String id,@RequestBody Answer request){
        var student=ws.access.studentId();
        var teacher=ws.access.read(request.classId()).getTeacherId();
        var a=decode(locked(teacher,request.classId(),id));
        if(a.closed()!=null)throw new BusinessException(409,"本次练习已结束");
        String key=id+"-"+student;
        var row=ws.records.findByTeacherAndCourseAndKindAndRecordKey(teacher,ws.course.courseId(),"RESPONSE",key);
        var before=row.map(this::attempt).orElse(new Attempt(null,null,null));
        var updated=before.submit(request,a.preview());
        if(row.isPresent())row.get().payload=encode(updated);
        else ws.save(teacher,"RESPONSE",key,updated,null);
        return ApiResponse.success(card(a,updated));
    }
}
