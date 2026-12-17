package dev.showcase.controller;

import dev.showcase.dto.LoginInput;
import dev.showcase.dto.PasswordInput;
import dev.showcase.entity.AdminSession;
import dev.showcase.service.AuthService;
import dev.showcase.vo.AdminViews.Session;
import dev.showcase.vo.AdminViews.User;
import dev.showcase.vo.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    ApiResponse<User> login(@Valid @RequestBody LoginInput input) {
        return ApiResponse.ok(auth.login(input));
    }

    @PostMapping("/logout")
    ApiResponse<Void> logout(@RequestAttribute AdminSession admin) {
        auth.logout(admin);
        return ApiResponse.ok(null);
    }

    @GetMapping("/me")
    ApiResponse<User> me(@RequestAttribute AdminSession admin) {
        return ApiResponse.ok(new User(admin.userId(), admin.username()));
    }

    @PutMapping("/password")
    ApiResponse<Void> password(@RequestAttribute AdminSession admin, @Valid @RequestBody PasswordInput input) {
        auth.password(admin, input);
        return ApiResponse.ok(null);
    }

    @GetMapping("/sessions")
    ApiResponse<List<Session>> sessions(@RequestAttribute AdminSession admin) {
        return ApiResponse.ok(auth.sessions(admin));
    }

    @DeleteMapping("/sessions/{id}")
    ApiResponse<Void> revoke(@RequestAttribute AdminSession admin, @PathVariable long id) {
        auth.revoke(admin, id);
        return ApiResponse.ok(null);
    }
}
