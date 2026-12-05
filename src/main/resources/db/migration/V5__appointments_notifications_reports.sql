-- =============================================================================
-- Migration V5 : Rendez-vous de remise, Notifications et Signalements
-- =============================================================================

-- 1. Rendez-vous de remise (Appointments) - 1 RDV max par conversation
CREATE TABLE appointments (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL UNIQUE REFERENCES conversations(id) ON DELETE CASCADE,
    scheduled_at TIMESTAMP WITH TIME ZONE NOT NULL,
    location VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED'
        CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    handover_code VARCHAR(16) NOT NULL UNIQUE,
    reminder_sent BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_appointments_scheduled_at ON appointments(scheduled_at);
CREATE INDEX idx_appointments_status ON appointments(status);

-- 2. Notifications utilisateur
CREATE TABLE notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(40) NOT NULL CHECK (type IN (
        'NEW_REQUEST', 'PRIORITY_GRANTED', 'PRIORITY_EXPIRED',
        'APPOINTMENT_SCHEDULED', 'APPOINTMENT_REMINDER',
        'DONATION_GIVEN', 'DONATION_DELETED', 'REQUEST_CLOSED'
    )),
    title VARCHAR(200) NOT NULL,
    body VARCHAR(500),
    link VARCHAR(255),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_notifications_user ON notifications(user_id);
CREATE INDEX idx_notifications_user_unread ON notifications(user_id) WHERE is_read = FALSE;

-- 3. Signalements citoyens (Reports)
CREATE TABLE reports (
    id BIGSERIAL PRIMARY KEY,
    reporter_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    reported_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    donation_id BIGINT REFERENCES donations(id) ON DELETE SET NULL,
    reason VARCHAR(40) NOT NULL CHECK (reason IN (
        'NO_SHOW', 'ASKED_FOR_MONEY', 'FAKE_LISTING', 'INAPPROPRIATE_BEHAVIOR', 'OTHER'
    )),
    details VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'REVIEWED', 'RESOLVED', 'DISMISSED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_reports_reporter ON reports(reporter_id);
CREATE INDEX idx_reports_reported_user ON reports(reported_user_id);
CREATE INDEX idx_reports_status ON reports(status);