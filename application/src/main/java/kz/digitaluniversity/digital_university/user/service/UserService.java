package kz.digitaluniversity.digital_university.user.service;

import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.entity.UserType;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;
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

        User user = User.builder()
                .name(name)
                .email(email.strip().toLowerCase(java.util.Locale.ROOT))
                .userType(userType)
                .build();

        return userRepository.save(user);
    }

    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Пользователь с id=" + id + " не найден"));
    }

    public List<User> getListUser() {
        return userRepository.findAll();
    }
}
