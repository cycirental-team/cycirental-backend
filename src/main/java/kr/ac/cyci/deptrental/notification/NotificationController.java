package kr.ac.cyci.deptrental.notification;

import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService service;
    public NotificationController(NotificationService service) { this.service = service; }
    @GetMapping public List<NotificationView> list(@RequestHeader(value = "Authorization", required = false) String header) { return service.list(token(header)); }
    @PatchMapping("/{id}/read") public NotificationView read(@RequestHeader(value = "Authorization", required = false) String header, @PathVariable Long id) { return service.markRead(token(header), id); }
    private String token(String header) { return header != null && header.startsWith("Bearer ") ? header.substring(7) : null; }
}
