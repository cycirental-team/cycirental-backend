ALTER TABLE notifications ADD COLUMN type VARCHAR(40) NOT NULL DEFAULT 'GENERAL';
CREATE INDEX ix_notifications_user_id_id ON notifications (user_id, id);
