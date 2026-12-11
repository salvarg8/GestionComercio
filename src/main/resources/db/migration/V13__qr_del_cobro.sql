-- =====================================================================
-- V13: QR de cada cobro con QR de Mercado Pago (COM49)
--
-- Las orders se crean en modo híbrido: el cliente puede pagar escaneando
-- el QR impreso de la caja o el QR del cobro que muestra el punto de venta.
-- Mercado Pago devuelve el contenido de ese QR (type_response.qr_data) sólo
-- al crear la order, así que se guarda para volver a mostrarlo al retomar
-- el cobro. Null en los cobros anteriores (modo estático) y mientras no se
-- sabe si la order se creó.
-- =====================================================================

ALTER TABLE cobros_qr ADD COLUMN qr_data varchar(1000);
