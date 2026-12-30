package com.smartcourse.backend.service;

import java.util.*;
import static com.smartcourse.backend.service.TeachingWorkspace.check;

/** Deterministic simulations. No course code or student input is executed. */
final class TraceExercises {
    static boolean supports(String type){
        return "PAIR".equals(type)||"LIST".equals(type)||"DICT".equals(type);
    }
    record Trace(String question,String hint,List<Integer> correct,Map<String,List<Integer>> errors,boolean bounded){
        ClassroomChecks.Exercise exercise(){
            var first=errors.entrySet().iterator().next();
            return new ClassroomChecks.Exercise(question,last(correct),last(first.getValue()),first.getKey(),hint,
                "各步结果 "+correct+"。"+hint);
        }
        boolean distinct(){
            if(!bounded)return false;
            var finals=new HashSet<Integer>();
            finals.add(last(correct));
            var paths=new HashSet<List<Integer>>();
            paths.add(correct);
            for(var v:errors.values()){
                if(!finals.add(last(v))||!paths.add(v))return false;
            }
            return true;
        }
        String explain(List<Integer> steps){
            if(steps==null||steps.size()!=correct.size())return "待追问";
            int k=0;
            while(k<correct.size()&&steps.get(k).equals(correct.get(k)))k++;
            if(k==correct.size())return "各步正确";
            int index=k,step=k+1,actual=steps.get(k),expected=correct.get(k);
            var exact=errors.entrySet().stream().filter(e->steps.equals(e.getValue())).map(Map.Entry::getKey).toList();
            if(!exact.isEmpty())
                return "第 "+step+" 步起不符（填了 "+actual+"，预期 "+expected+"），轨迹符合「"+String.join("」或「",exact)+"」，请核对思路";
            var atStep=errors.entrySet().stream().filter(e->e.getValue().get(index).equals(actual)).map(Map.Entry::getKey).toList();
            if(!atStep.isEmpty())
                return "第 "+step+" 步填了 "+actual+"，预期 "+expected+"，该步与「"+String.join("」或「",atStep)+"」一致"+(atStep.size()>1?"，仅凭该步无法区分错因":"")+"，待追问";
            return "第 "+step+" 步填了 "+actual+"，预期 "+expected+"，未命中预设误解，待追问";
        }
    }
    private static int last(List<Integer> values){return values.get(values.size()-1);}
    static Trace run(String type,List<Integer> input){
        var target=new ArrayList<Integer>();
        var other=new ArrayList<Integer>();
        var second=new ArrayList<Integer>();
        var errors=new LinkedHashMap<String,List<Integer>>();
        if("PAIR".equals(type)){
            var orders=new HashSet<Integer>();
            var ids=new HashSet<Integer>();
            var refunded=new HashSet<Integer>();
            var events=new ArrayList<String>();
            int count=0,loose=0;
            boolean crossShop=false,multiRefund=false;
            for(int n:input){
                int key=Math.abs(n),shop=key/1000,id=key%1000;
                check((shop==1||shop==2)&&id>=100,"首位 1 或 2 表示甲乙店，后三位为 100 至 999 的订单号。负号表示退款。");
                events.add((shop==1?"甲店":"乙店")+id+(n>0?"下单":"退款"));
                if(n>0){
                    check(orders.add(key),"同店同号只能下单一次，允许多次部分退款");
                    ids.add(id);
                }else{
                    if(orders.contains(key)){
                        count++;
                        if(!refunded.add(key))multiRefund=true;
                    }else if(ids.contains(id)){
                        crossShop=true;
                    }
                    if(ids.contains(id))loose++;
                }
                target.add(count);other.add(loose);second.add(refunded.size());
            }
            errors.put("只按订单号匹配，忽略门店",other);
            errors.put("同一订单的多笔退款只记一次",second);
            return new Trace(String.join(" → ",events)+"。每笔退款只匹配此前同店同号的订单，允许分次退款。逐步记录累计匹配的退款笔数。",
                "用（门店，订单号）查找已出现的订单，每笔匹配的退款都计一次。",target,errors,crossShop&&multiRefund);
        }
        if("LIST".equals(type)){
            var stack=new ArrayDeque<Integer>();
            var queue=new ArrayDeque<Integer>();
            boolean popped=false;
            for(int n:input){
                check(n>=0,"列表只接受正数和 0");
                if(n==0){
                    check(!stack.isEmpty(),"不能对空列表执行 pop()");
                    stack.removeLast();queue.removeFirst();
                    popped=true;
                }else{stack.addLast(n);queue.addLast(n);}
                target.add(stack.isEmpty()?0:stack.getLast());
                other.add(queue.isEmpty()?0:queue.getLast());
                second.add(stack.size());
            }
            errors.put("从列表头部删除",other);errors.put("记录列表长度",second);
            return new Trace("空列表依次处理 "+input+"。正数执行 append(n)，0 执行 pop()。逐步记录操作后的末项，空列表填 0。",
                "pop() 默认移除最后一项，记录删除后的末项。",target,errors,popped&&!stack.isEmpty());
        }
        var counts=new HashMap<Integer,Integer>();
        int streak=0;
        Integer prev=null;
        boolean nonAdjacentRepeat=false;
        for(int n:input){
            if(counts.containsKey(n)&&!Objects.equals(prev,n))nonAdjacentRepeat=true;
            streak=Objects.equals(prev,n)?streak+1:1;
            prev=n;
            target.add(counts.merge(n,1,Integer::sum));other.add(streak);second.add(counts.size());
        }
        errors.put("只计连续重复",other);errors.put("记录字典键数",second);
        return new Trace("从空字典 d 开始，依次遍历 "+input+"，执行 d[n] = d.get(n, 0) + 1。每步记录更新后的 d[n]。",
            "换键时保留先前的计数，再遇到这个键要接着累加。",target,errors,nonAdjacentRepeat);
    }
}
