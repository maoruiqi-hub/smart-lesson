package com.neu.CoursePlatform.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.neu.CoursePlatform.dto.TaskSubmissionDTO;
import com.neu.CoursePlatform.entity.TaskSubmission;

import java.util.List;
import java.util.Map;

public interface TaskSubmissionService extends IService<TaskSubmission> {

    List<TaskSubmission> listByStudentNo(String studentNo);

    List<TaskSubmission> listByStudentNoAndCourse(String studentNo, String courseCode);

    List<TaskSubmission> listByTaskNo(String taskNo);

    List<TaskSubmission> listByCourseCode(String courseCode);

    Map<String, Object> aggregateTaskStats(String taskNo);

    List<Map<String, Object>> aggregateCourseTaskStats(String courseCode);

    List<TaskSubmissionDTO> listDtoByTaskNo(String taskNo);

    String getTaskCourseCode(String taskNo);

    boolean isTaskOverdue(String taskNo);

    boolean hasSubmitted(String taskNo, String studentNo);

    int countByStudentAndTask(String taskNo, String studentNo);

    Map<String, Object> buildGradeDetail(String submissionId);

    void applyInitialGrading(TaskSubmission sub);

    /** 在任何文件、提交、答案、评价事件写入之前校验提交内容。 */
    void validateSubmissionContent(String taskNo, String content);

    void submitWithGrading(TaskSubmission sub);

    void publishAssessmentResultEvents(TaskSubmission sub);

    void recordReviewedSubjectiveEvidence(TaskSubmission sub, List<Map<String, Object>> manualAnswers);

    int recalculateFinalScore(TaskSubmission submission);

    /** 在服务端最终评分后通知画像模块核验 Boss 任务奖励。 */
    void publishBossCompletionEvent(TaskSubmission sub);

    int autoScoreChoices(TaskSubmission sub);

}
