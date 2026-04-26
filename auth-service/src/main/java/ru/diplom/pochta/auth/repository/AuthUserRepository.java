package ru.diplom.pochta.auth.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.auth.entity.AuthUser;

public interface AuthUserRepository extends JpaRepository<AuthUser, Long> {

    Optional<AuthUser> findByUsername(String username);

    Optional<AuthUser> findByUsernameIgnoreCase(String username);

    Optional<AuthUser> findByEmailIgnoreCase(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);
}
