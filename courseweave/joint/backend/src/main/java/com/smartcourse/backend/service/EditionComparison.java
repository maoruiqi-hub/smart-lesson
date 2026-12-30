package com.smartcourse.backend.service;

import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.entity.CourseResource;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
class EditionComparison {
    private final Path uploads;
    EditionComparison(@Value("${file.upload-dir:uploads}") String root){uploads=Path.of(root);}

    record Line(String from,String to,String status,String original,String replacement) {}
    record Result(String from,String to,int unchanged,int moved,int changed,int ambiguous,int missing,int added,
                  List<Line> details,String notice) {}

    private MaterialText read(CourseResource r) throws IOException {
        String url=r.getFileUrl();
        if(url==null || !url.matches("(?i)/uploads/[0-9]{4}/[0-9]{2}/[a-f0-9]{32}[.](pdf|docx|pptx|md|txt|csv|py)"))
            throw new IOException();
        Path base=uploads.toRealPath();
        Path path=base.resolve(url.substring("/uploads/".length())).toRealPath();
        if(!path.startsWith(base)||!Files.isRegularFile(path)||Files.size(path)>20L*1024*1024)throw new IOException();
        return MaterialText.parse(path.getFileName().toString(),Files.readAllBytes(path));
    }

    Result compare(CourseResource old,CourseResource next,List<LessonExtraction.Match> references,Set<String> warnings){
        try {
            var newer=read(next);
            checkReferences(references,newer,warnings);
            return compareText(old.getResourceTitle(),next.getResourceTitle(),read(old),newer);
        }catch(IOException|BusinessException ex){
            if(!references.isEmpty())warnings.add("有 "+references.size()+" 条旧引用，请手动核对新版位置。");
            return new Result(old.getResourceTitle(),next.getResourceTitle(),0,0,0,0,0,0,List.of(),
                "未能核对两份正文，请打开原文件逐项确认。");
        }
    }

    static void checkReferences(List<LessonExtraction.Match> references,MaterialText next,Set<String> warnings){
        for(var mark:references){
            var quote=mark.evidence();
            var positions=new ArrayList<String>();
            for(int i=0;i<next.fragments().size();i++)
                if(next.fragments().get(i).contains(quote.text()))positions.add(label(i,next));
            String state=positions.isEmpty()?"新版未找到原句":positions.size()>1?"新版多处出现":
                positions.get(0).equals(quote.location())?"原位仍有原句":"新版移至"+positions.get(0);
            warnings.add("旧引用「"+mark.name()+"」"+quote.location()+"，"+state+"。请核对新版标注，旧定位不会自动迁移。");
        }
    }

    // A single insertion/deletion in short code or prose may preserve fewer than two 16-character blocks.
    private static int similarity(String x,String y){
        int min=Math.min(x.length(),y.length()),max=Math.max(x.length(),y.length());
        if(min<5)return 0;
        if(max<=512){
            int prefix=0,suffix=0;
            while(prefix<min&&x.charAt(prefix)==y.charAt(prefix))prefix++;
            while(suffix<min-prefix&&x.charAt(x.length()-1-suffix)==y.charAt(y.length()-1-suffix))suffix++;
            int common=prefix+suffix;
            if(common>=5 && common*10>=min*7 && (common*2>=max || (common>=16 && common*10>=max*4 && x.contains("(") && y.contains("("))) && (min>=10 || (prefix>=2&&suffix>=2)))
                return 100+100*common/max;
        }
        int hits=0;
        for(int at=0;at+16<=x.length()&&at<1600;at+=16)
            if(y.contains(x.substring(at,at+16)))hits++;
        return hits>=2?hits:0;
    }

    private static String excerpt(String text,int offset){
        int start=Math.max(0,offset-24),end=Math.min(text.length(),start+155);
        return (start>0?"…":"")+text.substring(start,end)+(end<text.length()?"…":"");
    }
    private static String label(int i,MaterialText text){return "第"+(i+1)+text.unit();}
    private static String normalized(String text){return text.replaceAll("(?U)\\s+","");}
    private static Map<String,List<Integer>> index(List<String> parts){
        var result=new HashMap<String,List<Integer>>();
        for(int i=0;i<parts.size();i++)if(!parts.get(i).isBlank())
            result.computeIfAbsent(normalized(parts.get(i)),k->new ArrayList<>()).add(i);
        return result;
    }

