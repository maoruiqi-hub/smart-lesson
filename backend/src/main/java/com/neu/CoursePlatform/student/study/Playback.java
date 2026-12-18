package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import static com.neu.CoursePlatform.student.study.StudySupport.*;

/** A seek starts a new continuous pass. Only the union of covered intervals counts for completion. */
final class Playback {
    record Event(String session, String type, double from, double to, double rate, long ms, long at) {}
    record Span(double start, double end) {}
    record Window(double start, double end, double unique, int passes, String kpId) {}
    record Summary(double uniqueSec, long activeMs, double lastSec, long lastAt, int visits, List<Window> windows) {}

    static void validate(Event e, double duration, boolean video) {
        require(e.ms>=0 && e.ms<=86_400_000L,400,"无效观看时长");
        if (!"play_span".equals(e.type)) {
            require(Set.of("open","read_span","download","finish_reading").contains(e.type)
                    && (!video || e.type.equals("download")),400,"资源与行为类型不匹配");
            return;
        }
        require(video && e.from>=0 && e.to>e.from && e.to<= (duration>0 ? duration+0.25 : 86400)
                        && e.ms>0 && e.rate>=0.25 && e.rate<=4 && Math.abs(e.to-e.from-e.ms*e.rate/1000d)<=2,
                400,"无效播放区间，拖动、缓冲和后台时间不计入");
    }

    private static List<Span> union(List<Span> spans) {
        spans.sort(Comparator.comparingDouble(Span::start));
        List<Span> merged = new ArrayList<>();
        for (var span : spans) {
            int n = merged.size();
            if (n == 0 || merged.get(n-1).end < span.start) merged.add(span);
            else {
                var prev = merged.get(n-1);
                merged.set(n-1,new Span(prev.start,Math.max(prev.end,span.end)));
            }
        }
        return merged;
    }

    static String attribute(JsonNode material, double start, double end) {
        double best = 0;
        String point = null;
        for (var seg : material.path("segments")) {
            double overlap = Math.min(end,seg.path("endSec").asDouble()) - Math.max(start,seg.path("startSec").asDouble());
            if (overlap > best) { best = overlap; point = seg.path("kpId").asText(); }
        }
        var ids = material.path("kpIds");
        return best>0 ? point : ids.size()==1 && material.path("segments").isEmpty() ? ids.get(0).asText() : null;
    }

    static Summary summarize(List<Event> entries, JsonNode material, long since) {
        var all = new ArrayList<Span>();
        var visits = new HashSet<String>();
        var runs = new HashMap<String,Span>();
        var passes = new ArrayList<Span>();
        long ms=0, lastAt=0;
        double lastSec=0;
        for (Event e : entries.stream().sorted(Comparator.comparingLong(Event::at)).toList()) {
            if ("download".equals(e.type)) continue;
            lastAt = e.at;
            if (e.type.equals("read_span") || e.type.equals("play_span")) ms+=e.ms;
            if (e.at>=since && e.type.equals("open")) visits.add(e.session);
            if (!e.type.equals("play_span")) continue;
            all.add(new Span(e.from,e.to));
            lastSec=e.to;
            if (e.at<since) continue;
            var old = runs.get(e.session);
            if (old != null && Math.abs(old.end-e.from)<0.05 && e.to>old.end)
                runs.put(e.session,new Span(old.start,e.to));
            else {
                if (old!=null) passes.add(old);
                runs.put(e.session,new Span(e.from,e.to));
            }
        }
        passes.addAll(runs.values());
        var windows = new TreeMap<Integer,Double>();
        var counts = new HashMap<Integer,Integer>();
        double total=0, duration=material.path("durationSec").asDouble(86400);
        for (var span : union(all)) {
            total+=span.end-span.start;
            for (int i=(int)(span.start/30); i*30<span.end; i++)
                windows.merge(i,Math.min(span.end,i*30+30)-Math.max(i*30,span.start),Double::sum);
        }
        for (var span : passes) {
            for (int i=(int)(span.start/30); i*30<span.end; i++) {
                double start=i*30, end=Math.min(start+30,duration);
                if (end>start && Math.min(end,span.end)-Math.max(start,span.start)>=(end-start)*0.8)
                    counts.merge(i,1,Integer::sum);
            }
        }
        List<Window> details = new ArrayList<>();
        windows.forEach((i,unique)->{
            double end=Math.min(i*30+30,duration);
            if (end>i*30) details.add(new Window(i*30,end,unique,counts.getOrDefault(i,0),attribute(material,i*30,end)));
        });
        return new Summary(total,ms,lastSec,lastAt,visits.size(),details);
    }
}
