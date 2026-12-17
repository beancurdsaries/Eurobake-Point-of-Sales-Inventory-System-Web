package com.eurobake.auth.employee;

import com.eurobake.auth.employee.EmployeeDtos.CreateEmployeeRequest;
import com.eurobake.auth.employee.EmployeeDtos.EmployeeView;
import com.eurobake.common.audit.AuditTrail;
import com.eurobake.common.error.BusinessException;
import com.eurobake.common.security.CurrentUser;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Account management for administrators, plus self-service password changes. */
@Service
public class EmployeeService {

    private final EmployeeRepository employees;
    private final PasswordEncoder hasher;
    private final AuditTrail audit;
    private final Clock clock;

    public EmployeeService(EmployeeRepository employees, PasswordEncoder hasher, AuditTrail audit, Clock clock) {
        this.employees = employees;
        this.hasher = hasher;
        this.audit = audit;
        this.clock = clock;
    }

    public static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public List<EmployeeView> list() {
        return employees.findAllByOrderByUsernameAsc().stream().map(EmployeeView::of).toList();
    }

    @Transactional
    public EmployeeView create(CreateEmployeeRequest request) {
        Employee created = createAccount(request.username(), request.password(), request.role());
        audit.record("Created " + created.getRole() + " account " + created.getUsername());
        return EmployeeView.of(created);
    }

    /** Shared by the admin API, first-run setup and demo data. Validation happens at the API edge. */
    Employee createAccount(String username, String password, Employee.Role role) {
        String name = normalize(username);
        if (employees.existsByUsername(name)) {
            throw BusinessException.conflict("USERNAME_TAKEN", "The username " + name + " is already in use.");
        }
        return employees.save(new Employee(name, hasher.encode(password), role, clock.instant()));
    }

    @Transactional
    public EmployeeView changeRole(long id, Employee.Role role) {
        Employee employee = find(id);
        if (employee.getRole() == role) {
            return EmployeeView.of(employee);
        }
        rejectSelf(employee, "change your own role");
        if (employee.isActiveAdmin()) {
            requireAnotherActiveAdmin();
        }
        employee.changeRole(role, clock.instant());
        audit.record("Changed " + employee.getUsername() + " to " + role);
        return EmployeeView.of(employee);
    }

    @Transactional
    public EmployeeView block(long id) {
        Employee employee = find(id);
        rejectSelf(employee, "block your own account");
        if (employee.isActiveAdmin()) {
            requireAnotherActiveAdmin();
        }
        employee.block(clock.instant());
        audit.record("Blocked " + employee.getUsername());
        return EmployeeView.of(employee);
    }

    @Transactional
    public EmployeeView unblock(long id) {
        Employee employee = find(id);
        employee.unblock(clock.instant());
        audit.record("Unblocked " + employee.getUsername());
        return EmployeeView.of(employee);
    }

    @Transactional
    public void resetPassword(long id, String password) {
        Employee employee = find(id);
        employee.changePasswordHash(hasher.encode(password), clock.instant());
        audit.record("Reset the password of " + employee.getUsername());
    }

    @Transactional
    public void delete(long id) {
        Employee employee = find(id);
        rejectSelf(employee, "delete your own account");
        if (employee.isActiveAdmin()) {
            requireAnotherActiveAdmin();
        }
        employees.delete(employee);
        audit.record("Deleted account " + employee.getUsername());
    }

    @Transactional
    public void changeOwnPassword(String username, String current, String replacement) {
        Employee employee = employees.findByUsername(username)
                .orElseThrow(() -> BusinessException.notFound("Your account"));
        if (!hasher.matches(current, employee.getPasswordHash())) {
            throw BusinessException.badRequest("WRONG_PASSWORD", "The current password is incorrect.");
        }
        if (current.equals(replacement)) {
            throw BusinessException.badRequest("SAME_PASSWORD", "Choose a password you have not just used.");
        }
        employee.changePasswordHash(hasher.encode(replacement), clock.instant());
        audit.record(username, "Changed their password");
    }

    private Employee find(long id) {
        return employees.findById(id).orElseThrow(() -> BusinessException.notFound("Employee #" + id));
    }

    private void rejectSelf(Employee employee, String action) {
        if (Objects.equals(employee.getUsername(), CurrentUser.current().username())) {
            throw BusinessException.conflict("SELF_CHANGE", "You cannot " + action + ".");
        }
    }

    private void requireAnotherActiveAdmin() {
        if (employees.countByRoleAndStatus(Employee.Role.ADMIN, Employee.Status.ACTIVE) <= 1) {
            throw BusinessException.conflict("LAST_ADMIN", "Keep at least one active administrator.");
        }
    }
}
