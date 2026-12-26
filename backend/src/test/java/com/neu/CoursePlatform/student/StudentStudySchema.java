package com.neu.CoursePlatform.student;

import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** H2 schema for integration tests that use the real t62StudyV1 provider. */
public final class StudentStudySchema {
    private StudentStudySchema() {}

    public static void register(DynamicPropertyRegistry props) throws IOException {
        // H2 requires DEFAULT before PRIMARY KEY and does not implement filtered indexes.
        String source=new ClassPathResource("schema-kingbase.sql").getContentAsString(StandardCharsets.UTF_8)
                .replaceAll("PRIMARY KEY DEFAULT (CAST\\(nextval\\([^\\n]+? AS VARCHAR\\(64\\)\\))","DEFAULT $1 PRIMARY KEY")
                .replaceAll("(?is)CREATE UNIQUE INDEX IF NOT EXISTS [^;]+?\\sWHERE status = '(?:published|active)';","");
        var file=Files.createTempFile("study-test-", ".sql");
        Files.writeString(file,source);
        file.toFile().deleteOnExit();
        props.add("spring.sql.init.encoding", StandardCharsets.UTF_8::name);
        props.add("spring.sql.init.schema-locations",()->file.toUri()+",classpath:migration-t62-a.sql,classpath:migration-t62-b.sql,classpath:migration-t62-c.sql");
    }
}
