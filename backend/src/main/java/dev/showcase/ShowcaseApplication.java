package dev.showcase;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@SpringBootApplication
@EnableScheduling
public class ShowcaseApplication {
    public static void main(String[] args) throws IOException {
        if (args.length == 1 && "--hash-password".equals(args[0])) {
            hashPassword();
            return;
        }
        SpringApplication.run(ShowcaseApplication.class, args);
    }

    private static void hashPassword() throws IOException {
        String password = System.getenv("APP_PASSWORD_INPUT");
        if (password == null && System.console() != null) {
            char[] line = System.console().readPassword();
            if (line != null) password = new String(line);
        } else if (password == null) {
            var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            password = input.readLine();
        }
        if (password == null || password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            System.err.println("Password must be nonblank and at most 72 UTF-8 bytes.");
            System.exit(2);
        }
        System.out.println(new BCryptPasswordEncoder().encode(password));
    }

    @Bean
    BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
