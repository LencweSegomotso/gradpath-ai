ALTER TABLE users ALTER COLUMN status DROP DEFAULT;

ALTER TABLE users
    ALTER COLUMN role TYPE VARCHAR(20) USING role::text;

ALTER TABLE users
    ALTER COLUMN status TYPE VARCHAR(20) USING status::text;

ALTER TABLE users
    ALTER COLUMN status SET DEFAULT 'ACTIVE';

ALTER TABLE users
    ADD CONSTRAINT chk_users_role
        CHECK (role IN ('STUDENT', 'MENTOR', 'ADMIN'));

ALTER TABLE users
    ADD CONSTRAINT chk_users_status
        CHECK (status IN ('ACTIVE', 'SUSPENDED'));

DROP TYPE user_role;
DROP TYPE account_status;
