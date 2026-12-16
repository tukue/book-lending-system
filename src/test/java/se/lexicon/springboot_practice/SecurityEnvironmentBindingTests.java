package se.lexicon.springboot_practice;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.security.autoconfigure.SecurityProperties;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SecurityEnvironmentBindingTests {
    @Test
    void standardPasswordEnvironmentVariableOverridesGeneratedPassword() {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                "test-systemEnvironment", Map.of("SPRING_SECURITY_USER_PASSWORD", "test-env-password")));

        var properties = Binder.get(environment)
                .bind("spring.security", SecurityProperties.class).get();

        assertEquals("test-env-password", properties.getUser().getPassword());
    }
}
