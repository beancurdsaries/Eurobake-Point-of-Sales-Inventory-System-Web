package com.eurobake.auth.employee;

import com.eurobake.auth.config.AuthProperties;
import com.eurobake.auth.employee.EmployeeDtos.EmployeeView;
import com.eurobake.auth.token.TokenService;
import com.eurobake.auth.token.TokenService.IssuedToken;
import com.eurobake.common.audit.AuditTrail;
import com.eurobake.common.error.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/** Sign-in with account lockout, and the one-time creation of the first administrator. */
@Service
public class AuthService {

    public record Session(String token, Instant expiresAt, EmployeeView user) {
    }

    private final EmployeeRepository employees;
    private final EmployeeService accounts;
    private final PasswordEncoder hasher;
    private final TokenService tokens;
    private final AuditTrail audit;
    private final AuthProperties properties;
    private final Clock clock;
    private final String decoyHash;

    public AuthService(EmployeeRepository employees, EmployeeService accounts, PasswordEncoder hasher,
                       TokenService tokens, AuditTrail audit, AuthProperties properties, Clock clock) {
        this.employees = employees;
        this.accounts = accounts;
        this.hasher = hasher;
        this.tokens = tokens;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
        // Unknown usernames still pay for one hash, so response time does not reveal which accounts exist.
        this.decoyHash = hasher.encode("decoy-password-for-timing");
    }

    /**
     * Failed attempts must be saved even though the call ends in an error, so business errors do
     * not roll the transaction back. The row lock makes concurrent guesses count one by one.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public Session login(String username, String password) {
        String name = EmployeeService.normalize(username);
        Optional<Employee> found = employees.lockByUsername(name);
        if (found.isEmpty()) {
            hasher.matches(password, decoyHash);
            throw invalidCredentials();
        }
        Employee employee = found.get();
        if (employee.getStatus() == Employee.Status.BLOCKED) {
            throw blocked();
        }
        Instant now = clock.instant();
        if (!hasher.matches(password, employee.getPasswordHash())) {
            boolean nowBlocked = employee.recordFailedLogin(properties.maxFailedAttempts(), now);
            audit.record(name, nowBlocked
                    ? "Account blocked after " + properties.maxFailedAttempts() + " failed sign-ins"
                    : "Failed sign-in");
            throw nowBlocked ? blocked() : invalidCredentials();
        }
        if (hasher.upgradeEncoding(employee.getPasswordHash())) {
            employee.changePasswordHash(hasher.encode(password), now);
        }
        employee.recordSuccessfulLogin(now);
        audit.record(name, "Signed in");
        return session(employee);
    }

    @Transactional(readOnly = true)
    public boolean setupRequired() {
        return employees.count() == 0;
    }

    /** Serializable isolation stops two browsers from both claiming the first administrator. */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public Session setup(String username, String password) {
        if (employees.count() > 0) {
            throw BusinessException.conflict("SETUP_COMPLETE", "Setup is complete. Sign in instead.");
        }
        Employee admin = accounts.createAccount(username, password, Employee.Role.ADMIN);
        admin.recordSuccessfulLogin(clock.instant());
        audit.record(admin.getUsername(), "Created the first administrator");
        return session(admin);
    }

    private Session session(Employee employee) {
        IssuedToken token = tokens.forEmployee(employee);
        return new Session(token.value(), token.expiresAt(), EmployeeView.of(employee));
    }

    private static BusinessException invalidCredentials() {
        return new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Incorrect username or password.");
    }

    private static BusinessException blocked() {
        return new BusinessException(HttpStatus.LOCKED, "ACCOUNT_BLOCKED",
                "This account is blocked. Ask an administrator to unblock it.");
    }
}
