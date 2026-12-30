package com.smartcourse.backend.service;

import java.util.*;
import java.util.regex.Pattern;
import static com.smartcourse.backend.service.LessonExtraction.*;

/** Keep the original paragraph positions. Classify before splitting into preview batches. */
final class CourseMarkdown {
    private static final Pattern FENCE=Pattern.compile("^(`{3,}|~{3,})(.*)$");
    private static final Pattern PREFIX=Pattern.compile("^(?:(?:>\\s*)+)?(?:[-*+]\\s+|\\d+[.)]\\s+)?");
    private static final Pattern LINK=Pattern.compile("^先修关系[：:]\\s*(.+)$");
    private static final Pattern HEADING=Pattern.compile("^#{1,6}\\s+\\S.*");
    private final Set<String> hidden=new HashSet<>(), python=new HashSet<>();
    private final Map<String,List<List<String>>> declarations=new HashMap<>();
    private boolean headings;

    private static boolean hasClosingFence(List<Source> parts,int start,String fence){
        for(int j=start+1;j<parts.size();j++){
            var m=FENCE.matcher(parts.get(j).text().strip());
            if(!m.matches())continue;
            if(m.group(1).startsWith(fence) && m.group(2).isBlank())return true;
            if(!m.group(2).isBlank())return false;
        }
        return false;
    }

    private static List<List<String>> parseDeclaration(String stripped){
        var m=LINK.matcher(stripped);
        if(!m.matches())return List.of();
        String[] chain=m.group(1).split("\\s*(?:→|->)\\s*",-1);
        if(chain.length<2)return List.of();
        var pairs=new ArrayList<List<String>>();
        for(String item:chain)if(item.isBlank())return List.of();
        for(int i=0;i<chain.length-1;i++)pairs.add(List.of(norm(chain[i]),norm(chain[i+1])));
        return pairs;
    }

    CourseMarkdown(String filename,List<Source> parts){
        if(!filename.toLowerCase(Locale.ROOT).endsWith(".md"))return;
        String fence=null;
        boolean isPython=false, fenceClosed=false;
        for(int i=0;i<parts.size();i++){
            var part=parts.get(i);
            String text=part.text().strip(), key=part.location();
            String stripped=PREFIX.matcher(text).replaceFirst("").strip();
            var marker=FENCE.matcher(text);
            if(fence!=null && !fenceClosed && (HEADING.matcher(text).matches() || stripped.startsWith("先修关系：")
                || stripped.startsWith("先修关系:") || marker.matches())){
                fence=null;
                isPython=false;
            }
            if(fence!=null){
                if(marker.matches() && marker.group(1).startsWith(fence) && marker.group(2).isBlank()){
                    fence=null;
                    isPython=false;
                    fenceClosed=false;
                    hidden.add(key);
                }else if(isPython && !text.startsWith("#"))python.add(key);
                else hidden.add(key);
            }else if(marker.matches()){
                fence=marker.group(1);
                isPython=marker.group(2).strip().matches("(?i)(py|python3?)?");
                fenceClosed=hasClosingFence(parts,i,fence);
                hidden.add(key);
            }else if(stripped.startsWith("先修关系：") || stripped.startsWith("先修关系:")){
                hidden.add(key);
                var pairs=parseDeclaration(stripped);
                if(!pairs.isEmpty())declarations.put(key,pairs);
            }else if(text.startsWith("#"))headings=true;
        }
    }
    boolean hidden(Source part){return hidden.contains(part.location());}
    boolean python(Source part){return python.contains(part.location());}
    boolean title(Source part){
        return !hidden(part) && !python(part) && (!headings || part.text().startsWith("#"));
    }
    void connect(List<Source> parts,Collection<Candidate> nodes,Set<Link> links){
        if(declarations.isEmpty())return;
        var codes=new HashMap<String,String>();
        for(var node:nodes)codes.merge(norm(node.name()),node.code(),(a,b)->"");
        for(var part:parts){
            var pairs=declarations.get(part.location());
            if(pairs==null)continue;
            for(var pair:pairs){
                String from=codes.getOrDefault(pair.get(0),""),to=codes.getOrDefault(pair.get(1),"");
                if(!from.isEmpty() && !to.isEmpty() && !from.equals(to))
                    links.add(new Link(from,to,"PREREQUISITE"));
            }
        }
    }
}
