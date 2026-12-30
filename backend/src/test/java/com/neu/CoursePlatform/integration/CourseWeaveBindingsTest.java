package com.neu.CoursePlatform.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CourseWeaveBindingsTest {
    private final ObjectMapper json = new ObjectMapper();

    @TempDir
    Path tempDir;

    private CourseWeaveBindings load(String content) throws Exception {
        Path file = tempDir.resolve("bindings-" + UUID.randomUUID() + ".json");
        Files.writeString(file, content);
        return loadFrom(Path.of(file.toAbsolutePath().toUri()));
    }

    private CourseWeaveBindings loadFrom(Path file) {
        CourseWeaveIntegrationProperties props = new CourseWeaveIntegrationProperties();
        props.setEnabled(true);
        props.setBindingsFile(file.toString());
        return new CourseWeaveBindings(props, json);
    }

    @Test
    void validBindingsResolveByUserClassAndCourse() throws Exception {
        CourseWeaveBindings bindings = load("""
                {"bindings":[
                  {"userId":700001,"classId":700,"courseId":700,"studentNo":"7701","courseCode":"1"},
                  {"userId":42001,"classId":700,"courseId":700,"studentNo":"7702","courseCode":"1"},
                  {"userId":42001,"classId":701,"courseId":700,"studentNo":"7702","courseCode":"1"}
                ]}
                """);
        assertTrue(bindings.isAvailable());
        CourseWeaveBindings.Binding first = bindings.find(700001, 700, 700).orElseThrow();
        assertEquals("7701", first.studentNo());
        assertEquals("1", first.courseCode());
        assertEquals("7702", bindings.find(42001, 700, 700).orElseThrow().studentNo());
        assertEquals("7702", bindings.find(42001, 701, 700).orElseThrow().studentNo());
        assertTrue(bindings.find(42001, 700, 701).isEmpty());
        assertTrue(bindings.find(700002, 700, 700).isEmpty());
    }

    @Test
    void duplicateTupleDisablesIntegration() throws Exception {
        CourseWeaveBindings bindings = load("""
                {"bindings":[
                  {"userId":700001,"classId":700,"courseId":700,"studentNo":"7701","courseCode":"1"},
                  {"userId":700001,"classId":700,"courseId":700,"studentNo":"7701","courseCode":"1"}
                ]}
                """);
        assertFalse(bindings.isAvailable());
        assertTrue(bindings.find(700001, 700, 700).isEmpty());
        assertNotNull(bindings.unavailableReason());
    }

    @Test
    void differentUsersSharingStudentNumberDisableIntegration() throws Exception {
        CourseWeaveBindings bindings = load("""
                {"bindings":[
                  {"userId":700001,"classId":700,"courseId":700,"studentNo":"7701","courseCode":"1"},
                  {"userId":42001,"classId":701,"courseId":700,"studentNo":"7701","courseCode":"1"}
                ]}
                """);
        assertFalse(bindings.isAvailable());
        assertTrue(bindings.find(700001, 700, 700).isEmpty());
    }

    @Test
    void malformedBindingsDisableIntegration() throws Exception {
        String[] invalid = {
                "",
                "{",
                "[]",
                "{}",
                "{\"bindings\":{}}",
                "{\"bindings\":[1]}",
                "{\"bindings\":[{\"classId\":700,\"courseId\":700,\"studentNo\":\"7701\",\"courseCode\":\"1\"}]}",
                "{\"bindings\":[{\"userId\":\"700001\",\"classId\":700,\"courseId\":700,\"studentNo\":\"7701\",\"courseCode\":\"1\"}]}",
                "{\"bindings\":[{\"userId\":0,\"classId\":700,\"courseId\":700,\"studentNo\":\"7701\",\"courseCode\":\"1\"}]}",
                "{\"bindings\":[{\"userId\":1,\"classId\":-2,\"courseId\":700,\"studentNo\":\"7701\",\"courseCode\":\"1\"}]}",
                "{\"bindings\":[{\"userId\":1,\"classId\":700.0,\"courseId\":700,\"studentNo\":\"7701\",\"courseCode\":\"1\"}]}",
                "{\"bindings\":[{\"userId\":1,\"classId\":700,\"courseId\":700,\"studentNo\":7701,\"courseCode\":\"1\"}]}",
                "{\"bindings\":[{\"userId\":1,\"classId\":700,\"courseId\":700,\"studentNo\":\"  \",\"courseCode\":\"1\"}]}",
                "{\"bindings\":[{\"userId\":1,\"classId\":700,\"courseId\":700,\"studentNo\":\"7701\"}]}"
        };
        for (String content : invalid) {
            CourseWeaveBindings bindings = load(content);
            assertFalse(bindings.isAvailable(), "should reject: " + content);
            assertTrue(bindings.find(1, 700, 700).isEmpty());
        }
    }

    @Test
    void missingRelativeAndDisabledConfigDisableIntegration() throws Exception {
        CourseWeaveIntegrationProperties disabled = new CourseWeaveIntegrationProperties();
        disabled.setEnabled(false);
        disabled.setBindingsFile(tempDir.resolve("valid.json").toAbsolutePath().toString());
        assertFalse(new CourseWeaveBindings(disabled, json).isAvailable());

        CourseWeaveIntegrationProperties missingFile = new CourseWeaveIntegrationProperties();
        missingFile.setEnabled(true);
        missingFile.setBindingsFile(null);
        assertFalse(new CourseWeaveBindings(missingFile, json).isAvailable());

        CourseWeaveIntegrationProperties blankFile = new CourseWeaveIntegrationProperties();
        blankFile.setEnabled(true);
        blankFile.setBindingsFile("   ");
        assertFalse(new CourseWeaveBindings(blankFile, json).isAvailable());

        CourseWeaveIntegrationProperties noFile = new CourseWeaveIntegrationProperties();
        noFile.setEnabled(true);
        noFile.setBindingsFile(tempDir.resolve("absent.json").toAbsolutePath().toString());
        assertFalse(new CourseWeaveBindings(noFile, json).isAvailable());

        CourseWeaveIntegrationProperties relative = new CourseWeaveIntegrationProperties();
        relative.setEnabled(true);
        relative.setBindingsFile("bindings.json");
        assertFalse(new CourseWeaveBindings(relative, json).isAvailable());
    }
}
