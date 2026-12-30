package com.neu.CoursePlatform.student.guide.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.neu.CoursePlatform.student.guide.entity.GuideRecommendationFeedback;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface GuideRecommendationFeedbackMapper extends BaseMapper<GuideRecommendationFeedback> {

    /**
     * 条件更新反馈事件：已存储的 skip/评价不能被后到的 open 覆盖；返回 0 表示条件不满足（应回读实际值）。
     */
    @Update("UPDATE t62_recommendation_feedback SET event = #{event}, step_id = #{stepId}, updated_at = #{updatedAt} " +
            "WHERE rec_id = #{recId} AND action_id = #{actionId} " +
            "AND NOT (event <> 'open' AND #{event} = 'open')")
    int updateEventIfAllowed(@Param("recId") String recId, @Param("actionId") String actionId,
                             @Param("stepId") String stepId, @Param("event") String event,
                             @Param("updatedAt") LocalDateTime updatedAt);
}
