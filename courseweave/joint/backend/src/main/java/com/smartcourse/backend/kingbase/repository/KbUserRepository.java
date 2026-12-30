package com.smartcourse.backend.kingbase.repository;

import com.smartcourse.backend.kingbase.entity.KbUser;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface KbUserRepository extends JpaRepository<KbUser, Long> {
    Optional<KbUser> findByUsernameAndDeletedFalse(String username);
}
