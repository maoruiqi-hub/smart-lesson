package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.FoundationClass;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoundationClassRepository extends JpaRepository<FoundationClass, Long> {
    Optional<FoundationClass> findByClassNameAndDeletedFalse(String className);
    List<FoundationClass> findByDeletedFalse();
}