package kz.digitaluniversity.digital_university.user.service;

import kz.digitaluniversity.digital_university.user.entity.User; // Импортируем User вместо Student
import kz.digitaluniversity.digital_university.user.repository.UserRepository; // Меняем репозиторий
import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;

import java.util.List;

@RequiredArgsConstructor
@Service
public class UserService {
    private final UserRepository userRepository;

    public User createUser(String name, String email) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Имя пользователя не может быть пустым");
        }

        User user = User.builder()
                .name(name)
                .email(email)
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
