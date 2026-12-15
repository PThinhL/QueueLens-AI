USE queuelens;

-- Khởi tạo 3 nhóm quầy chuẩn kèm thời gian phục vụ mặc định và ngưỡng đông
INSERT INTO counter_categories (id, name, default_service_sec, low_max, medium_max) VALUES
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
INSERT INTO locations (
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