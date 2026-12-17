package com.eurobake.auth.employee;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    Optional<Employee> findByUsername(String username);

    boolean existsByUsername(String username);

    List<Employee> findAllByOrderByUsernameAsc();

    long countByRoleAndStatus(Employee.Role role, Employee.Status status);

    /** Serialises concurrent sign-ins for one account so failed attempts are counted exactly. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Employee e where e.username = :username")
    Optional<Employee> lockByUsername(@Param("username") String username);
}
