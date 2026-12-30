package com.smartcourse.backend.service;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;
import static com.smartcourse.backend.service.VideoMath.*;
import static com.smartcourse.backend.service.VideoCatalog.*;
import static com.smartcourse.backend.service.VideoInsights.*;

class VideoMathTest {
    private Play play(double a,double b){return new Play(1,"s",a,b,(long)(1000*a),(long)(1000*b));}
    private Progress p(Play... spans){return progress(100,90,List.of(spans));}
    @Test void continuous(){
        var r=p(play(0,60));assertEquals(60,r.covered());assertEquals(60,r.percent());
    }
    @Test void unorderedAndOverlapping(){
        var r=p(play(80,100),play(20,50),play(0,30));
        assertEquals(80,r.content());assertEquals(70,r.covered());assertEquals(10,r.repeated());
        assertEquals(70,r.percent());assertEquals(List.of(new Range(50,80)),r.gaps());
        assertEquals(List.of(new Range(20,30)),r.repeatedRanges());
    }
    @Test void seekDoesNotFillGaps(){
        var r=p(play(0,10),play(90,100));assertEquals(20,r.covered());assertEquals(20,r.percent());assertFalse(r.complete());
    }
    @Test void pause(){assertEquals(30,p(play(0,20),new Play(1,"s",20,30,80000,90000)).seconds());}
    @Test void doubleSpeed(){
        var r=p(new Play(1,"s",0,60,0,30000));assertEquals(30,r.seconds());assertEquals(60,r.covered());
    }
    @Test void genuineReview(){
        var r=p(play(0,100),new Play(1,"b",0,100,100000,200000));
        assertEquals(200,r.seconds());assertEquals(100,r.percent());assertEquals(100,r.covered());
        assertEquals(200,r.content());assertEquals(100,r.repeated());assertEquals(1,r.reviews());
    }
    @Test void thresholdBeforeRounding(){
        assertFalse(p(play(0,89)).complete());assertFalse(p(play(0,89.999)).complete());
        assertTrue(p(play(0,90)).complete());assertTrue(p(play(0,100)).complete());
    }
    @Test void includeUntouched(){
        var r=summary(List.of(p(play(0,70)),p(play(0,100)),p()));
        assertEquals(1,r.completed());assertEquals(1,r.learning());assertEquals(1,r.untouched());
        assertEquals(33.33,r.completion());assertEquals(56.67,r.average());
    }
    @Test void sliceUsesIntersection(){
        var r=buckets(100,30,Map.of(1L,List.of(play(30,60)),2L,List.of(play(40,55)),3L,List.of())).get(1);
        assertEquals(2,r.viewers());assertEquals(45,r.covered());assertEquals(50,r.rate());
    }
    @Test void finalSlice(){
        var r=buckets(105,10,Map.of(1L,List.of(play(100,105)))).get(10);
        assertEquals(5,r.end()-r.start());assertEquals(100,r.rate());
    }
    private Unit unit(int duration,List<Marker> marks){
        var asset=new Asset("RESOURCE:"+duration,"a","url","v",duration,null,"",List.of(),marks,List.of());
        return new Unit(asset,90,Map.of(),Map.of(1L,progress(duration,90,List.of(play(0,100)))));
    }
    @Test void weighted(){
        var r=metrics(List.of(unit(100,List.of()),unit(300,List.of())),1,null);
        assertEquals(50,r.percent());assertEquals(400,r.duration());assertEquals(200,r.covered());
    }
    @Test void examCutoff(){
        long hour=3600000;
        assertEquals(1800,p(new Play(1,"a",0,100,9*hour,9*hour+1800000).clip(0,10*hour)).seconds());
        assertNull(new Play(1,"b",0,100,11*hour,11*hour+2400000).clip(0,10*hour));
        assertEquals(50,new Play(1,"c",0,100,9*hour,11*hour).clip(0,10*hour).end());
    }
    private VideoCorrelation.Stats stats(boolean constant,double... scores){
        return VideoCorrelation.stats(IntStream.range(0,scores.length).mapToObj(i->
            new VideoCorrelation.Point(null,constant?100:i*10,scores[i],i*10,null,0,0,0,0)).toList());
    }
    @Test void positive(){
        var r=stats(false,50,55,60,65,70,75,80,85,90,95);
        assertEquals(1,r.pearson(),1e-9);assertEquals(1,r.spearman(),1e-9);
        assertEquals(.5,r.slope(),1e-9);assertEquals(50,r.intercept(),1e-9);
    }
    @Test void negative(){assertEquals(-1,stats(false,95,90,85,80,75,70,65,60,55,50).pearson(),1e-9);}
    @Test void zero(){
        var r=stats(false,90,80,70,60,50,50,60,70,80,90);
        assertEquals(0,r.pearson(),1e-9);assertEquals(0,r.spearman(),1e-9);
    }
    @Test void constant(){assertNull(stats(true,50,55,60,65,70,75,80,85,90,95).pearson());}
    @Test void tooSmall(){
        var r=stats(false,50,55,60);assertNull(r.pearson());assertNull(r.slope());assertTrue(r.message().contains("样本不足"));
    }
    @Test void markerUnion(){
        var u=unit(100,List.of(new Marker(1,42,"A",0,30),new Marker(2,42,"A",20,50)));
        var r=metrics(List.of(u),1,42L);assertEquals(50,r.duration());assertEquals(100,r.percent());
        assertNull(metrics(List.of(u),1,45L).percent());
    }
    @Test void version(){
        assertNotEquals(revision("one",1L,100),revision("two",1L,100));
        assertNotEquals(revision("one",1L,100),revision("one",1L,99));
    }
    @Test void outstandingCountsOncePerResourceAndFiltersDeadlines(){
        var day=java.time.LocalDateTime.of(2026,12,12,9,0);
        var links=List.of(new Assignment(1,"A",90,null,day,true,"PUBLISHED"),
                          new Assignment(2,"B",90,null,day.plusDays(1),true,"PUBLISHED"));
        var asset=new Asset("RESOURCE:12","A","url","rev",100,null,"",List.of(),List.of(),links);
        var ctx=new Context(null,Map.of(asset.key(),asset),List.of(),Map.of(
                1L,new Person(1L,"A","01"),2L,new Person(2L,"B","02")));
        var u=new Unit(asset,90,Map.of(),Map.of(1L,p(play(0,60)),2L,p(play(0,100))));
        var d=new Data(ctx,List.of(u),0,Long.MAX_VALUE);
        var rows=outstanding(d,null);
        assertEquals(1,rows.size());assertEquals(1,rows.get(0).count());
        assertEquals(40,rows.get(0).remaining());assertEquals(60,rows.get(0).coverage());
        assertEquals(day,rows.get(0).deadline());assertEquals(day.plusDays(1),outstanding(d,2L).get(0).deadline());
    }
    @Test void noDenominator(){
        assertNull(summary(List.of()).completion());assertNull(progress(0,90,List.of()).percent());
        assertNull(buckets(100,5,Map.of()).get(0).rate());
    }
}
