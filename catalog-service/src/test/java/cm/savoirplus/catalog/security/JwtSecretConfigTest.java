package cm.savoirplus.catalog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/** Vérifie que application.yaml relie bien JWT_SECRET à savoirplus.jwt.secret. */
class JwtSecretConfigTest {

    @Test
    void jwtSecretVariableReachesTheSetting() throws IOException {
        StandardEnvironment environment = new StandardEnvironment();
        // Une fausse variable JWT_SECRET, prioritaire sur celles de l'ordinateur.
        environment.getPropertySources().addFirst(
                new MapPropertySource("test", Map.of("JWT_SECRET", "valeur-de-test-seulement")));
        // Le vrai fichier application.yaml du service.
        new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yaml"))
                .forEach(environment.getPropertySources()::addLast);

        assertEquals("valeur-de-test-seulement", environment.getProperty("savoirplus.jwt.secret"));
    }
}
