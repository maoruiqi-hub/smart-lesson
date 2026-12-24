package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import javax.sql.DataSource;
import org.springframework.context.annotation.Configuration;
import java.util.function.BiFunction;

@Configuration
public class StudyConfiguration {
    // Existing course databases are read as-is unless the operator explicitly enables this upgrade.
    @Bean
    @ConditionalOnProperty(name = "t62.study.init", havingValue = "true")
    ApplicationRunner initializeStudyTables(DataSource dataSource) {
        return args -> {
            var migration = new ResourceDatabasePopulator(new ClassPathResource("migration-t62-b.sql"));
            migration.setSqlScriptEncoding("UTF-8");
            migration.execute(dataSource);
        };
    }

    @Bean("t62StudyV1")
    BiFunction<String,String,JsonNode> study(StudyService service) {
        return service::snapshot;
    }

    @Bean("t62DrillV1")
    BiFunction<String,String,JsonNode> receipt(DrillService drills) {
        return drills::receipt;
    }
}
