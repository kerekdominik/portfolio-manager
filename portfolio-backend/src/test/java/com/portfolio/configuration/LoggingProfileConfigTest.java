package com.portfolio.configuration;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class LoggingProfileConfigTest {

    private static Properties load(String resource) throws Exception {
        Properties properties = new Properties();
        try (InputStream stream = LoggingProfileConfigTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, resource + " is missing");
            properties.load(stream);
        }
        return properties;
    }

    @Test
    void defaultConfigurationDoesNotEnableVerboseLogging() throws Exception {
        Properties properties = load("/application.properties");

        assertNotEquals("true", properties.getProperty("spring.jpa.show-sql"));
        assertNotEquals("DEBUG", properties.getProperty("logging.level.org.springframework.security"));
        assertNotEquals("DEBUG", properties.getProperty("logging.level.org.springframework.web"));
    }

    @Test
    void devProfileEnablesVerboseLoggingForLocalDevelopment() throws Exception {
        Properties properties = load("/application-dev.properties");

        assertEquals("true", properties.getProperty("spring.jpa.show-sql"));
        assertEquals("DEBUG", properties.getProperty("logging.level.org.springframework.security"));
        assertEquals("DEBUG", properties.getProperty("logging.level.org.springframework.web"));
    }
}
