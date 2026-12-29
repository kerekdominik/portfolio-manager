package com.portfolio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class ProfileConfigTest {

    private static final String SHOW_SQL = "spring.jpa.show-sql";
    private static final String SECURITY_LOG_LEVEL = "logging.level.org.springframework.security";
    private static final String WEB_LOG_LEVEL = "logging.level.org.springframework.web";

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withInitializer(new ConfigDataApplicationContextInitializer());

    @Test
    void testDefaultConfigIsQuiet() {
        // pinned, so a SPRING_PROFILES_ACTIVE set in the developer's shell does not apply
        runner.withPropertyValues("spring.profiles.active=default").run(context -> {
            assertNull(context.getEnvironment().getProperty(SHOW_SQL));
            assertNull(context.getEnvironment().getProperty(SECURITY_LOG_LEVEL));
            assertNull(context.getEnvironment().getProperty(WEB_LOG_LEVEL));
        });
    }

    @Test
    void testDevProfileIsVerbose() {
        runner.withPropertyValues("spring.profiles.active=dev").run(context -> {
            assertEquals("true", context.getEnvironment().getProperty(SHOW_SQL));
            assertEquals("DEBUG", context.getEnvironment().getProperty(SECURITY_LOG_LEVEL));
            assertEquals("DEBUG", context.getEnvironment().getProperty(WEB_LOG_LEVEL));
        });
    }
}
