package com.ubique.prayer.auth.repository;

import com.ubique.prayer.auth.domain.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRoleRepository extends JpaRepository<UserRole, Long> { }
