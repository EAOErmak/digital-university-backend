package kz.digitaluniversity.digital_university.user.controller;

import kz.digitaluniversity.digital_university.user.dto.CreateUserRequestDto;
import kz.digitaluniversity.digital_university.user.entity.User;
import kz.digitaluniversity.digital_university.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @PostMapping
    public User createUser(@RequestBody CreateUserRequestDto request) {
        return userService.createUser(request.getName(), request.getEmail(), request.getUserType());
    }

    @PreAuthorize("hasRole('TEACHER') or #id.toString() == authentication.name")
    @GetMapping("/{id}")
    public User getUser(@PathVariable Long id) {
        return userService.getUserById(id);
    }

    @GetMapping("/all")
    public List<User> getAllUsers() {
        return userService.getListUser();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> invalidUser(IllegalArgumentException exception) {
        return Map.of("error", exception.getMessage());
    }
}
