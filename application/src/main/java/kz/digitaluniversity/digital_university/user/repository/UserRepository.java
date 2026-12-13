package kz.digitaluniversity.digital_university.user.repository;

import kz.digitaluniversity.digital_university.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    @Override
    @Query("select u from User u order by u.id")
    List<User> findAll();
}
