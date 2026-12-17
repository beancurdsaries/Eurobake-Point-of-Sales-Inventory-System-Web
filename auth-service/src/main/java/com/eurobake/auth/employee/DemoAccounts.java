package com.eurobake.auth.employee;

import com.eurobake.common.audit.AuditTrail;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * With the {@code demo} profile, an empty database gets the same practice accounts as the
 * desktop demo. These passwords are published sample values: never enable this profile for real sales.
 */
@Component
@Profile("demo")
class DemoAccounts implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAccounts.class);

    private final EmployeeRepository employees;
    private final EmployeeService accounts;
    private final AuditTrail audit;
    private final String adminPassword;
    private final String cashierPassword;

    DemoAccounts(EmployeeRepository employees, EmployeeService accounts, AuditTrail audit,
                 @Value("${eurobake.demo.admin-password:Pandesal!26}") String adminPassword,
                 @Value("${eurobake.demo.cashier-password:Ensaymada!26}") String cashierPassword) {
        this.employees = employees;
        this.accounts = accounts;
        this.audit = audit;
        this.adminPassword = adminPassword;
        this.cashierPassword = cashierPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (employees.count() > 0) {
            return;
        }
        accounts.createAccount("demo_admin", adminPassword, Employee.Role.ADMIN);
        accounts.createAccount("demo_cashier", cashierPassword, Employee.Role.STAFF);
        audit.record("system", "Demo: created demo_admin and demo_cashier");
        log.info("Demo profile: created sample accounts demo_admin and demo_cashier");
    }
}
