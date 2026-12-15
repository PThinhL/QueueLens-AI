CREATE TABLE user_social_identities (
    provider VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    provider_subject VARBINARY(255) NOT NULL,
    user_id INT NOT NULL,
    PRIMARY KEY (provider, provider_subject),
    KEY idx_user_social_identities_user (user_id),
    CONSTRAINT fk_user_social_identities_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

ALTER TABLE users
    MODIFY COLUMN password_hash VARCHAR(255)
        CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL;
