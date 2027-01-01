--liquibase formatted sql

--changeset order-service:0002-add-currency
ALTER TABLE orders
    ADD COLUMN currency VARCHAR(3);

ALTER TABLE orders
    ADD CONSTRAINT orders_currency_check
        CHECK (currency IN ('USD', 'KHR'));