package com.eurobake.auth;

import com.eurobake.auth.employee.EmployeeRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "eurobake.auth.hash-iterations=1000")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class AuthFlowTest {

    private static final String ADMIN_PASSWORD = "first-admin-password";

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtDecoder decoder;

    @Autowired
    EmployeeRepository employees;

    private String adminToken;

    @BeforeEach
    void firstAdministrator() throws Exception {
        String body = employees.count() == 0
                ? mvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("owner", ADMIN_PASSWORD)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
                : login("owner", ADMIN_PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        adminToken = JsonPath.read(body, "$.token");
    }

    @Test
    void setupRunsOnlyOnce() throws Exception {
        mvc.perform(get("/api/auth/setup")).andExpect(jsonPath("$.required").value(false));
        mvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("intruder", "another-password")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_COMPLETE"));
    }

    @Test
    void tokenCarriesRoleAndEmployeeId() {
        Jwt jwt = decoder.decode(adminToken);
        assertThat(jwt.getSubject()).isEqualTo("owner");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ADMIN");
        assertThat(jwt.getClaims()).containsKey("uid");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("eurobake-auth");
    }

    @Test
    void staffAccountLocksAfterThreeWrongPasswordsUntilUnblocked() throws Exception {
        String name = "cashier-" + UUID.randomUUID().toString().substring(0, 8);
        String created = mvc.perform(post("/api/auth/employees").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + name + "\",\"password\":\"cashier-password\",\"role\":\"STAFF\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(created, "$.id");

        login(name, "wrong-password-1").andExpect(status().isUnauthorized());
        login(name, "wrong-password-2").andExpect(status().isUnauthorized());
        login(name, "wrong-password-3").andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));
        login(name, "cashier-password").andExpect(status().isLocked());

        mvc.perform(post("/api/auth/employees/{id}/unblock", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        login(name, "cashier-password").andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("STAFF"));
    }

    @Test
    void administratorsAreNeverLockedOut() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("owner", "not-the-password").andExpect(status().isUnauthorized());
        }
        login("owner", ADMIN_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void unknownUserGetsTheSameAnswerAsAWrongPassword() throws Exception {
        login("nobody-here", "whatever-password").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(header().exists("X-Trace-Id"));
    }

    @Test
    void staffCannotManageAccounts() throws Exception {
        String name = "staff-" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/auth/employees").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + name + "\",\"password\":\"staff-password\",\"role\":\"STAFF\"}"));
        String staffToken = JsonPath.read(login(name, "staff-password").andReturn().getResponse().getContentAsString(), "$.token");
        mvc.perform(get("/api/auth/employees").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/employees")).andExpect(status().isUnauthorized());
    }

    @Test
    void lastAdministratorCannotBeDemoted() throws Exception {
        String me = mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + adminToken))
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(me, "$.id");
        mvc.perform(post("/api/auth/employees/{id}/block", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SELF_CHANGE"));
    }

    @Test
    void validationErrorsNameTheField() throws Exception {
        mvc.perform(post("/api/auth/employees").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"x\",\"password\":\"short\",\"role\":\"STAFF\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.username").exists())
                .andExpect(jsonPath("$.fields.password").exists());
    }

    @Test
    void jwksPublishesOnlyThePublicKey() throws Exception {
        mvc.perform(get("/oauth2/jwks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].alg").value("RS256"))
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    @Test
    void clientCredentialsGrantIssuesScopedServiceTokens() throws Exception {
        String body = mvc.perform(post("/oauth2/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "client_credentials")
                        .param("client_id", "sales-service")
                        .param("client_secret", "local-dev-only-sales-secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token_type").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        Jwt jwt = decoder.decode(JsonPath.read(body, "$.access_token"));
        assertThat(jwt.getClaimAsString("scope")).isEqualTo("inventory.write");

        mvc.perform(post("/oauth2/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "client_credentials")
                        .param("client_id", "sales-service")
                        .param("client_secret", "guess"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("invalid_client"));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credentials(username, password)));
    }

    private static String credentials(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }
}
