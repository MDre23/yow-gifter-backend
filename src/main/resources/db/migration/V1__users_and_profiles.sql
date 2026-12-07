-- 1. Table Utilisateurs (Users)
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    username VARCHAR(100) NOT NULL UNIQUE,
    first_name VARCHAR(100),
    last_name VARCHAR(100),
    phone VARCHAR(50),
    city VARCHAR(100) NOT NULL DEFAULT 'Yaoundé',
    neighborhood VARCHAR(150) NOT NULL,
    age INTEGER CHECK (age >= 16 AND age <= 120),
    bio TEXT,
    avatar_url VARCHAR(500),
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_username ON users(username);

-- 2. Table Catégories (Categories)
CREATE TABLE categories (
    id BIGSERIAL PRIMARY KEY,
    slug VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL UNIQUE,
    description TEXT,
    icon_name VARCHAR(100)
);

-- Insertion des catégories officielles
INSERT INTO categories (id, slug, name, description, icon_name) VALUES
(1, 'livres-manuels', 'Livres & Manuels', 'Manuels scolaires, polycopies universitaires, annales et romans.', 'book-open-solid'),
(2, 'vetements-textiles', 'Vêtements & Textiles', 'Vêtements, pulls, vestes, chaussures et linge de maison.', 'tshirt-solid'),
(3, 'mobilier-logement', 'Mobilier & Logement', 'Bureaux, chaises, étagères, lampes et ustensiles.', 'couch-solid'),
(4, 'informatique-tech', 'Informatique & Tech', 'PC portables, calculatrices, écrans, claviers.', 'laptop-solid'),
(5, 'equipements-domestiques', 'Équipements domestiques', 'Petit électroménager, vaisselle, ventilateurs.', 'blender-solid'),
(6, 'autres', 'Autres', 'Tout objet utile et réutilisable du quotidien.', 'box-open-solid')
ON CONFLICT (slug) DO NOTHING;
SELECT setval('categories_id_seq', (SELECT MAX(id) FROM categories));

-- 3. Table Signalements (Reports)
CREATE TABLE reports (
    id BIGSERIAL PRIMARY KEY,
    reporter_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    reported_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    donation_id BIGINT, -- Clé étrangère ajoutée plus tard
    reason VARCHAR(40) NOT NULL CHECK (reason IN ('NO_SHOW', 'ASKED_FOR_MONEY', 'FAKE_LISTING', 'INAPPROPRIATE_BEHAVIOR', 'OTHER')),
    details VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'REVIEWED', 'RESOLVED', 'DISMISSED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);