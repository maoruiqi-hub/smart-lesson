package com.neu.CoursePlatform.student.guide;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GuideMigrationTest {

    @Test
    void migrationCreatesTablesAndFeedbackUniqueConstraint() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:t62c-migration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                new ClassPathResource("migration-t62-c.sql"));
        populator.execute(ds);
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.update("INSERT INTO t62_recommendation(rec_id, student_no, course_code, kp_id, source, status, rule_version, composite_version) VALUES ('rec-1','7701','1','102','rule','ready','g1','e12|v9|g1|f0')");
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM t62_recommendation WHERE rec_id='rec-1'", Integer.class);
        assertEquals(1, count);

        jdbc.update("INSERT INTO t62_recommendation_feedback(id, rec_id, student_no, course_code, action_id, event) VALUES ('fb-1','rec-1','7701','1','s0','open')");
        assertThrows(RuntimeException.class, () -> jdbc.update(
                "INSERT INTO t62_recommendation_feedback(id, rec_id, student_no, course_code, action_id, event) VALUES ('fb-2','rec-1','7701','1','s0','skip')"));

        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.INDEXES WHERE TABLE_NAME='T62_RECOMMENDATION' AND INDEX_NAME IN ('IDX_T62_REC_STUDENT_COURSE','IDX_T62_REC_COMPOSITE')", Integer.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.INDEXES WHERE TABLE_NAME='T62_RECOMMENDATION_FEEDBACK' AND INDEX_NAME='IDX_T62_FEEDBACK_STUDENT_COURSE'", Integer.class));
    }
}
