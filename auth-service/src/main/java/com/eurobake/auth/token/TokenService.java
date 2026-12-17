package com.eurobake.auth.token;

import com.eurobake.auth.config.AuthProperties;
import com.eurobake.auth.employee.Employee;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Issues short-lived RS256 tokens for employees (one shift) and for calling services. */
@Service
public class TokenService {

    public record IssuedToken(String value, Instant expiresAt) {
    }

    private final JwtEncoder encoder;
    private final AuthProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, AuthProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedToken forEmployee(Employee employee) {
        Instant now = clock.instant();
        JwtClaimsSet claims = base(now, properties.tokenTtl().toSeconds())
                .subject(employee.getUsername())
                .claim("uid", employee.getId())
                .claim("roles", List.of(employee.getRole().name()))
                .build();
        return sign(claims);
    }

    public IssuedToken forService(AuthProperties.ServiceClient client) {
        Instant now = clock.instant();
        JwtClaimsSet claims = base(now, properties.serviceTokenTtl().toSeconds())
                .subject(client.id())
                .claim("scope", String.join(" ", client.scopes()))
                .build();
        return sign(claims);
    }

    private JwtClaimsSet.Builder base(Instant now, long ttlSeconds) {
        return JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(ttlSeconds))
                .id(UUID.randomUUID().toString());
    }

    private IssuedToken sign(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(value, claims.getExpiresAt());
    }
}
