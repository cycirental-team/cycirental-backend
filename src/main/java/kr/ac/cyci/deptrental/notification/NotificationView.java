package kr.ac.cyci.deptrental.notification;

import java.time.Instant;

public record NotificationView(Long id, String type, String message, Long rentalId, Instant createdAt, Instant readAt) {
    public static NotificationView from(Notification n) {
        return new NotificationView(n.getId(), n.getType(), n.getMessage(), n.getRentalId(), n.getCreatedAt(), n.getReadAt());
    }
}
