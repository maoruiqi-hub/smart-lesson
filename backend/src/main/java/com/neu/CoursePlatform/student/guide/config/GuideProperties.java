package com.neu.CoursePlatform.student.guide.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * C 模块独有配置。默认值写在代码里，不要求修改公共 application*.yml。
 * 环境变量通过 Spring 的 property placeholder 读取，密钥不提交仓库。
 */
@Component
public class GuideProperties {

    @Value("${guide.assessment.mode:${GUIDE_ASSESSMENT_MODE:auto}}")
    private String assessmentMode = "auto";

    @Value("${guide.assessment.base-url:${GUIDE_ASSESSMENT_BASE_URL:}}")
    private String assessmentBaseUrl = "";

    @Value("${guide.assessment.token:${GUIDE_ASSESSMENT_TOKEN:}}")
    private String assessmentToken = "";

    @Value("${guide.assessment.results-path:${GUIDE_ASSESSMENT_RESULTS_PATH:/api/v1/students/{studentNo}/results}}")
    private String resultsPath = "/api/v1/students/{studentNo}/results";

    @Value("${guide.assessment.knowledge-scores-path:${GUIDE_ASSESSMENT_KNOWLEDGE_SCORES_PATH:/api/v1/students/{studentNo}/knowledge-scores}}")
    private String knowledgeScoresPath = "/api/v1/students/{studentNo}/knowledge-scores";

    @Value("${guide.assessment.connect-timeout-ms:${GUIDE_ASSESSMENT_CONNECT_TIMEOUT_MS:2000}}")
    private int assessmentConnectTimeoutMs = 2000;

    @Value("${guide.assessment.read-timeout-ms:${GUIDE_ASSESSMENT_READ_TIMEOUT_MS:4000}}")
    private int assessmentReadTimeoutMs = 4000;

    @Value("${guide.model.timeout-ms:${GUIDE_MODEL_TIMEOUT_MS:6000}}")
    private long modelTimeoutMs = 6000L;

    public String getAssessmentMode() {
        return assessmentMode;
    }

    public void setAssessmentMode(String assessmentMode) {
        this.assessmentMode = assessmentMode;
    }

    public String getAssessmentBaseUrl() {
        return assessmentBaseUrl;
    }

    public void setAssessmentBaseUrl(String assessmentBaseUrl) {
        this.assessmentBaseUrl = assessmentBaseUrl;
    }

    public String getAssessmentToken() {
        return assessmentToken;
    }

    public void setAssessmentToken(String assessmentToken) {
        this.assessmentToken = assessmentToken;
    }

    public String getResultsPath() {
        return resultsPath;
    }

    public void setResultsPath(String resultsPath) {
        this.resultsPath = resultsPath;
    }

    public String getKnowledgeScoresPath() {
        return knowledgeScoresPath;
    }

    public void setKnowledgeScoresPath(String knowledgeScoresPath) {
        this.knowledgeScoresPath = knowledgeScoresPath;
    }

    public int getAssessmentConnectTimeoutMs() {
        return assessmentConnectTimeoutMs;
    }

    public void setAssessmentConnectTimeoutMs(int assessmentConnectTimeoutMs) {
        this.assessmentConnectTimeoutMs = assessmentConnectTimeoutMs;
    }

    public int getAssessmentReadTimeoutMs() {
        return assessmentReadTimeoutMs;
    }

    public void setAssessmentReadTimeoutMs(int assessmentReadTimeoutMs) {
        this.assessmentReadTimeoutMs = assessmentReadTimeoutMs;
    }

    public long getModelTimeoutMs() {
        return modelTimeoutMs;
    }

    public void setModelTimeoutMs(long modelTimeoutMs) {
        this.modelTimeoutMs = modelTimeoutMs;
    }
}
