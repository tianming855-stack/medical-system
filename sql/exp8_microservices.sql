-- =====================================================================
-- 实验八：单体系统微服务拆分 —— 按业务边界建独立库
-- 拆分原则：用户域（patient/sys_user）、挂号域（department/doctor/schedule/registration）、
--           药品域（medicine/medicine_stock_log）各自独立，跨域只允许通过接口调用。
-- 执行：mysql -u medical -p medical_system < exp8_microservices.sql
-- =====================================================================

DROP DATABASE IF EXISTS medical_user;
DROP DATABASE IF EXISTS medical_registration;
DROP DATABASE IF EXISTS medical_drug;

-- ---------------------------------------------------------------------
-- 1. 用户服务库 medical_user（端口 8082）
-- ---------------------------------------------------------------------
CREATE DATABASE medical_user DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE TABLE medical_user.patient LIKE medical_system.patient;
INSERT INTO medical_user.patient SELECT * FROM medical_system.patient;
CREATE TABLE medical_user.sys_user LIKE medical_system.sys_user;
INSERT INTO medical_user.sys_user SELECT * FROM medical_system.sys_user;

-- ---------------------------------------------------------------------
-- 2. 挂号服务库 medical_registration（端口 8083）
-- ---------------------------------------------------------------------
CREATE DATABASE medical_registration DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE TABLE medical_registration.department LIKE medical_system.department;
INSERT INTO medical_registration.department SELECT * FROM medical_system.department;
CREATE TABLE medical_registration.doctor LIKE medical_system.doctor;
INSERT INTO medical_registration.doctor SELECT * FROM medical_system.doctor;
CREATE TABLE medical_registration.doctor_schedule LIKE medical_system.doctor_schedule;
INSERT INTO medical_registration.doctor_schedule SELECT * FROM medical_system.doctor_schedule;
CREATE TABLE medical_registration.registration LIKE medical_system.registration;
INSERT INTO medical_registration.registration SELECT * FROM medical_system.registration;

-- ---------------------------------------------------------------------
-- 3. 药品服务库 medical_drug（端口 8084）
-- ---------------------------------------------------------------------
CREATE DATABASE medical_drug DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE TABLE medical_drug.medicine LIKE medical_system.medicine;
INSERT INTO medical_drug.medicine SELECT * FROM medical_system.medicine;
CREATE TABLE medical_drug.medicine_stock_log LIKE medical_system.medicine_stock_log;
INSERT INTO medical_drug.medicine_stock_log SELECT * FROM medical_system.medicine_stock_log;

-- ---------------------------------------------------------------------
-- 4. 授权：微服务统一用 medical 账号访问各自库
-- ---------------------------------------------------------------------
GRANT ALL PRIVILEGES ON medical_user.* TO 'medical'@'localhost';
GRANT ALL PRIVILEGES ON medical_registration.* TO 'medical'@'localhost';
GRANT ALL PRIVILEGES ON medical_drug.* TO 'medical'@'localhost';
FLUSH PRIVILEGES;

