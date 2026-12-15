-- QueueLens scanner test setup. Review only until approved.
-- Step 1: Execute CREATE DATABASE by itself. Stop if the database already exists.
CREATE DATABASE queuelens_scan_test CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- Step 2: Run from USE below to the end only after Step 1 succeeds.
USE queuelens_scan_test;

-- Base schema from database/schema.sql
-- Bảng người dùng (xác thực JWT, chống spam theo user_id & khóa quyền gửi feedback)
CREATE TABLE IF NOT EXISTS queuelens_scan_test.users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- Bảng 3 nhóm quầy chuẩn (Nước, Thức ăn, Thủ tục)
CREATE TABLE IF NOT EXISTS queuelens_scan_test.counter_categories (
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    default_service_sec INT NOT NULL,
    low_max INT NOT NULL,
    medium_max INT NOT NULL
) ENGINE=InnoDB;

-- Bảng địa điểm / quầy hàng cụ thể theo từng cửa hàng
CREATE TABLE IF NOT EXISTS queuelens_scan_test.locations (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    category_id VARCHAR(32) NOT NULL,
    lat DECIMAL(10, 7) NOT NULL,
    lng DECIMAL(10, 7) NOT NULL,
    embedding_vector JSON NULL,
    embedder_version VARCHAR(64) NULL DEFAULT 'mobilenet_v3_large_1280',
    active_counters INT NOT NULL DEFAULT 1,
    avg_service_sec FLOAT NOT NULL,
    sample_count INT NOT NULL DEFAULT 0,
    created_by INT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_category_coords (category_id, lat, lng),
    INDEX idx_coords (lat, lng),
    CONSTRAINT fk_locations_category
        FOREIGN KEY (category_id) REFERENCES queuelens_scan_test.counter_categories(id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_locations_user
        FOREIGN KEY (created_by) REFERENCES queuelens_scan_test.users(id)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE=InnoDB;

-- Bảng lịch sử các lượt quét hàng chờ
CREATE TABLE IF NOT EXISTS queuelens_scan_test.queue_reports (
    id INT AUTO_INCREMENT PRIMARY KEY,
    location_id INT NOT NULL,
    user_id INT NOT NULL,
    ai_count INT NOT NULL,
    confirmed_count INT NOT NULL,
    detector_model VARCHAR(64) NOT NULL DEFAULT 'efficientdet_lite2_fp32',
    predicted_wait_sec INT NOT NULL,
    crowd_level ENUM('LOW', 'MEDIUM', 'HIGH') NOT NULL,
    status ENUM('WAITING', 'COMPLETED', 'EXPIRED') NOT NULL DEFAULT 'WAITING',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_location_time (location_id, created_at DESC),
    INDEX idx_user_location_time (user_id, location_id, created_at DESC),
    CONSTRAINT fk_reports_location
        FOREIGN KEY (location_id) REFERENCES queuelens_scan_test.locations(id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_reports_user
        FOREIGN KEY (user_id) REFERENCES queuelens_scan_test.users(id)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE=InnoDB;

-- Bảng phản hồi thực tế của người dùng về thời gian chờ
CREATE TABLE IF NOT EXISTS queuelens_scan_test.wait_feedbacks (
    id INT AUTO_INCREMENT PRIMARY KEY,
    report_id INT NOT NULL,
    location_id INT NOT NULL,
    user_id INT NOT NULL,
    actual_wait_sec INT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_feedback_report (report_id),
    CONSTRAINT fk_feedbacks_report
        FOREIGN KEY (report_id) REFERENCES queuelens_scan_test.queue_reports(id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_feedbacks_location
        FOREIGN KEY (location_id) REFERENCES queuelens_scan_test.locations(id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_feedbacks_user
        FOREIGN KEY (user_id) REFERENCES queuelens_scan_test.users(id)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE=InnoDB;

-- Migration 001_password_reset.sql
CREATE TABLE queuelens_scan_test.password_resets (
    user_id INT NOT NULL PRIMARY KEY,
    otp_verifier BINARY(48) NULL,
    expires_at DATETIME(6) NOT NULL,
    failed_attempts TINYINT UNSIGNED NOT NULL DEFAULT 0,
    resend_after DATETIME(6) NOT NULL,
    send_window_ends_at DATETIME(6) NOT NULL,
    sends_in_window TINYINT UNSIGNED NOT NULL,
    CONSTRAINT fk_password_resets_user
        FOREIGN KEY (user_id) REFERENCES queuelens_scan_test.users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- Migration 002_social_auth.sql
CREATE TABLE queuelens_scan_test.user_social_identities (
    provider VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    provider_subject VARBINARY(255) NOT NULL,
    user_id INT NOT NULL,
    PRIMARY KEY (provider, provider_subject),
    KEY idx_user_social_identities_user (user_id),
    CONSTRAINT fk_user_social_identities_user
        FOREIGN KEY (user_id) REFERENCES queuelens_scan_test.users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

ALTER TABLE queuelens_scan_test.users
    MODIFY COLUMN password_hash VARCHAR(255)
        CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL;

-- Fixture data from database/seed.sql
-- Khởi tạo 3 nhóm quầy chuẩn kèm thời gian phục vụ mặc định và ngưỡng đông
INSERT INTO queuelens_scan_test.counter_categories (id, name, default_service_sec, low_max, medium_max) VALUES
('FNB_DRINK', 'Nước', 45, 3, 7),
('CANTEEN_FOOD', 'Thức ăn', 60, 4, 9),
('ADMIN_DESK', 'Thủ tục', 180, 2, 5)
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    default_service_sec = VALUES(default_service_sec),
    low_max = VALUES(low_max),
    medium_max = VALUES(medium_max);

-- Dữ liệu mẫu các cửa hàng phục vụ test:
-- Cụm 3 quầy nằm trong bán kính < 150m (để test hiển thị Top 3 lân cận)
-- Và 1 điểm cách ~1.55km (để test kế thừa tốc độ phục vụ trong bán kính 5km)
INSERT INTO queuelens_scan_test.locations (
    id, name, category_id, lat, lng,
    embedding_vector, embedder_version,
    active_counters, avg_service_sec, sample_count, created_by
) VALUES
(
    1, 'Highlands Coffee - Khu Đại Học', 'FNB_DRINK',
    10.8700120, 106.8030510,
    NULL, 'mobilenet_v3_large_1280',
    1, 45.0, 6, NULL
),
(
    2, 'Phúc Long - Cổng Chính', 'FNB_DRINK',
    10.8700450, 106.8030890,
    NULL, 'mobilenet_v3_large_1280',
    1, 52.0, 8, NULL
),
(
    3, 'Cơm Tấm Căn Tin Trung Tâm', 'CANTEEN_FOOD',
    10.8700900, 106.8031200,
    NULL, 'mobilenet_v3_large_1280',
    2, 65.0, 10, NULL
),
(
    4, 'Phòng Công Tác Sinh Viên', 'ADMIN_DESK',
    10.8825000, 106.8095000,
    NULL, 'mobilenet_v3_large_1280',
    2, 175.0, 7, NULL
)
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    category_id = VALUES(category_id),
    lat = VALUES(lat),
    lng = VALUES(lng),
    active_counters = VALUES(active_counters),
    avg_service_sec = VALUES(avg_service_sec),
    sample_count = VALUES(sample_count);

-- Read-only verification
SELECT DATABASE() AS active_schema, @@port AS mariadb_port;
SELECT id, name, lat, lng, active_counters, avg_service_sec FROM queuelens_scan_test.locations WHERE id = 4;
SELECT COUNT(*) AS report_count FROM queuelens_scan_test.queue_reports;
