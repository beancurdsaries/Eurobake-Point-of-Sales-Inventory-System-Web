package com.eurobake.auth.web;

import com.eurobake.auth.employee.AuthService;
import com.eurobake.auth.employee.AuthService.Session;
import com.eurobake.auth.employee.EmployeeDtos;
import com.eurobake.auth.employee.EmployeeDtos.ChangeOwnPasswordRequest;
import com.eurobake.auth.employee.EmployeeDtos.EmployeeView;
import com.eurobake.auth.employee.EmployeeRepository;
import com.eurobake.auth.employee.EmployeeService;
import com.eurobake.common.error.BusinessException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Sign-in")
public class AuthController {

    public record LoginRequest(@NotBlank @Size(max = 64) String username, @NotBlank @Size(max = 128) String password) {
    }

    public record SetupRequest(
            @NotBlank @Pattern(regexp = EmployeeDtos.USERNAME_RULE, message = EmployeeDtos.USERNAME_MESSAGE) String username,
            @NotBlank @Size(min = 10, max = 128, message = EmployeeDtos.PASSWORD_MESSAGE) String password) {
    }

    public record SetupStatus(boolean required) {
    }

    private final AuthService auth;
    private final EmployeeService accounts;
    private final EmployeeRepository employees;

    public AuthController(AuthService auth, EmployeeService accounts, EmployeeRepository employees) {
        this.auth = auth;
        this.accounts = accounts;
        this.employees = employees;
    }

    @PostMapping("/login")
    @Operation(summary = "Exchange a username and password for an 8-hour bearer token")
    public Session login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request.username(), request.password());
    }

    @GetMapping("/setup")
    @Operation(summary = "Whether the first administrator still needs to be created")
    public SetupStatus setupStatus() {
        return new SetupStatus(auth.setupRequired());
    }

    @PostMapping("/setup")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create the first administrator on an empty installation")
    public Session setup(@Valid @RequestBody SetupRequest request) {
        return auth.setup(request.username(), request.password());
    }

    @GetMapping("/me")
    @Transactional(readOnly = true)
    public EmployeeView me(Authentication authentication) {
        return employees.findByUsername(authentication.getName()).map(EmployeeView::of)
                .orElseThrow(() -> BusinessException.notFound("Your account"));
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(Authentication authentication, @Valid @RequestBody ChangeOwnPasswordRequest request) {
        accounts.changeOwnPassword(authentication.getName(), request.currentPassword(), request.newPassword());
    }
}
