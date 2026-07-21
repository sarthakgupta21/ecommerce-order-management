package com.example.ecommerce.support;

import com.example.ecommerce.user.model.Role;
import com.example.ecommerce.user.model.User;
import com.example.ecommerce.user.repo.UserRepository;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base class for tests that need a real Postgres (row-level locking / conditional-UPDATE
 * semantics don't reproduce faithfully on an in-memory database).
 *
 * Deliberately NOT using {@code @Testcontainers}/{@code @Container} here: those annotations stop
 * a static container after each test class finishes, which breaks sharing it across every
 * subclass in one JVM fork. This follows Testcontainers' documented "singleton container"
 * pattern instead - start it once in a static initializer and let it live for the whole test
 * run; the Ryuk reaper Testcontainers registers on first use cleans it up at JVM exit.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Tag("integration")
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
                    .withDatabaseName("ecommerce_test")
                    .withUsername("ecommerce")
                    .withPassword("ecommerce");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    protected UserRepository userRepository;
    @Autowired
    protected PasswordEncoder passwordEncoder;

    /** Test password for every user created via {@link #createUser}. */
    public static final String TEST_PASSWORD = "password123";

    protected User createUser(String username, Role role, Long warehouseId) {
        return userRepository.save(User.builder()
                .username(username)
                .email(username + "@test.local")
                .passwordHash(passwordEncoder.encode(TEST_PASSWORD))
                .role(role)
                .warehouseId(warehouseId)
                .enabled(true)
                .build());
    }
}
