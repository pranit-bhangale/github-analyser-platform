CREATE SCHEMA IF NOT EXISTS auth;

CREATE TABLE auth.users (
    id              UUID         NOT NULL DEFAULT gen_random_uuid(),
    github_id       BIGINT       NOT NULL,
    github_username VARCHAR(100) NOT NULL,
    display_name    VARCHAR(200) NOT NULL,
    avatar_url      VARCHAR(500),
    access_token    TEXT         NOT NULL,
    token_scopes    VARCHAR(500),
    role            VARCHAR(50)  NOT NULL DEFAULT 'USER',
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    last_login_at   TIMESTAMPTZ,

    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_github_id UNIQUE (github_id),
    CONSTRAINT chk_users_role CHECK (role IN ('USER'))
);

CREATE INDEX idx_users_github_username ON auth.users (github_username);

CREATE TABLE auth.refresh_tokens (
    id             UUID        NOT NULL,
    user_id        UUID        NOT NULL,
    token_hash     CHAR(64)    NOT NULL,
    expires_at     TIMESTAMPTZ NOT NULL,
    revoked_at     TIMESTAMPTZ,
    replaced_by_id UUID,
    user_agent     VARCHAR(512),
    ip_address     VARCHAR(64),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT uk_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id)
        REFERENCES auth.users (id) ON DELETE CASCADE,
    CONSTRAINT fk_refresh_tokens_replaced_by FOREIGN KEY (replaced_by_id)
        REFERENCES auth.refresh_tokens (id) ON DELETE SET NULL
);

CREATE INDEX idx_refresh_tokens_user_id ON auth.refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires_at ON auth.refresh_tokens (expires_at);
CREATE INDEX idx_refresh_tokens_active ON auth.refresh_tokens (user_id, expires_at)
    WHERE revoked_at IS NULL;
