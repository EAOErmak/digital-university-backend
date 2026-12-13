package kz.digitaluniversity.digital_university.user.service;

import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
import kz.digitaluniversity.digital_university.auth.service.DuplicateEmailException;
import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;

import java.util.List;

@RequiredArgsConstructor
@Service
public class UserService {
    private final UserRepository userRepository;

    public User createUser(String name, String email, UserType userType) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Имя пользователя не может быть пустым");
        }

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email пользователя не может быть пустым");
        }
        if (userType == null) {
            throw new IllegalArgumentException("Тип пользователя обязателен: STUDENT или TEACHER");
        }
        String normalizedEmail = email.strip().toLowerCase(java.util.Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateEmailException();
        }

        User user = User.builder()
                .name(name)
                .email(normalizedEmail)
                .userType(userType)
                .build();

        return userRepository.save(user);
    }

    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
    }

    public User updateUser(Long id, String name, String email, UserType userType) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Имя пользователя не может быть пустым");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email пользователя не может быть пустым");
        }
        if (userType == null) {
            throw new IllegalArgumentException("Тип пользователя обязателен: STUDENT или TEACHER");
        }

        User user = getUserById(id);
        String normalizedEmail = email.strip().toLowerCase(java.util.Locale.ROOT);
        userRepository
                .findByEmailIgnoreCase(normalizedEmail)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateEmailException();
                });
        user.setName(name.strip());
        user.setEmail(normalizedEmail);
        user.setUserType(userType);
        return userRepository.save(user);
    }

    public List<User> getListUser() {
        return userRepository.findAll();
    }
}
