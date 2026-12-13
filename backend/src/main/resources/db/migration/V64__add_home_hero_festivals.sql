CREATE TABLE IF NOT EXISTS home_hero_festival_settings (
    id TINYINT NOT NULL PRIMARY KEY,
    auto_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    force_off BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    updated_by INT NULL,
    updated_at_ms BIGINT NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE IF NOT EXISTS home_hero_festival_schedule (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    preset_id VARCHAR(32) NOT NULL,
    ornament_ids VARCHAR(100) NOT NULL,
    motion VARCHAR(16) NOT NULL,
    starts_at_ms BIGINT NOT NULL,
    ends_at_ms BIGINT NULL,
    canceled_at_ms BIGINT NULL,
    created_by INT NOT NULL,
    updated_by INT NOT NULL,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL,
    INDEX idx_hero_festival_active (canceled_at_ms, starts_at_ms, ends_at_ms)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT INTO home_hero_festival_settings (id)
SELECT 1 WHERE NOT EXISTS (SELECT 1 FROM home_hero_festival_settings WHERE id = 1);
