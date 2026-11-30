package kr.ac.cyci.deptrental.notification;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "rental_id") private Long rentalId;
    @Column(nullable = false, length = 40) private String type;
    @Column(nullable = false, length = 500) private String message;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "read_at") private Instant readAt;
    protected Notification() {}
    public Notification(Long userId, Long rentalId, String type, String message) {
        this.userId = userId; this.rentalId = rentalId; this.type = type;
        this.message = message; this.createdAt = Instant.now();
    }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getRentalId() { return rentalId; }
    public String getType() { return type; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
    public void markRead() { if (readAt == null) readAt = Instant.now(); }
}
