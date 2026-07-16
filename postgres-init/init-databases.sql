-- Runs automatically on first container start (docker-entrypoint-initdb.d).
-- Creates one database per saga-participant service. Schema/tables inside
-- each database are created by that service itself on boot (see each
-- Application class's "CREATE TABLE IF NOT EXISTS" migration step).
CREATE DATABASE inventory_db;
CREATE DATABASE payment_db;
CREATE DATABASE shipping_db;
