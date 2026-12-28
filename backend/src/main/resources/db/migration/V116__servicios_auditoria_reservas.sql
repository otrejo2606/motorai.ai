-- Correcciones de la auditoría de «Servicios para su carro» (S5 y S6). Solo agrega columnas con valor por defecto
-- constante o nulas (en PostgreSQL no reescriben la tabla); es idempotente (IF NOT EXISTS).

-- S5. El tamaño del vehículo fija el precio. Cuando el servidor no puede derivarlo (vehículo declarado a mano o
--     carrocería desconocida) vale el que eligió el cliente: queda marcado para que el aliado lo confirme al recibir
--     el carro.
ALTER TABLE servicios.booking ADD COLUMN IF NOT EXISTS size_declared boolean NOT NULL DEFAULT false;

-- S6. Cancelación de una parte de un pack: lo que se pidió devolver y el descuento del pack que pierde el resto de la
--     compra, que se descuenta del reembolso (refund_amount = total - pack_discount_lost).
ALTER TABLE servicios.booking ADD COLUMN IF NOT EXISTS refund_amount numeric(12, 2);
ALTER TABLE servicios.booking ADD COLUMN IF NOT EXISTS pack_discount_lost numeric(12, 2) NOT NULL DEFAULT 0;
