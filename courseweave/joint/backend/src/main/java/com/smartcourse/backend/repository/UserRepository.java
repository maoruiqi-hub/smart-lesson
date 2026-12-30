package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsernameAndDeletedFalse(String username);

    Optional<User> findByIdAndDeletedFalse(Long id);

    List<User> findByEmailIgnoreCaseAndDeletedFalse(String email);

    List<User> findByUserTypeAndDeletedFalse(String userType);

    boolean existsByAvatarUrlAndDeletedFalse(String avatarUrl);
}
