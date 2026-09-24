ALTER TABLE password_reset_token
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
