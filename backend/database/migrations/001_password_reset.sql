USE queuelens;
CREATE TABLE password_resets (
    user_id INT NOT NULL PRIMARY KEY,
    otp_verifier BINARY(48) NULL,
    expires_at DATETIME(6) NOT NULL,
    failed_attempts TINYINT UNSIGNED NOT NULL DEFAULT 0,
    resend_after DATETIME(6) NOT NULL,
    send_window_ends_at DATETIME(6) NOT NULL,
    sends_in_window TINYINT UNSIGNED NOT NULL,
    CONSTRAINT fk_password_resets_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;
