package com.eurobake.auth;

import com.eurobake.auth.employee.AuthService;
import com.eurobake.auth.employee.Employee;
import com.eurobake.auth.employee.EmployeeRepository;
import com.eurobake.common.audit.ActivityLogRepository;
import com.eurobake.common.error.BusinessException;
import com.eurobake.common.test.DatabaseVendors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Migrations, mappings and locking queries on a real database; run with -Pcontainers -Dit.vendor=... */
@SpringBootTest(properties = "eurobake.auth.hash-iterations=1000")
@ActiveProfiles(resolver = DatabaseVendors.Profile.class)
@Import(DatabaseVendors.Container.class)
class DatabaseVendorIT {

    @Autowired
    AuthService auth;

    @Autowired
    EmployeeRepository employees;

    @Autowired
    ActivityLogRepository activity;

    @Test
    void setupLoginAndLockoutWorkOnThisVendor() {
        AuthService.Session session = auth.setup("Owner", "first-admin-password");
        assertThat(session.user().username()).isEqualTo("owner");

        assertThatThrownBy(() -> auth.login("owner", "wrong password"))
                .isInstanceOf(BusinessException.class);
        assertThat(auth.login("OWNER", "first-admin-password").token()).isNotBlank();

        Employee owner = employees.findByUsername("owner").orElseThrow();
        assertThat(owner.getLastLoginAt()).isNotNull();
        assertThat(owner.getFailedAttempts()).isZero();
        assertThat(activity.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, 10)).getContent())
                .extracting(log -> log.getActivity()).contains("Signed in", "Created the first administrator");
    }
}
