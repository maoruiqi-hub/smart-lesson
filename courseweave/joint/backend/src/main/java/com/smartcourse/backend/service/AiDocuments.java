package com.smartcourse.backend.service;
import com.smartcourse.backend.entity.TaskSubmission;
import com.smartcourse.backend.common.BusinessException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.springframework.web.multipart.MultipartFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

final class AiDocuments {
    static final int MAX_BYTES=6*1024*1024,MAX_TEXT=20000;
    private AiDocuments(){}
    record Block(String location,String text){}
    record FileInput(Path path,String name,String mime,byte[] bytes,String text,boolean binary,
                     List<Block> blocks,boolean incomplete){}
    static List<Block> paragraphs(String body,String label){
        List<Block> result=new ArrayList<>();
        if(body!=null){
            int i=0;
            for(String part:body.split("\\r?\\n[ \\t]*\\r?\\n")){
                if(!part.isBlank())result.add(new Block(label+(++i)+" 段",part.stripTrailing()));
            }
        }
        return result;
    }
    static FileInput load(String directory,TaskSubmission submission){
        String link=submission.getSubmitFileUrl(),name=submission.getSubmitFileName();
        if(link==null||link.isBlank()){
            if(name!=null&&!name.isBlank())throw AiErrors.file();
            return null;
        }
        try{
            if(!link.matches("/uploads/(?:users/"+submission.getStudentId()+"/)?(?:[0-9]{4}/[0-9]{2}/|homework/)[a-zA-Z0-9_-]+[.][A-Za-z0-9]+")
                    ||name==null||name.length()>160||name.matches("(?s).*[\\r\\n\"\\\\/].*")||!ext(name).equals(ext(link)))throw AiErrors.file();
            Path root=Path.of(directory).toRealPath();
            Path file=root.resolve(link.substring("/uploads/".length())).toRealPath();
            if(!file.startsWith(root)||!Files.isRegularFile(file)||Files.size(file)>MAX_BYTES)throw AiErrors.file();
            return parse(file,name,Files.readAllBytes(file));
        }catch(Exception e){throw AiErrors.file();}
    }
    static String outline(MultipartFile file){
        try{
            if(file.getSize()>MAX_BYTES)throw AiErrors.file();
            var data=parse(null,file.getOriginalFilename(),file.getBytes());
            if(data.incomplete||data.text.length()>12000)throw new BusinessException(422,"大纲需含可提取的正文，最多 12000 字。");
            return data.text;
        }catch(IOException ex){throw AiErrors.file();}
    }
    private static String ext(String name){return name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);}
    static FileInput parse(Path file,String name,byte[] bytes){
        if(bytes.length==0||bytes.length>MAX_BYTES||name==null)throw AiErrors.file();
        String text="",mime;boolean binary=false,incomplete=false;
        List<Block> blocks=new ArrayList<>();
        try(var input=new ByteArrayInputStream(bytes)){
            switch(ext(name)){
                case "pdf" -> {
                    if(!new String(bytes,0,5,StandardCharsets.US_ASCII).equals("%PDF-"))throw AiErrors.file();
                    mime="application/pdf";
                    try(var doc=PDDocument.load(input,org.apache.pdfbox.io.MemoryUsageSetting.setupMixed(16*1024*1024L,64*1024*1024L))){
                        if(doc.isEncrypted()||doc.getNumberOfPages()<1||doc.getNumberOfPages()>40)throw AiErrors.file();
                        var stripper=new PDFTextStripper();
                        StringBuilder body=new StringBuilder();
                        for(int page=1;page<=doc.getNumberOfPages();page++){
                            stripper.setStartPage(page);stripper.setEndPage(page);
                            String part=stripper.getText(doc);
                            if(part.isBlank())binary=true;
                            else blocks.add(new Block("PDF 第 "+page+" 页",part.stripTrailing()));
                            var resources=doc.getPage(page-1).getResources();
                            if(resources!=null)for(var key:resources.getXObjectNames())
                                if(resources.isImageXObject(key))incomplete=true;
                            body.append(part);
                            if(body.length()>MAX_TEXT)throw AiErrors.file();
                        }
                        if(!binary)text=body.toString();
                    }
                }
                case "docx" -> {
                    mime="application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                    try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){
                        int count=0,total=0,n;byte[] block=new byte[8192];
                        for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                            if(++count>600||e.getName().toLowerCase(Locale.ROOT).endsWith("vbaproject.bin"))throw AiErrors.file();
                            while((n=zip.read(block))>0)if((total+=n)>24*1024*1024)throw AiErrors.file();
                        }
                    }
                    try(var doc=new XWPFDocument(input);var extractor=new XWPFWordExtractor(doc)){
                        if(doc.getProperties().getExtendedProperties().getUnderlyingProperties().getPages()>40)throw AiErrors.file();
                        int para=0,table=0;
                        incomplete=!doc.getAllPictures().isEmpty()||!doc.getCharts().isEmpty();
                        for(var element:doc.getBodyElements()){
                            if(element instanceof org.apache.poi.xwpf.usermodel.XWPFParagraph p){
                                ++para;
                                if(!p.getText().isBlank()){
                                    String style=Objects.toString(p.getStyle(),"");
                                    blocks.add(new Block("Word 第 "+para+" 段"+(style.startsWith("Heading")?" · 标题":""),p.getText()));
                                }
                            }else if(element instanceof org.apache.poi.xwpf.usermodel.XWPFTable t){
                                ++table;int row=0;
                                for(var r:t.getRows()){
                                    String line=String.join(" | ",r.getTableCells().stream().map(cell->cell.getText()).toList());
                                    blocks.add(new Block("Word 表 "+table+" 第 "+(++row)+" 行",line));
                                }
                            }else incomplete=true;
                        }
                        text=String.join("\n",blocks.stream().map(Block::text).toList());
                    }
                }
                case "doc" -> {
                    mime="application/msword";
                    try(var doc=new HWPFDocument(input)){
                        if(doc.getSummaryInformation()!=null&&doc.getSummaryInformation().getPageCount()>40)throw AiErrors.file();
                        var range=doc.getRange();
                        incomplete=!doc.getPicturesTable().getAllPictures().isEmpty();
                        for(int i=0;i<range.numParagraphs();i++){
                            var paragraph=range.getParagraph(i);
                            String line=paragraph.text().replace((char)7,' ').stripTrailing();
                            if(!line.isBlank())blocks.add(new Block("Word 第 "+(i+1)+" 段",line));
                        }
                        text=String.join("\n",blocks.stream().map(Block::text).toList());
                    }
                }
                case "txt","md" -> {
                    mime="text/plain";
                    text=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                    if(text.indexOf(0)>=0)throw AiErrors.file();
                    blocks.addAll(paragraphs(text,"文本第 "));
                }
                case "png","jpg","jpeg" -> {
                    binary=true;
                    mime=ext(name).equals("png")?"image/png":"image/jpeg";
                    try(var image=ImageIO.createImageInputStream(input)){
                        var reader=ImageIO.getImageReaders(image).next();
                        try{
                            reader.setInput(image);
                            if(!mime.equals("image/"+reader.getFormatName().toLowerCase(Locale.ROOT))
                                    ||(long)reader.getWidth(0)*reader.getHeight(0)>12000000||reader.read(0)==null)throw AiErrors.file();
                        }finally{reader.dispose();}
                    }
                }
                default -> throw AiErrors.file();
            }
            if(!binary&&(text.isBlank()||text.length()>MAX_TEXT))throw AiErrors.file();
            return new FileInput(file,name,mime,bytes,text.stripTrailing(),binary,List.copyOf(blocks),binary||incomplete);
        }catch(Exception e){throw AiErrors.file();}
    }
}
