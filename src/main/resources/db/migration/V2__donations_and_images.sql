-- 1. Table Annonces de Dons (Donations)
CREATE TABLE donations (
    id BIGSERIAL PRIMARY KEY,
    donor_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    category_id BIGINT NOT NULL REFERENCES categories(id) ON DELETE RESTRICT,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    condition VARCHAR(50) NOT NULL CHECK (condition IN ('NEUF', 'COMME_NEUF', 'TRES_BON', 'BON', 'POUR_PIECES')),
    status VARCHAR(50) NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'RESERVED', 'GIVEN', 'SUSPENDED')),
    city VARCHAR(100) NOT NULL DEFAULT 'Yaoundé',
    neighborhood VARCHAR(150) NOT NULL,
    quantity INTEGER NOT NULL DEFAULT 1 CHECK (quantity > 0),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_donations_status ON donations(status);

-- Liaison de la clé étrangère reports (créée dans V1)
ALTER TABLE reports ADD CONSTRAINT fk_reports_donation FOREIGN KEY (donation_id) REFERENCES donations(id) ON DELETE SET NULL;

-- 2. Table Photos des Dons (BYTEA pour stockage direct)
CREATE TABLE donation_images (
    id BIGSERIAL PRIMARY KEY,
    donation_id BIGINT NOT NULL REFERENCES donations(id) ON DELETE CASCADE,
    image_url VARCHAR(500) NOT NULL,
    content_type VARCHAR(100),
    image_data BYTEA,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 3. Table Demandes / File d'Attente FIFO
CREATE TABLE requests (
    id BIGSERIAL PRIMARY KEY,
    donation_id BIGINT NOT NULL REFERENCES donations(id) ON DELETE CASCADE,
    beneficiary_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status VARCHAR(50) NOT NULL DEFAULT 'WAITING' CHECK (status IN ('WAITING', 'PRIORITY', 'CANCELLED', 'EXPIRED', 'COMPLETED')),
    requested_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_donation_beneficiary UNIQUE (donation_id, beneficiary_id)
);

-- L'INDEX MAGIQUE POUR LA PERFORMANCE FIFO (PostgreSQL Partial Index)
-- Il ne stocke que les demandes actives, ce qui rend la recherche ultra rapide
CREATE INDEX idx_requests_fifo_active 
ON requests (donation_id, requested_at ASC)
WHERE status IN ('WAITING', 'PRIORITY');