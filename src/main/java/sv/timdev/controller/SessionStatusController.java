package sv.timdev.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
public class SessionStatusController {
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/auth/session-status")
    public ResponseEntity<Void> status() {
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }
}
