-- One schema and one user per business service (database per service).
-- Dev-only passwords: local demo stack, never a real deployment.
CREATE DATABASE IF NOT EXISTS courses_db;
CREATE DATABASE IF NOT EXISTS students_db;
CREATE DATABASE IF NOT EXISTS enrollments_db;

CREATE USER IF NOT EXISTS 'course_svc'@'%' IDENTIFIED BY 'course_pass';
CREATE USER IF NOT EXISTS 'student_svc'@'%' IDENTIFIED BY 'student_pass';
CREATE USER IF NOT EXISTS 'enrollment_svc'@'%' IDENTIFIED BY 'enrollment_pass';

GRANT ALL PRIVILEGES ON courses_db.* TO 'course_svc'@'%';
GRANT ALL PRIVILEGES ON students_db.* TO 'student_svc'@'%';
GRANT ALL PRIVILEGES ON enrollments_db.* TO 'enrollment_svc'@'%';
