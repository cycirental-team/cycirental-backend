package kr.ac.cyci.deptrental.notification;

import java.util.List;
import kr.ac.cyci.deptrental.auth.AuthService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final AuthService auth;
    private final ApplicationEventPublisher events;
    public NotificationService(NotificationRepository notifications, AuthService auth, ApplicationEventPublisher events) {
        this.notifications = notifications; this.auth = auth; this.events = events;
    }
    public record Changed(Long userId) {}
    @Transactional
    public void create(Long userId, Long rentalId, String type, String message) {
        notifications.save(new Notification(userId, rentalId, type, message));
        events.publishEvent(new Changed(userId));
    }
    @Transactional(readOnly = true)
    public List<NotificationView> list(String token) {
        Long userId = auth.authenticate(token).getId();
        return notifications.findTop100ByUserIdOrderByIdDesc(userId).stream().map(NotificationView::from).toList();
    }
    @Transactional
    public NotificationView markRead(String token, Long id) {
        Long userId = auth.authenticate(token).getId();
        Notification n = notifications.findByIdAndUserId(id, userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "알림을 찾을 수 없습니다."));
        n.markRead();
        events.publishEvent(new Changed(userId));
        return NotificationView.from(n);
    }
}
