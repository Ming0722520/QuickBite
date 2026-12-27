-- Use phone as the required unique login identifier; email becomes optional.

ALTER TABLE app_user
    MODIFY COLUMN email VARCHAR(120) NULL,
    MODIFY COLUMN phone VARCHAR(30) NOT NULL,
    DROP INDEX uq_app_user_email,
    ADD CONSTRAINT uq_app_user_phone UNIQUE (phone);
