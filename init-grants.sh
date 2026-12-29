#!/bin/sh
set -e
mysql -u root -p"${MYSQL_ROOT_PASSWORD}" <<-EOSQL
  CREATE USER IF NOT EXISTS '${DB_USER}'@'%' IDENTIFIED BY '${DB_PASSWORD}';
  GRANT ALL PRIVILEGES ON user_db.* TO '${DB_USER}'@'%';
  GRANT ALL PRIVILEGES ON product_db.* TO '${DB_USER}'@'%';
  GRANT ALL PRIVILEGES ON order_db.* TO '${DB_USER}'@'%';
  GRANT ALL PRIVILEGES ON payment_db.* TO '${DB_USER}'@'%';
  GRANT ALL PRIVILEGES ON delivery_db.* TO '${DB_USER}'@'%';
  FLUSH PRIVILEGES;
EOSQL
