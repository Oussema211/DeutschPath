-- Requests sent to the AI provider per model and provider day, for the shared free-tier limit.
CREATE TABLE ai_provider_daily (
    day      date         NOT NULL,
    model    varchar(100) NOT NULL,
    requests integer      NOT NULL DEFAULT 0,
    CONSTRAINT ai_provider_daily_pk PRIMARY KEY (day, model),
    CONSTRAINT ai_provider_daily_requests_ck CHECK (requests >= 0)
);
