CREATE SCHEMA IF NOT EXISTS source;

CREATE TABLE source.repo_metadata (
    id                UUID         NOT NULL DEFAULT gen_random_uuid(),
    user_id           UUID         NOT NULL,
    github_repo_id    BIGINT       NOT NULL,
    owner             VARCHAR(100) NOT NULL,
    name              VARCHAR(200) NOT NULL,
    full_name         VARCHAR(301) NOT NULL,
    description       TEXT,
    html_url          VARCHAR(500) NOT NULL,
    is_private        BOOLEAN      NOT NULL DEFAULT FALSE,
    is_fork           BOOLEAN      NOT NULL DEFAULT FALSE,
    is_archived       BOOLEAN      NOT NULL DEFAULT FALSE,
    visibility        VARCHAR(20)  NOT NULL DEFAULT 'PUBLIC',
    default_branch    VARCHAR(255),
    head_commit_sha   VARCHAR(40),
    primary_language  VARCHAR(100),
    stargazers_count  INT          NOT NULL DEFAULT 0,
    forks_count       INT          NOT NULL DEFAULT 0,
    disk_usage_kb     INT          NOT NULL DEFAULT 0,
    pushed_at         TIMESTAMPTZ,
    github_updated_at TIMESTAMPTZ,
    last_synced_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    version           BIGINT       NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_repo_metadata PRIMARY KEY (id),
    CONSTRAINT uk_repo_metadata_user_github_repo UNIQUE (user_id, github_repo_id),
    CONSTRAINT fk_repo_metadata_user FOREIGN KEY (user_id)
        REFERENCES auth.users (id) ON DELETE CASCADE
);

CREATE INDEX idx_repo_metadata_user_pushed
    ON source.repo_metadata (user_id, pushed_at DESC NULLS LAST);

CREATE INDEX idx_repo_metadata_user_full_name
    ON source.repo_metadata (user_id, full_name);
