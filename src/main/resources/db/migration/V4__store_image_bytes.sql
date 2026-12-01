-- Migration V4 : Stockage persistant des images de dons dans PostgreSQL (compatible hébergement conteneur éphémère)
ALTER TABLE donation_images
    ADD COLUMN IF NOT EXISTS content_type VARCHAR(100),
    ADD COLUMN IF NOT EXISTS image_data BYTEA;
