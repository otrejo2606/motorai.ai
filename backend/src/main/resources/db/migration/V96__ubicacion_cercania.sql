-- add-ubicacion-cercania: ubicación aproximada para «Cerca de» y la búsqueda por cercanía (sin PostGIS).
--
-- geo.canton: cantones de Costa Rica con el código oficial de la División Territorial Administrativa (provincia 1-7 y
-- cantón de dos dígitos) y un punto de referencia aproximado (centro o cabecera, precisión de algunos km). Fuente y
-- licencia de cada punto en src/main/resources/geo/costa-rica-cantones.csv y ATTRIBUTION.md (Wikidata, CC0; GeoNames,
-- CC BY 4.0). Faltan 216 Río Cuarto, 406 San Isidro y 613 Puerto Jiménez: sin coordenadas con fuente abierta a mano.
-- geo.district: distritos (código de 5 dígitos); vacía por ahora, la búsqueda funciona por cantón.
-- geo.buyer_location: el lugar elegido por la persona con sesión (solo cantón y distrito, nunca coordenadas).
-- listing.listing: cantón y distrito del anuncio con el punto aproximado del lugar, nunca la dirección del vendedor.
CREATE SCHEMA IF NOT EXISTS geo;

CREATE TABLE geo.canton (
    code      varchar(3)   PRIMARY KEY CHECK (code ~ '^[1-7][0-9]{2}$'),
    province  varchar(20)  NOT NULL CHECK (province IN ('SAN_JOSE', 'ALAJUELA', 'CARTAGO', 'HEREDIA', 'GUANACASTE',
                                                        'PUNTARENAS', 'LIMON')),
    name      varchar(80)  NOT NULL,
    latitude  numeric(8,5) NOT NULL CHECK (latitude BETWEEN 5 AND 12),
    longitude numeric(8,5) NOT NULL CHECK (longitude BETWEEN -88 AND -82)
);

CREATE TABLE geo.district (
    code        varchar(5)   PRIMARY KEY CHECK (code ~ '^[1-7][0-9]{4}$'),
    canton_code varchar(3)   NOT NULL REFERENCES geo.canton (code),
    name        varchar(80)  NOT NULL,
    latitude    numeric(8,5) NOT NULL CHECK (latitude BETWEEN 5 AND 12),
    longitude   numeric(8,5) NOT NULL CHECK (longitude BETWEEN -88 AND -82),
    CHECK (substr(code, 1, 3) = canton_code)
);
CREATE INDEX ix_district_canton ON geo.district (canton_code);

CREATE TABLE geo.buyer_location (
    user_id       uuid        PRIMARY KEY,
    canton_code   varchar(3)  NOT NULL REFERENCES geo.canton (code),
    district_code varchar(5)  REFERENCES geo.district (code),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    CHECK (district_code IS NULL OR substr(district_code, 1, 3) = canton_code)
);

