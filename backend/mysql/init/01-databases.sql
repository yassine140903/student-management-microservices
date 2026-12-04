CREATE DATABASE IF NOT EXISTS products_db;
CREATE DATABASE IF NOT EXISTS suppliers_db;
CREATE DATABASE IF NOT EXISTS purchases_db;

CREATE USER IF NOT EXISTS 'product_user'@'%' IDENTIFIED BY 'product_pass';
CREATE USER IF NOT EXISTS 'supplier_user'@'%' IDENTIFIED BY 'supplier_pass';
CREATE USER IF NOT EXISTS 'purchase_user'@'%' IDENTIFIED BY 'purchase_pass';

GRANT ALL PRIVILEGES ON products_db.* TO 'product_user'@'%';
GRANT ALL PRIVILEGES ON suppliers_db.* TO 'supplier_user'@'%';
GRANT ALL PRIVILEGES ON purchases_db.* TO 'purchase_user'@'%';
