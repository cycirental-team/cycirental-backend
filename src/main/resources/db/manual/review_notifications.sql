-- 읽기 전용 사전 점검: MariaDB 프로필에서는 Flyway가 비활성화되어 있습니다.
-- 이 파일은 스키마를 변경하지 않습니다. 실제 타입과 기존 데이터를 확인한 뒤 별도로 적용하세요.
SHOW TABLES LIKE 'notifications';
SHOW CREATE TABLE users;
SHOW CREATE TABLE rentals;
-- notifications가 이미 있을 때만 실행:
-- SHOW CREATE TABLE notifications;
-- SELECT COUNT(*) FROM notifications;
-- 로컬에서 필요한 열: id, user_id, rental_id(NULL 허용), message VARCHAR(500),
-- created_at, read_at(NULL 허용), type VARCHAR(40) NOT NULL DEFAULT 'GENERAL'.
-- 기존 테이블이 있고 type과 인덱스가 없다면 실제 구조를 검토한 뒤에만 아래를 실행:
-- ALTER TABLE notifications ADD COLUMN type VARCHAR(40) NOT NULL DEFAULT 'GENERAL';
-- CREATE INDEX ix_notifications_user_id_id ON notifications (user_id, id);
-- 테이블이 없다면 사용자/대여 키의 실제 타입 및 signed 여부에 맞게 생성해야 합니다.
