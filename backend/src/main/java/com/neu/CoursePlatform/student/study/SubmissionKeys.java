package com.neu.CoursePlatform.student.study;

import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.entity.TaskSubmission;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SubmissionKeys {
    private final StudySupport s;
    public record Key(String student,String task,String key,String digest) {}

    public Key lock(String student,String task,String key,String content,MultipartFile file) throws IOException {
        if (key.isBlank() || key.length()>128) throw new IllegalArgumentException("无效提交标识");
        String filename=null, fileHash=null;
        if (file!=null && !file.isEmpty()) {
            filename=file.getOriginalFilename();
            var digest=StudySupport.sha();
            try (var stream=file.getInputStream()) {
                byte[] buf=new byte[16384];
                int count;
                while ((count=stream.read(buf))!=-1) digest.update(buf,0,count);
            }
            fileHash=HexFormat.of().formatHex(digest.digest());
        }
        s.lock(student);
        return new Key(student,task,key,s.hash(Arrays.asList(task,content,filename,fileHash)));
    }

    public Result<String> replay(Key request) {
        var data=find(request.student,request.key);
        if (data==null) return null;
        if (!request.task.equals(data.get("task_no")) || !request.digest.equals(data.get("digest")))
            return Result.conflict("该提交标识已用于不同内容");
        return Result.ok((String)data.get("submission_id"));
    }

    private Map<String,Object> find(String student,String key) {
        var rows=s.db.queryForList("select task_no,digest,submission_id from t62_submission_key where student_no=? and submission_key=?",student,key);
        return rows.isEmpty()?null:rows.get(0);
    }

    public void save(Key key,TaskSubmission sub) {
        s.db.update("insert into t62_submission_key(student_no,submission_key,task_no,digest,submission_id) values(?,?,?,?,?)",
                key.student,key.key,key.task,key.digest,sub.getSubmissionId());
    }

    String receipt(String student,String task,String key) {
        var row=find(student,key);
        return row!=null && task.equals(row.get("task_no"))?(String)row.get("submission_id"):null;
    }
}
