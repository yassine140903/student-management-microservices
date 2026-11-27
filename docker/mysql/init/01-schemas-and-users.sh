#!/bin/bash
# Runs once, on the first start of an empty MySQL volume (docker-entrypoint-initdb.d).
# Database per service: one schema + one user per service; each user is granted only its own schema.
# Passwords come from the container environment (set in .env), never from this file.

for var in MYSQL_ROOT_PASSWORD STUDENT_DB_PASSWORD COURSE_DB_PASSWORD ENROLLMENT_DB_PASSWORD; do
  value="${!var}"
  if [[ -z "$value" ]]; then
    echo "init: $var is not set" >&2
    exit 1
  fi
  # Passwords are embedded in SQL below, so restrict them to a quote-free character set.
  if [[ ! "$value" =~ ^[A-Za-z0-9_-]+$ ]]; then
    echo "init: $var may only contain letters, digits, '-' and '_'" >&2
    exit 1
  fi
done

mysql --protocol=socket -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS student_db    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS course_db     CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS enrollment_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'student_svc'@'%'    IDENTIFIED BY '${STUDENT_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'course_svc'@'%'     IDENTIFIED BY '${COURSE_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'enrollment_svc'@'%' IDENTIFIED BY '${ENROLLMENT_DB_PASSWORD}';

GRANT ALL PRIVILEGES ON student_db.*    TO 'student_svc'@'%';
GRANT ALL PRIVILEGES ON course_db.*     TO 'course_svc'@'%';
GRANT ALL PRIVILEGES ON enrollment_db.* TO 'enrollment_svc'@'%';
FLUSH PRIVILEGES;
SQL

echo "init: created student_db, course_db, enrollment_db and their users"
