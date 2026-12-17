package com.eurobake.auth.employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "employee")
public class Employee {

    public enum Role { ADMIN, STAFF }

    public enum Status { ACTIVE, BLOCKED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "user_role", nullable = false, length = 16)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status = Status.ACTIVE;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Employee() {
    }

    public Employee(String username, String passwordHash, Role role, Instant now) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * Records a wrong password. Staff accounts lock after {@code maxAttempts}; administrators are
     * never locked out, matching the desktop system, so the bakery cannot lose its last admin.
     *
     * @return true if this attempt blocked the account
     */
    public boolean recordFailedLogin(int maxAttempts, Instant now) {
        if (role == Role.ADMIN) {
            return false;
        }
        failedAttempts++;
        updatedAt = now;
        if (failedAttempts >= maxAttempts) {
            status = Status.BLOCKED;
            return true;
        }
        return false;
    }

    public void recordSuccessfulLogin(Instant now) {
        failedAttempts = 0;
        lastLoginAt = now;
        updatedAt = now;
    }

    public void block(Instant now) {
        status = Status.BLOCKED;
        updatedAt = now;
    }

    public void unblock(Instant now) {
        status = Status.ACTIVE;
        failedAttempts = 0;
        updatedAt = now;
    }

    public void changePasswordHash(String hash, Instant now) {
        passwordHash = hash;
        failedAttempts = 0;
        updatedAt = now;
    }

    public void changeRole(Role newRole, Instant now) {
        role = newRole;
        updatedAt = now;
    }

    public boolean isActiveAdmin() {
        return role == Role.ADMIN && status == Status.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Status getStatus() {
        return status;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
