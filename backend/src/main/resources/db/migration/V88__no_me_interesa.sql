-- «No me interesa» sincronizado: anuncios que una persona con sesión ocultó de sus resultados de búsqueda. Sin sesión
-- la lista vive solo en el navegador; al iniciar sesión el portal la fusiona aquí. Máximo 500 por persona (se
-- descartan los más antiguos).
CREATE TABLE listing.hidden_listing (
    user_id    uuid        NOT NULL,
    listing_id uuid        NOT NULL REFERENCES listing.listing (id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, listing_id)
);
CREATE INDEX ix_hidden_listing_user ON listing.hidden_listing (user_id, created_at);
