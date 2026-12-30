package com.neu.CoursePlatform.student.guide.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.neu.CoursePlatform.student.guide.entity.GuideRecommendation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface GuideRecommendationMapper extends BaseMapper<GuideRecommendation> {

    @Update("UPDATE t62_recommendation SET status = 'replaced', replaced_by = #{replacedBy}, updated_at = #{updatedAt} " +
            "WHERE student_no = #{studentNo} AND course_code = #{courseCode} " +
            "AND rec_id <> #{replacedBy} AND status <> 'replaced'")
    int markReplaced(@Param("studentNo") String studentNo, @Param("courseCode") String courseCode,
                     @Param("replacedBy") String replacedBy, @Param("updatedAt") LocalDateTime updatedAt);

    /**
     * 模型异步结果写回：把组合版本与“未被替换”校验放进同一条 UPDATE，
     * 避免查出记录后被并发 markReplaced 却仍被写回 ready 的竞态。
     */
    @Update("UPDATE t62_recommendation SET kp_id = #{rec.kpId}, source = #{rec.source}, status = #{rec.status}, " +
            "model_status = #{rec.modelStatus}, failure_category = #{rec.failureCategory}, " +
            "model_hypothesis = #{rec.modelHypothesis}, priority = #{rec.priority}, reason = #{rec.reason}, " +
            "check_text = #{rec.checkText}, evidence_ids_json = #{rec.evidenceIdsJson}, " +
            "steps_json = #{rec.stepsJson}, alternative_json = #{rec.alternativeJson}, " +
            "updated_at = #{rec.updatedAt}, generated_at = #{rec.generatedAt} " +
            "WHERE rec_id = #{rec.recId} AND composite_version = #{compositeVersion} AND status <> 'replaced'")
    int updateOutcomeIfCurrent(@Param("rec") GuideRecommendation rec,
                               @Param("compositeVersion") String compositeVersion);

    /**
     * 手动重试只允许认领一次“未替换且模型失败”的当前记录，避免并发重试重复入队或复活旧记录。
     */
    @Update("UPDATE t62_recommendation SET source = 'rule', status = 'pending', model_status = 'pending', " +
            "failure_category = NULL, kp_id = #{rec.kpId}, reason = #{rec.reason}, check_text = #{rec.checkText}, " +
            "priority = #{rec.priority}, evidence_ids_json = #{rec.evidenceIdsJson}, steps_json = #{rec.stepsJson}, " +
            "alternative_json = #{rec.alternativeJson}, updated_at = #{rec.updatedAt} " +
            "WHERE rec_id = #{rec.recId} AND composite_version = #{compositeVersion} " +
            "AND status <> 'replaced' AND model_status = 'failed'")
    int claimFailedRetry(@Param("rec") GuideRecommendation rec,
                         @Param("compositeVersion") String compositeVersion);
}