INSERT INTO geo.canton (code, province, name, latitude, longitude) VALUES
    ('101', 'SAN_JOSE', 'San José', 9.93333, -84.08330),
    ('102', 'SAN_JOSE', 'Escazú', 9.91667, -84.13333),
    ('103', 'SAN_JOSE', 'Desamparados', 9.81333, -84.04889),
    ('104', 'SAN_JOSE', 'Puriscal', 9.73336, -84.40942),
    ('105', 'SAN_JOSE', 'Tarrazú', 9.58308, -84.06482),
    ('106', 'SAN_JOSE', 'Aserrí', 9.74722, -84.14528),
    ('107', 'SAN_JOSE', 'Mora', 9.87417, -84.28222),
    ('108', 'SAN_JOSE', 'Goicoechea', 9.95602, -83.98486),
    ('109', 'SAN_JOSE', 'Santa Ana', 9.93333, -84.18333),
    ('110', 'SAN_JOSE', 'Alajuelita', 9.89081, -84.11153),
    ('111', 'SAN_JOSE', 'Vázquez de Coronado', 10.07592, -83.94804),
    ('112', 'SAN_JOSE', 'Acosta', 9.75000, -84.23333),
    ('113', 'SAN_JOSE', 'Tibás', 9.95889, -84.08250),
    ('114', 'SAN_JOSE', 'Moravia', 10.01278, -84.02222),
    ('115', 'SAN_JOSE', 'Montes de Oca', 9.94111, -84.00944),
    ('116', 'SAN_JOSE', 'Turrubares', 9.74747, -84.49752),
    ('117', 'SAN_JOSE', 'Dota', 9.58475, -83.87367),
    ('118', 'SAN_JOSE', 'Curridabat', 9.91806, -84.03333),
    ('119', 'SAN_JOSE', 'Pérez Zeledón', 9.34111, -83.74056),
    ('120', 'SAN_JOSE', 'León Cortés Castro', 9.69441, -84.06235),
    ('201', 'ALAJUELA', 'Alajuela', 10.01647, -84.21387),
    ('202', 'ALAJUELA', 'San Ramón', 10.08723, -84.46978),
    ('203', 'ALAJUELA', 'Grecia', 10.06931, -84.31358),
    ('204', 'ALAJUELA', 'San Mateo', 9.96250, -84.56111),
    ('205', 'ALAJUELA', 'Atenas', 9.98083, -84.40639),
    ('206', 'ALAJUELA', 'Naranjo', 10.10000, -84.38333),
    ('207', 'ALAJUELA', 'Palmares', 10.04833, -84.44111),
    ('208', 'ALAJUELA', 'Poás', 10.08333, -84.25000),
    ('209', 'ALAJUELA', 'Orotina', 9.91056, -84.52306),
    ('210', 'ALAJUELA', 'San Carlos', 10.61722, -84.51472),
    ('211', 'ALAJUELA', 'Zarcero', 10.21667, -84.40000),
    ('212', 'ALAJUELA', 'Sarchí', 10.16280, -84.29560),
    ('213', 'ALAJUELA', 'Upala', 10.89780, -85.01310),
    ('214', 'ALAJUELA', 'Los Chiles', 11.04000, -84.72000),
    ('215', 'ALAJUELA', 'Guatuso', 10.66667, -84.81667),
    ('301', 'CARTAGO', 'Cartago', 9.86429, -83.92071),
    ('302', 'CARTAGO', 'Paraíso', 9.84323, -83.84631),
    ('303', 'CARTAGO', 'La Unión', 9.91361, -83.99750),
    ('304', 'CARTAGO', 'Jiménez', 9.85336, -83.72273),
    ('305', 'CARTAGO', 'Turrialba', 9.88971, -83.68066),
    ('306', 'CARTAGO', 'Alvarado', 9.91593, -83.80955),
    ('307', 'CARTAGO', 'Oreamuno', 9.86917, -83.90333),
    ('308', 'CARTAGO', 'El Guarco', 9.83837, -83.98391),
    ('401', 'HEREDIA', 'Heredia', 9.99839, -84.11712),
    ('402', 'HEREDIA', 'Barva', 10.07638, -84.11554),
    ('403', 'HEREDIA', 'Santo Domingo', 9.98333, -84.08333),
    ('404', 'HEREDIA', 'Santa Bárbara', 10.06389, -84.15499),
    ('405', 'HEREDIA', 'San Rafael', 10.01817, -84.09465),
    ('407', 'HEREDIA', 'Belén', 9.98160, -84.18592),
    ('408', 'HEREDIA', 'Flores', 9.99842, -84.15814),
    ('409', 'HEREDIA', 'San Pablo', 9.99559, -84.09656),
    ('410', 'HEREDIA', 'Sarapiquí', 10.40174, -84.13348),
    ('501', 'GUANACASTE', 'Liberia', 10.62964, -85.43825),
    ('502', 'GUANACASTE', 'Nicoya', 10.20000, -85.43250),
    ('503', 'GUANACASTE', 'Santa Cruz', 10.26667, -85.65000),
    ('504', 'GUANACASTE', 'Bagaces', 10.53333, -85.25000),
    ('505', 'GUANACASTE', 'Carrillo', 10.44595, -85.55363),
    ('506', 'GUANACASTE', 'Cañas', 10.43083, -85.09722),
    ('507', 'GUANACASTE', 'Abangares', 10.28082, -84.95912),
    ('508', 'GUANACASTE', 'Tilarán', 10.43250, -84.94750),
    ('509', 'GUANACASTE', 'Nandayure', 10.00000, -85.25000),
    ('510', 'GUANACASTE', 'La Cruz', 11.07377, -85.63272),
    ('511', 'GUANACASTE', 'Hojancha', 10.05810, -85.41809),
    ('601', 'PUNTARENAS', 'Puntarenas', 9.96667, -84.83333),
    ('602', 'PUNTARENAS', 'Esparza', 9.99083, -84.66722),
    ('603', 'PUNTARENAS', 'Buenos Aires', 9.17298, -83.33277),
    ('604', 'PUNTARENAS', 'Montes de Oro', 10.09250, -84.72978),
    ('605', 'PUNTARENAS', 'Osa', 8.96171, -83.52463),
    ('606', 'PUNTARENAS', 'Quepos', 9.41297, -84.04674),
    ('607', 'PUNTARENAS', 'Golfito', 8.63871, -83.16532),
    ('608', 'PUNTARENAS', 'Coto Brus', 8.82079, -82.97092),
    ('609', 'PUNTARENAS', 'Parrita', 9.52166, -84.32289),
    ('610', 'PUNTARENAS', 'Corredores', 8.64002, -82.94600),
    ('611', 'PUNTARENAS', 'Garabito', 9.70972, -84.61444),
    ('612', 'PUNTARENAS', 'Monteverde', 10.30514, -84.80956),
    ('701', 'LIMON', 'Limón', 10.00222, -83.08404),
    ('702', 'LIMON', 'Pococí', 10.21682, -83.78483),
    ('703', 'LIMON', 'Siquirres', 10.09748, -83.50659),
    ('704', 'LIMON', 'Talamanca', 9.62083, -82.84444),
    ('705', 'LIMON', 'Matina', 10.08363, -83.28431),
    ('706', 'LIMON', 'Guácimo', 10.21290, -83.68793);

-- Sin llave foránea entre esquemas (los módulos se hablan por puertos): el servicio valida el lugar con geo.
ALTER TABLE listing.listing
    ADD COLUMN canton_code      varchar(3),
    ADD COLUMN district_code    varchar(5),
    ADD COLUMN canton_name      varchar(80),
    ADD COLUMN district_name    varchar(80),
    ADD COLUMN approx_latitude  numeric(8,5),
    ADD COLUMN approx_longitude numeric(8,5),
    ADD CONSTRAINT ck_listing_place_point CHECK ((approx_latitude IS NULL) = (approx_longitude IS NULL)),
    ADD CONSTRAINT ck_listing_place_canton CHECK (canton_code IS NULL OR canton_code ~ '^[1-7][0-9]{2}$'),
    ADD CONSTRAINT ck_listing_place_district CHECK (district_code IS NULL
        OR (canton_code IS NOT NULL AND substr(district_code, 1, 3) = canton_code));

-- Caja de límites previa a la distancia exacta (haversine) de «A menos de N km» y «Más cercanos».
CREATE INDEX ix_listing_published_place ON listing.listing (approx_latitude, approx_longitude)
    WHERE status = 'PUBLISHED' AND approx_latitude IS NOT NULL;
