package com.smartcourse.backend.service;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.stream.*;
import com.smartcourse.backend.common.BusinessException;

/** Bounded text-only path for long presentations. Never load notes, linked files, images or embedded objects. */
final class SlideText {
    private static final int MB=1024*1024;
    private static final ThreadLocal<XMLInputFactory> XML_FACTORY=ThreadLocal.withInitial(SlideText::xmlFactory);
    private static XMLInputFactory xmlFactory(){
        var factory=XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD,false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES,false);
        return factory;
    }
    static String normalizeSlideTarget(String target){
        if(target==null||target.isBlank()||target.indexOf('\\')>=0||target.indexOf(':')>=0)return null;
        String cleaned=target.strip();
        boolean relsRelative=cleaned.startsWith("../slides/")&&!cleaned.substring(3).contains("..");
        String combined=cleaned.startsWith("/")?cleaned.substring(1)
            :relsRelative?"ppt/"+cleaned.substring(3)
            :"ppt/"+cleaned;
        var stack=new ArrayDeque<String>();
        for(String seg:combined.split("/")){
            if(seg.isEmpty()||".".equals(seg))continue;
            if("..".equals(seg)){
                if(stack.isEmpty())return null;
                stack.removeLast();
            }else stack.addLast(seg);
        }
        String normalized=String.join("/",stack);
        return normalized.matches("ppt/slides/slide[0-9]{1,6}[.]xml")?normalized:null;
    }
    private static void require(boolean ok){
        if(!ok)throw new BusinessException(400,"请按章节拆分或修复幻灯片后再导入");
    }
    static List<String> read(byte[] bytes)throws IOException {
        Map<String,byte[]> files=new HashMap<>();
        try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){
            int entries=0,total=0,selected=0;
            byte[] buf=new byte[8192];
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                require(++entries<=4000);
                String name=e.getName();
                boolean keep=name.equals("ppt/presentation.xml")||name.equals("ppt/_rels/presentation.xml.rels")
                    ||name.matches("ppt/slides/slide[0-9]{1,6}[.]xml");
                var out=keep?new ByteArrayOutputStream():null;
                for(int n;(n=zip.read(buf))!=-1;){
                    total+=n;
                    require(total<=96*MB);
                    if(keep){
                        selected+=n;
                        require(selected<=24*MB && out.size()+n<=2*MB);
                        out.write(buf,0,n);
                    }
                }
                if(keep)require(files.put(name,out.toByteArray())==null);
            }
        }
        var ids=new ArrayList<String>();
        var paths=new HashMap<String,String>();
        var pages=new ArrayList<String>();
        try{
            scan(files.get("ppt/presentation.xml"),r->{
                if(r.isStartElement()&&"sldId".equals(r.getLocalName()))
                    ids.add(r.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships","id"));
            });
            scan(files.get("ppt/_rels/presentation.xml.rels"),r->{
                if(!r.isStartElement()||!"Relationship".equals(r.getLocalName()))return;
                if("External".equals(r.getAttributeValue(null,"TargetMode")))return;
                String normalized=normalizeSlideTarget(r.getAttributeValue(null,"Target"));
                if(normalized!=null)require(paths.put(r.getAttributeValue(null,"Id"),normalized)==null);
            });
            require(!ids.isEmpty()&&ids.size()<=500&&new HashSet<>(ids).size()==ids.size());
            int chars=0;
            for(String id:ids){
                var page=new StringBuilder();
                scan(files.get(paths.get(id)),r->{
                    if(!(r.isStartElement()||r.isEndElement())||!"http://schemas.openxmlformats.org/drawingml/2006/main".equals(r.getNamespaceURI()))return;
                    if(r.isStartElement()&&"t".equals(r.getLocalName()))page.append(r.getElementText());
                    if(r.isEndElement()&&"p".equals(r.getLocalName()))page.append('\n');
                });
                chars+=page.length();
                require(chars<=300000);
                pages.add(page.toString());
            }
        }catch(XMLStreamException ex){throw new IOException("无法读取幻灯片文本",ex);}
        return pages;
    }
    interface Handler {void event(XMLStreamReader reader)throws XMLStreamException;}
    private static void scan(byte[] xml,Handler handler)throws XMLStreamException{
        require(xml!=null);
        var reader=XML_FACTORY.get().createXMLStreamReader(new ByteArrayInputStream(xml));
        try{
            while(reader.hasNext()){
                int event=reader.next();
                require(event!=XMLStreamConstants.DTD && event!=XMLStreamConstants.ENTITY_REFERENCE);
                handler.event(reader);
            }
        }finally{reader.close();}
    }
}
