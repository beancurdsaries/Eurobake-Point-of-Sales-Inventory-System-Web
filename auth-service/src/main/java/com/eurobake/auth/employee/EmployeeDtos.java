package com.eurobake.auth.employee;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Request and response shapes for the employee API. Entities never leave the service layer. */
public final class EmployeeDtos {

    private EmployeeDtos() {
    }

    public static final String USERNAME_RULE = "^[A-Za-z0-9._-]{3,64}$";
    public static final String USERNAME_MESSAGE = "Use 3 to 64 letters, digits, dots, dashes or underscores.";
    public static final String PASSWORD_MESSAGE = "Use a password of 10 to 128 characters.";

    public record EmployeeView(Long id, String username, Employee.Role role, Employee.Status status,
                               int failedAttempts, Instant lastLoginAt, Instant createdAt) {
        public static EmployeeView of(Employee e) {
            return new EmployeeView(e.getId(), e.getUsername(), e.getRole(), e.getStatus(),
                    e.getFailedAttempts(), e.getLastLoginAt(), e.getCreatedAt());
        }
    }

    public record CreateEmployeeRequest(
            @NotBlank @Pattern(regexp = USERNAME_RULE, message = USERNAME_MESSAGE) String username,
            @NotNull @Size(min = 10, max = 128, message = PASSWORD_MESSAGE) String password,
            @NotNull Employee.Role role) {
    }

    public record ChangeRoleRequest(@NotNull Employee.Role role) {
    }

    public record ResetPasswordRequest(@NotNull @Size(min = 10, max = 128, message = PASSWORD_MESSAGE) String password) {
    }

    public record ChangeOwnPasswordRequest(@NotBlank String currentPassword,
                                           @NotNull @Size(min = 10, max = 128, message = PASSWORD_MESSAGE)
                                           String newPassword) {
    }
}
