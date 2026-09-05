package com.neu.CoursePlatform.common;

/**
 * 提交答案与当前任务题目绑定版本不一致。
 * 这是可解释的业务冲突，不应被当作服务器异常处理。
 */
public class QuestionVersionConflictException extends IllegalArgumentException {
    private final String taskNo;
    private final String submissionId;
    private final String questionId;

    public QuestionVersionConflictException(String taskNo, String submissionId, String questionId) {
        super("答案包含不属于当前测验的题目：" + questionId);
        this.taskNo = taskNo;
        this.submissionId = submissionId;
        this.questionId = questionId;
    }

    public String getTaskNo() {
        return taskNo;
    }

    public String getSubmissionId() {
        return submissionId;
    }

    public String getQuestionId() {
        return questionId;
    }
}
