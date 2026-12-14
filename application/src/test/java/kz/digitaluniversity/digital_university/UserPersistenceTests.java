package kz.digitaluniversity.digital_university;

import static org.junit.jupiter.api.Assertions.assertEquals;

import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import kz.digitaluniversity.digital_university.user.service.UserService;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

@SpringBootTest(
        classes = kz.digitaluniversity.digital_university.config.DigitalUniversityApplication.class,
        properties = "spring.config.import=")
@ActiveProfiles({"dev", "test"})
class UserPersistenceTests {

    @Autowired private UserService service;

    @Autowired private UserRepository users;

    @Autowired private JdbcTemplate jdbc;

    @ParameterizedTest
    @EnumSource(UserType.class)
    void userTypeSurvivesCreationAndBothReadMethods(UserType type) {
        User user =
                service.createUser("Persistence test", UUID.randomUUID() + "@example.test", type);
        try {
            assertEquals(
                    type.name(),
                    jdbc.queryForObject(
                            "SELECT user_type FROM users WHERE id = ?",
                            String.class,
                            user.getId()));
            assertEquals(type, users.findById(user.getId()).orElseThrow().getUserType());
            assertEquals(
                    type,
                    users.findAll().stream()
                            .filter(found -> found.getId().equals(user.getId()))
                            .findFirst()
                            .orElseThrow()
                            .getUserType());
        } finally {
            jdbc.update("DELETE FROM users WHERE id = ?", user.getId());
        }
    }
}
