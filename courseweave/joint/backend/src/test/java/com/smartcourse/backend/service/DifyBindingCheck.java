package com.smartcourse.backend.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.support.SpringApplicationJsonEnvironmentPostProcessor;
import org.springframework.core.env.SimpleCommandLinePropertySource;
import org.springframework.core.env.StandardEnvironment;

/** Run from backend/ in the launcher's child environment. No server, beans or API calls. */
public final class DifyBindingCheck {
    private DifyBindingCheck() {}

    public static void main(String[] args) {
        checkedEnvironment();
        System.out.println("Verified Dify bindings: " + AiScene.values().length);
    }

    static StandardEnvironment checkedEnvironment() {
        List<String> mismatches = new ArrayList<>();
        var env = new StandardEnvironment();
        try {
            env.getPropertySources().addFirst(
                    new SimpleCommandLinePropertySource("--spring.profiles.active=dify"));
            ConfigurationPropertySources.attach(env);
            new SpringApplicationJsonEnvironmentPostProcessor()
                    .postProcessEnvironment(env, new SpringApplication(DifyBindingCheck.class));
            ConfigDataEnvironmentPostProcessor.applyTo(env);

            // Evaluate the real route selection, including per-scene provider overrides.
            var router = new AiRouter(env, null, null, null);
            for (var scene : AiScene.values()) {
                String property = scene == AiScene.CHAT
                        ? "dify.api-key" : "dify." + scene.workflow + "-workflow-key";
                String suffix = scene == AiScene.CHAT ? "APP"
                        : scene.workflow.toUpperCase(Locale.ROOT).replace('-', '_') + "_WORKFLOW";
                String expected = System.getenv("SMART_COURSE_DIFY_" + suffix + "_KEY");
                if (expected == null || expected.isBlank() || !expected.equals(router.value(property))) {
                    mismatches.add(property);
                }
                if (router.provider(scene) != AiRouter.Provider.DIFY) {
                    mismatches.add(scene.prefix() + "provider");
                }
            }
            String base = System.getenv("SMART_COURSE_DIFY_BASE_URL");
            if (base != null && !base.equals(env.getProperty("dify.base-url"))) {
                mismatches.add("dify.base-url");
            }
            if (env.getProperty("ai.grading.legacy-dify", Boolean.class, false)) {
                mismatches.add("ai.grading.legacy-dify");
            }
        } catch (RuntimeException ignored) {
            // Spring conversion exceptions may include credentials or other private values.
            mismatches.add("spring.config");
        }
        if (!mismatches.isEmpty()) {
            mismatches.forEach(System.err::println);
            throw new IllegalStateException("Invalid Dify bindings");
        }
        return env;
    }
}
