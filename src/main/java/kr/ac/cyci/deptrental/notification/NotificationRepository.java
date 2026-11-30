package kr.ac.cyci.deptrental.notification;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop100ByUserIdOrderByIdDesc(Long userId);
    Optional<Notification> findByIdAndUserId(Long id, Long userId);
}
