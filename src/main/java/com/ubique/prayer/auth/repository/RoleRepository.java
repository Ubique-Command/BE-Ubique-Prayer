package com.ubique.prayer.auth.repository;

import java.util.Optional;

import com.ubique.prayer.auth.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByCode(String code);
}
