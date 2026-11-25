-- =====================================================================================
-- Billing: 7-day free trial, then a monthly subscription paid by Flouci or D17.
-- Payment is manual: the student pays to the school's Flouci/D17 account, uploads a screenshot of
-- the transfer, and a staff member approves it, which extends paid_until by the paid months.
-- =====================================================================================

CREATE TABLE subscriptions (
    user_id        UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    trial_ends_at  TIMESTAMPTZ NOT NULL,
    paid_until     TIMESTAMPTZ,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE payment_requests (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    method          VARCHAR(16)  NOT NULL,
    amount_millimes INTEGER      NOT NULL,
    months          SMALLINT     NOT NULL DEFAULT 1,
    reference       VARCHAR(80),                       -- transaction id / phone the student typed
    proof           BYTEA        NOT NULL,             -- screenshot (JPEG/PNG/WebP, ≤ 5 MB)
    proof_mime      VARCHAR(32)  NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    admin_note      VARCHAR(500),
    reviewed_by     UUID REFERENCES users (id) ON DELETE SET NULL,
    reviewed_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT payment_requests_method_ck CHECK (method IN ('FLOUCI', 'D17')),
    CONSTRAINT payment_requests_status_ck CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT payment_requests_months_ck CHECK (months BETWEEN 1 AND 12),
    CONSTRAINT payment_requests_amount_ck CHECK (amount_millimes > 0)
);
CREATE INDEX payment_requests_status_idx ON payment_requests (status, created_at);
CREATE INDEX payment_requests_user_idx ON payment_requests (user_id, created_at DESC);
-- At most one request waiting for review per student.
CREATE UNIQUE INDEX payment_requests_one_pending_uq ON payment_requests (user_id) WHERE status = 'PENDING';

-- Existing accounts get a fresh 7-day trial from the day billing is introduced.
INSERT INTO subscriptions (user_id, trial_ends_at)
SELECT id, now() + INTERVAL '7 days' FROM users
ON CONFLICT (user_id) DO NOTHING;
