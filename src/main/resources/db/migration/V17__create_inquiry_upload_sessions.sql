CREATE TABLE inquiry_upload_sessions (
    upload_session_id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    object_key VARCHAR(512) NOT NULL UNIQUE,
    expected_content_type VARCHAR(100) NOT NULL,
    expected_content_length BIGINT NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX inquiry_upload_sessions_user_status_idx ON inquiry_upload_sessions (user_id, status);
