package com.neu.CoursePlatform.student.study;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.function.BiFunction;

@Configuration
public class StudyConfiguration {
    @Bean("t62StudyV1")
    BiFunction<String,String,JsonNode> study(StudyService service) {
        return service::snapshot;
    }

    @Bean("t62DrillV1")
    BiFunction<String,String,JsonNode> receipt(DrillService drills) {
        return drills::receipt;
    }
}
