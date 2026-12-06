package com.homeseek.repository;

import com.homeseek.model.Role;
import com.homeseek.model.User;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    long countByRole(Role role);

    long countByActive(boolean active);

    /** Admin user search by email (empty text returns the first 100 users). */
    List<User> findTop100ByEmailContainingIgnoreCaseOrderByIdAsc(String text);
}
