package soa.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import soa.entity.Users;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<Users, Long> {

    Optional<Users> findByUserEmail(String userEmail);

    List<Users> findByRoleIgnoreCaseOrderByIdAsc(String role);
}