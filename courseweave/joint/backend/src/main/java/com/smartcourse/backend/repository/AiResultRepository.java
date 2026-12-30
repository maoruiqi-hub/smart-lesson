package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.AiResult;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiResultRepository extends JpaRepository<AiResult, Long> {
    java.util.Optional<AiResult> findFirstByClassIdAndStudentIdAndResultTypeAndTargetTypeAndTargetIdAndStatusOrderByIdDesc(
            Long cid,Long sid,String type,String owner,Long target,String status);
    List<AiResult> findByClassIdAndTargetTypeOrderByIdDesc(Long classId,String targetType);
    List<AiResult> findByClassIdAndTargetTypeInOrderByIdDesc(Long classId,Collection<String> targetTypes);
    List<AiResult> findByClassIdAndTargetTypeAndTargetIdAndStudentIdOrderByIdDesc(
            Long classId,String targetType,Long targetId,Long studentId);
    java.util.Optional<AiResult> findFirstByClassIdAndTargetTypeAndResultTypeOrderByIdDesc(Long cid,String targetType,String type);
    List<AiResult> findByResultTypeAndStatus(String resultType, String status);
}
