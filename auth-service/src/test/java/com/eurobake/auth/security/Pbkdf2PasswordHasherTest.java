package com.eurobake.auth.security;

import com.eurobake.auth.config.AuthProperties;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Pbkdf2PasswordHasherTest {

    private final Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher(
            new AuthProperties("test", null, null, 3, 2000, null, List.of()));

    @Test
    void roundTripsAndRejectsWrongPasswords() {
        String hash = hasher.encode("correct horse battery");
        assertThat(hash).startsWith("pbkdf2-sha256$2000$");
        assertThat(hasher.matches("correct horse battery", hash)).isTrue();
        assertThat(hasher.matches("correct horse batterY", hash)).isFalse();
        assertThat(hasher.upgradeEncoding(hash)).isFalse();
    }

    @Test
    void acceptsHashesWrittenByTheDesktopSystem() throws Exception {
        // Built exactly like eurobakePOSIS.Accounts.hash() in the Swing application.
        byte[] salt = "0123456789abcdef".getBytes();
        byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec("Pandesal!26".toCharArray(), salt, 1000, 256)).getEncoded();
        String legacy = "pbkdf2-sha256$1000$" + Base64.getEncoder().encodeToString(salt)
                + "$" + Base64.getEncoder().encodeToString(derived);

        assertThat(hasher.matches("Pandesal!26", legacy)).isTrue();
        assertThat(hasher.upgradeEncoding(legacy)).as("fewer rounds than configured").isTrue();
    }

    @Test
    void rejectsMalformedOrUnknownFormats() {
        assertThat(hasher.matches("x", "plaintext")).isFalse();
        assertThat(hasher.matches("x", "bcrypt$10$abc$def")).isFalse();
        assertThat(hasher.matches("x", "pbkdf2-sha256$99999999$AA==$AA==")).isFalse();
        assertThat(hasher.matches("x", "pbkdf2-sha256$1000$%%%$AA==")).isFalse();
    }
}
