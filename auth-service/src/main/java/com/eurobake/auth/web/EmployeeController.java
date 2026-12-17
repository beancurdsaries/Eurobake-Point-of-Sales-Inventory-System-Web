package com.eurobake.auth.web;

import com.eurobake.auth.employee.EmployeeDtos.ChangeRoleRequest;
import com.eurobake.auth.employee.EmployeeDtos.CreateEmployeeRequest;
import com.eurobake.auth.employee.EmployeeDtos.EmployeeView;
import com.eurobake.auth.employee.EmployeeDtos.ResetPasswordRequest;
import com.eurobake.auth.employee.EmployeeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/auth/employees")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Account manager")
public class EmployeeController {

    private final EmployeeService accounts;

    public EmployeeController(EmployeeService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public List<EmployeeView> list() {
        return accounts.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeView create(@Valid @RequestBody CreateEmployeeRequest request) {
        return accounts.create(request);
    }

    @PatchMapping("/{id}")
    public EmployeeView changeRole(@PathVariable long id, @Valid @RequestBody ChangeRoleRequest request) {
        return accounts.changeRole(id, request.role());
    }

    @PostMapping("/{id}/block")
    public EmployeeView block(@PathVariable long id) {
        return accounts.block(id);
    }

    @PostMapping("/{id}/unblock")
    public EmployeeView unblock(@PathVariable long id) {
        return accounts.unblock(id);
    }

    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable long id, @Valid @RequestBody ResetPasswordRequest request) {
        accounts.resetPassword(id, request.password());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        accounts.delete(id);
    }
}
