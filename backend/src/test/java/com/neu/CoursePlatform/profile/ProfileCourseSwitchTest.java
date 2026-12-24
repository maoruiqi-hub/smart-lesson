package com.neu.CoursePlatform.profile;

import com.neu.CoursePlatform.profile.service.ProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:profile_course_switch;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:profile-projection-chain-schema.sql",
        "app.performance-indexes.enabled=false"
})
class ProfileCourseSwitchTest {
    @Autowired
    private ProfileService profiles;

    @Test
    void reopeningCoursesWithDifferentTextAndNumericSortOrdersReusesEachProfile() {
        String first = profiles.getOrCreateProfile(7709, 10).getId();
        String second = profiles.getOrCreateProfile(7709, 4).getId();
        assertThat(first).isNotEqualTo(second);
        assertThat(profiles.getOrCreateProfile(7709, 4).getId()).isEqualTo(second);
        assertThat(profiles.getOrCreateProfile(7709, 10).getId()).isEqualTo(first);
    }
}
