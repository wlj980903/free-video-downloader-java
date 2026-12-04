-- Run once as a MySQL admin (root) to create the app database + user.
-- Replace YOUR_PASSWORD with your real password. Do not commit real secrets.
--
-- Compatible with MySQL 5.7 / 8.0.
-- If the user already exists, skip the CREATE USER lines or ignore the error.
--
-- Windows example:
--   "D:\greensoft\mysql\mysql-8.0.40-winx64\bin\mysql.exe" -uroot -p < deploy\mysql\init-local-mysql.sql
-- CentOS:
--   mysql -uroot -p < /opt/saveany/backend-java/deploy/mysql/init-local-mysql.sql

CREATE DATABASE IF NOT EXISTS saveany
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

-- MySQL 8.0+:
-- CREATE USER IF NOT EXISTS 'saveany'@'localhost' IDENTIFIED BY 'YOUR_PASSWORD';
-- CREATE USER IF NOT EXISTS 'saveany'@'127.0.0.1' IDENTIFIED BY 'YOUR_PASSWORD';

-- MySQL 5.7 / portable:
CREATE USER 'saveany'@'localhost' IDENTIFIED BY 'YOUR_PASSWORD';
CREATE USER 'saveany'@'127.0.0.1' IDENTIFIED BY 'YOUR_PASSWORD';

GRANT ALL PRIVILEGES ON saveany.* TO 'saveany'@'localhost';
GRANT ALL PRIVILEGES ON saveany.* TO 'saveany'@'127.0.0.1';
FLUSH PRIVILEGES;

-- Application tables are created by Flyway on startup (classpath:db/migration/V1__init.sql).
