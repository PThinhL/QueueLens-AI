-- Hệ quản trị: MariaDB 12.2.2 (Port 3307)
CREATE DATABASE IF NOT EXISTS queuelens
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE queuelens;

-- Bảng người dùng (xác thực JWT, chống spam theo user_id & khóa quyền gửi feedback)
CREATE TABLE IF NOT EXISTS users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- Bảng 3 nhóm quầy chuẩn (Nước, Thức ăn, Thủ tục)
CREATE TABLE IF NOT EXISTS counter_categories (
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    default_service_sec INT NOT NULL,
    low_max INT NOT NULL,
    medium_max INT NOT NULL
) ENGINE=InnoDB;

-- Bảng địa điểm / quầy hàng cụ thể theo từng cửa hàng
CREATE TABLE IF NOT EXISTS locations (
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
        FOREIGN KEY (category_id) REFERENCES counter_categories(id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_locations_user
        FOREIGN KEY (created_by) REFERENCES users(id)
        ON UPDATE CASCADE ON DELETE SET NULL
) ENGINE=InnoDB;

-- Bảng lịch sử các lượt quét hàng chờ
CREATE TABLE IF NOT EXISTS queue_reports (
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
        FOREIGN KEY (location_id) REFERENCES locations(id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_reports_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE=InnoDB;

-- Bảng phản hồi thực tế của người dùng về thời gian chờ
CREATE TABLE IF NOT EXISTS wait_feedbacks (
    id INT AUTO_INCREMENT PRIMARY KEY,
    report_id INT NOT NULL,
    location_id INT NOT NULL,
    user_id INT NOT NULL,
    actual_wait_sec INT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_feedback_report (report_id),
    CONSTRAINT fk_feedbacks_report
        FOREIGN KEY (report_id) REFERENCES queue_reports(id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_feedbacks_location
        FOREIGN KEY (location_id) REFERENCES locations(id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_feedbacks_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE=InnoDB;