    /** Exact matches first. A shared passage can suggest a revision, never silently certify one. */
    private static String heading(List<String> pages){
        String first=pages.get(0);
        int length=Math.min(70,first.length());
        for(String page:pages){
            int i=0;
            while(i<length && i<page.length() && page.charAt(i)==first.charAt(i))i++;
            length=i;
        }
        return first.substring(0,first.lastIndexOf(' ',length-1)+1);
    }

    static Result compareText(String old,String next,MaterialText a,MaterialText b){
        var original=a.fragments();var newer=b.fragments();
        String headerNotice="";
        if(a.unit().equals("页") && b.unit().equals("页") && original.size()>=3 && newer.size()>=3){
            String oldTitle=heading(original),newTitle=heading(newer);
            if(!oldTitle.isEmpty() && !newTitle.isEmpty() && !oldTitle.equals(newTitle)){
                var stripped=original.stream().map(s->s.substring(oldTitle.length())).toList();
                var revised=newer.stream().map(s->s.substring(newTitle.length())).toList();
                var known=new HashSet<>(revised);
                if(stripped.stream().filter(s->normalized(s).length()>=5 && known.contains(s) && Collections.frequency(stripped,s)==1 && Collections.frequency(revised,s)==1).distinct().count()>=2){
                    headerNotice="各页开头统一变更「"+oldTitle.strip()+"」→「"+newTitle.strip()+"」，以下仅比较其余正文。";
                    original=stripped;
                    newer=revised;
                }
            }
        }
        var keys=newer.stream().map(EditionComparison::normalized).toList();
        var left=index(original);var right=index(newer);
        var oldKeys=original.stream().map(EditionComparison::normalized).toList();
        // Only mutual unique best matches qualify. Exact matches reserve their targets first.
        int[][] scores=null;
        if((long)original.size()*newer.size()<=90000){
            scores=new int[original.size()][newer.size()];
            for(int i=0;i<original.size();i++)if(!right.containsKey(oldKeys.get(i)))
                for(int j=0;j<newer.size();j++)if(!left.containsKey(keys.get(j)))
                    scores[i][j]=similarity(oldKeys.get(i),keys.get(j));
        }
        var used=new HashSet<Integer>();
        var details=new ArrayList<Line>();
        int unchanged=0,moved=0,changed=0,ambiguous=0,missing=0,added=0;
        for(int i=0;i<original.size();i++){
            String source=original.get(i);
            if(source.isBlank())continue;
            String key=normalized(source);
            List<Integer> matches=right.getOrDefault(key,List.of());
            String status,to="",replacement="";
            int offset=0;
            if(matches.size()>1 || left.get(key).size()>1){
                status="重复，待核对";ambiguous++;
            }else if(matches.size()==1){
                int j=matches.get(0);used.add(j);
                if(i==j){unchanged++;continue;}
                status="位置变动";to=label(j,b);moved++;
            }else{
                int winner=-1,best=0;
                if(scores!=null){
                    for(int j=0;j<newer.size();j++){
                        int score=scores[i][j];
                        if(score>best){winner=j;best=score;}
                        else if(score==best)winner=-2;
                    }
                    if(best>0 && winner>=0)for(int k=0;k<original.size();k++){
                        if(k!=i && scores[k][winner]>=best){winner=-2;break;}
                    }
                }
                if(best>0 && winner>=0){
                    String target=newer.get(winner);
                    used.add(winner);changed++;status="疑似改写";to=label(winner,b);
                    while(offset<source.length() && offset<target.length() && source.charAt(offset)==target.charAt(offset))offset++;
                    replacement=excerpt(target,offset);
                }else if(best>0){ambiguous++;status="多处相似，待核对";}
                else {missing++;status="未定位";}
            }
            if(details.size()<12)details.add(new Line(label(i,a),to,status,excerpt(source,offset),replacement));
        }
        for(int j=0;j<newer.size();j++){
            if(used.contains(j) || newer.get(j).isBlank() || left.containsKey(normalized(newer.get(j))))continue;
            added++;
            if(details.size()<12)details.add(new Line("",label(j,b),"新版未配对","",excerpt(newer.get(j),0)));
        }
        return new Result(old,next,unchanged,moved,changed,ambiguous,missing,added,details,
            headerNotice+(scores==null?"材料较长，仅核对精确匹配。":"")+(moved+changed+ambiguous+missing+added>12?"仅列出前 12 项差异，请同时核对原件。":""));
    }
}
