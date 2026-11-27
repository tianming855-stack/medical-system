-- =============================================================
-- 实验三：医疗系统业务逻辑与事务处理
-- 数据库：medical_system    字符集：utf8mb4    引擎：InnoDB
-- 说明：在实验二 6 表基础上新增 3 表（医生排班、药品、库存流水），
--       并给处方明细补充药品外键，用于挂号号源扣减与药品库存扣减。
--       本脚本为完整库结构，先删后建，可重复执行。
-- =============================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS medicine_stock_log;
DROP TABLE IF EXISTS prescription_item;
DROP TABLE IF EXISTS prescription;
DROP TABLE IF EXISTS registration;
DROP TABLE IF EXISTS doctor_schedule;
DROP TABLE IF EXISTS medicine;
DROP TABLE IF EXISTS doctor;
DROP TABLE IF EXISTS patient;
DROP TABLE IF EXISTS department;

SET FOREIGN_KEY_CHECKS = 1;

-- -------------------------------------------------------------
-- 1. 科室表 department
-- -------------------------------------------------------------
CREATE TABLE department (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '科室主键',
  dept_code    VARCHAR(20)  NOT NULL                COMMENT '科室编码，业务唯一标识',
  dept_name    VARCHAR(50)  NOT NULL                COMMENT '科室名称',
  location     VARCHAR(100) DEFAULT NULL            COMMENT '科室位置',
  phone        VARCHAR(20)  DEFAULT NULL            COMMENT '科室联系电话',
  status       TINYINT      NOT NULL DEFAULT 1      COMMENT '状态 1启用 0停用',
  created_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dept_code (dept_code),
  CONSTRAINT ck_department_status CHECK (status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='科室信息表';

-- -------------------------------------------------------------
-- 2. 医生表 doctor
-- -------------------------------------------------------------
CREATE TABLE doctor (
  id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '医生主键',
  doctor_no     VARCHAR(20) NOT NULL                COMMENT '医生工号，业务唯一标识',
  name          VARCHAR(30) NOT NULL                COMMENT '姓名',
  gender        TINYINT     NOT NULL                COMMENT '性别 1男 2女',
  title         VARCHAR(20) DEFAULT NULL            COMMENT '职称',
  department_id BIGINT      NOT NULL                COMMENT '所属科室，外键',
  phone         VARCHAR(20) NOT NULL                COMMENT '联系电话',
  email         VARCHAR(60) DEFAULT NULL            COMMENT '电子邮箱',
  specialty     VARCHAR(100) DEFAULT NULL           COMMENT '擅长方向',
  status        TINYINT     NOT NULL DEFAULT 1      COMMENT '状态 1在职 0停诊',
  created_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_doctor_no (doctor_no),
  KEY idx_doctor_department (department_id),
  CONSTRAINT fk_doctor_department FOREIGN KEY (department_id) REFERENCES department (id),
  CONSTRAINT ck_doctor_gender  CHECK (gender IN (1, 2)),
  CONSTRAINT ck_doctor_status  CHECK (status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='医生信息表';

-- -------------------------------------------------------------
-- 3. 患者表 patient
-- -------------------------------------------------------------
CREATE TABLE patient (
  id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '患者主键',
  patient_no  VARCHAR(20) NOT NULL                COMMENT '病历号，业务唯一标识',
  name        VARCHAR(30) NOT NULL                COMMENT '姓名',
  gender      TINYINT     NOT NULL                COMMENT '性别 1男 2女',
  birth_date  DATE        DEFAULT NULL            COMMENT '出生日期',
  phone       VARCHAR(20) NOT NULL                COMMENT '手机号',
  id_card     VARCHAR(18) DEFAULT NULL            COMMENT '身份证号',
  address     VARCHAR(200) DEFAULT NULL           COMMENT '联系地址',
  status      TINYINT     NOT NULL DEFAULT 1      COMMENT '状态 1正常 0停用',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '建档时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_patient_no (patient_no),
  UNIQUE KEY uk_patient_id_card (id_card),
  KEY idx_patient_phone (phone),
  CONSTRAINT ck_patient_gender CHECK (gender IN (1, 2)),
  CONSTRAINT ck_patient_status CHECK (status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='患者基本信息表';

-- -------------------------------------------------------------
-- 4. 医生排班表 doctor_schedule（实验三新增）
-- 一行代表某医生某天某个半天的排班，total_source 为放号总量，
-- available_source 为剩余号源，二者之比即号源状态；号源属于排班，
-- 由排班表统一维护，避免在挂号表重复记录而违反第三范式。
-- -------------------------------------------------------------
CREATE TABLE doctor_schedule (
  id               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '排班主键',
  doctor_id        BIGINT      NOT NULL                COMMENT '医生，外键',
  work_date        DATE        NOT NULL                COMMENT '出诊日期',
  period           TINYINT     NOT NULL                COMMENT '时段 1上午 2下午',
  total_source     INT         NOT NULL                COMMENT '放号总量',
  available_source INT         NOT NULL                COMMENT '剩余号源',
  status           TINYINT     NOT NULL DEFAULT 1      COMMENT '状态 1可预约 0停诊',
  created_time     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_schedule_doctor_date_period (doctor_id, work_date, period),
  KEY idx_schedule_date (work_date),
  CONSTRAINT fk_schedule_doctor FOREIGN KEY (doctor_id) REFERENCES doctor (id),
  CONSTRAINT ck_schedule_period CHECK (period IN (1, 2)),
  CONSTRAINT ck_schedule_source CHECK (available_source >= 0 AND available_source <= total_source)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='医生排班号源表';

-- -------------------------------------------------------------
-- 5. 药品表 medicine（实验三新增）
-- stock 为当前库存，safety_stock 为安全库存下限，扣减时按条件更新
-- 保证并发下库存不会被扣成负数（数据库层面的最后一道防线）。
-- -------------------------------------------------------------
CREATE TABLE medicine (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '药品主键',
  medicine_no  VARCHAR(20)  NOT NULL                COMMENT '药品编码，业务唯一标识',
  name         VARCHAR(60)  NOT NULL                COMMENT '药品名称',
  spec         VARCHAR(40)  DEFAULT NULL            COMMENT '规格',
  unit         VARCHAR(10)  DEFAULT NULL            COMMENT '计量单位',
  unit_price   DECIMAL(8,2) NOT NULL DEFAULT 0.00    COMMENT '单价',
  stock        INT          NOT NULL DEFAULT 0      COMMENT '当前库存',
  safety_stock INT          NOT NULL DEFAULT 0      COMMENT '安全库存下限',
  status       TINYINT      NOT NULL DEFAULT 1      COMMENT '状态 1可用 0停用',
  created_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_medicine_no (medicine_no),
  CONSTRAINT ck_medicine_stock CHECK (stock >= 0),
  CONSTRAINT ck_medicine_status CHECK (status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='药品库存表';

-- -------------------------------------------------------------
-- 6. 挂号记录表 registration
-- -------------------------------------------------------------
CREATE TABLE registration (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '挂号主键',
  reg_no        VARCHAR(24)  NOT NULL                COMMENT '挂号单号，业务唯一标识',
  patient_id    BIGINT       NOT NULL                COMMENT '患者，外键',
  doctor_id     BIGINT       NOT NULL                COMMENT '医生，外键',
  schedule_id   BIGINT       DEFAULT NULL            COMMENT '对应排班，外键（实验三补充）',
  reg_time      DATETIME     NOT NULL                COMMENT '挂号时间',
  reg_type      TINYINT      NOT NULL DEFAULT 1      COMMENT '类型 1普通 2专家 3急诊',
  charge_amount DECIMAL(8,2) NOT NULL DEFAULT 0.00    COMMENT '实收挂号费',
  status        TINYINT      NOT NULL DEFAULT 0      COMMENT '状态 0待诊 1就诊中 2已完成 3已取消',
  created_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_reg_no (reg_no),
  KEY idx_reg_patient (patient_id),
  KEY idx_reg_doctor (doctor_id),
  KEY idx_reg_schedule (schedule_id),
  CONSTRAINT fk_reg_patient FOREIGN KEY (patient_id) REFERENCES patient (id),
  CONSTRAINT fk_reg_doctor  FOREIGN KEY (doctor_id)  REFERENCES doctor (id),
  CONSTRAINT fk_reg_schedule FOREIGN KEY (schedule_id) REFERENCES doctor_schedule (id),
  CONSTRAINT ck_reg_type   CHECK (reg_type IN (1, 2, 3)),
  CONSTRAINT ck_reg_status CHECK (status IN (0, 1, 2, 3))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='挂号记录表';

-- -------------------------------------------------------------
-- 7. 电子处方表 prescription
-- -------------------------------------------------------------
CREATE TABLE prescription (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '处方主键',
  presc_no        VARCHAR(24)  NOT NULL                COMMENT '处方编号，业务唯一标识',
  registration_id BIGINT       NOT NULL                COMMENT '对应挂号记录，外键',
  diagnosis       VARCHAR(200) NOT NULL                COMMENT '临床诊断',
  advice          VARCHAR(500) DEFAULT NULL            COMMENT '医嘱',
  status          TINYINT      NOT NULL DEFAULT 0      COMMENT '状态 0草稿 1已开具 2已发药 3已作废',
  created_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '开方时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_presc_no (presc_no),
  KEY idx_presc_registration (registration_id),
  CONSTRAINT fk_presc_registration FOREIGN KEY (registration_id) REFERENCES registration (id),
  CONSTRAINT ck_presc_status CHECK (status IN (0, 1, 2, 3))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='电子处方表';

-- -------------------------------------------------------------
-- 8. 处方明细表 prescription_item
-- 实验三补充 medicine_id：明细必须指向药品库存表，才能在开方时扣库存
-- -------------------------------------------------------------
CREATE TABLE prescription_item (
  id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '明细主键',
  prescription_id BIGINT      NOT NULL                COMMENT '所属处方，外键',
  medicine_id     BIGINT      DEFAULT NULL            COMMENT '药品，外键（实验三补充）',
  drug_name       VARCHAR(60) NOT NULL                COMMENT '药品名称',
  spec            VARCHAR(40) DEFAULT NULL            COMMENT '规格',
  dosage          VARCHAR(40) DEFAULT NULL            COMMENT '单次用量',
  quantity        INT         NOT NULL                COMMENT '数量',
  unit_price      DECIMAL(8,2) DEFAULT NULL           COMMENT '单价',
  usage_method    VARCHAR(60) DEFAULT NULL            COMMENT '用法',
  PRIMARY KEY (id),
  KEY idx_item_prescription (prescription_id),
  KEY idx_item_medicine (medicine_id),
  CONSTRAINT fk_item_prescription FOREIGN KEY (prescription_id) REFERENCES prescription (id) ON DELETE CASCADE,
  CONSTRAINT fk_item_medicine FOREIGN KEY (medicine_id) REFERENCES medicine (id),
  CONSTRAINT ck_item_quantity CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='处方明细表';

-- -------------------------------------------------------------
-- 9. 药品库存流水表 medicine_stock_log（实验三新增）
-- 记录每一次扣减/回补，change_qty 负数表示出库，正数表示入库，
-- 用于事务回滚后可追溯的库存变动审计。
-- -------------------------------------------------------------
CREATE TABLE medicine_stock_log (
  id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '流水主键',
  medicine_id   BIGINT      NOT NULL                COMMENT '药品，外键',
  change_qty    INT         NOT NULL                COMMENT '变动数量，负数出库 正数入库',
  stock_after   INT         NOT NULL                COMMENT '变动后库存',
  biz_type      VARCHAR(20) NOT NULL                COMMENT '业务类型 REGISTER_PRESCRIBE/ROLLBACK',
  biz_no        VARCHAR(30) DEFAULT NULL            COMMENT '关联业务单号',
  created_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  PRIMARY KEY (id),
  KEY idx_log_medicine (medicine_id),
  CONSTRAINT fk_log_medicine FOREIGN KEY (medicine_id) REFERENCES medicine (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='药品库存变动流水表';

-- =============================================================
-- 基础数据
-- =============================================================
INSERT INTO department (dept_code, dept_name, location, phone) VALUES
('D001', '内科',   '门诊楼2层东区', '0743-8561001'),
('D002', '外科',   '门诊楼3层西区', '0743-8561002'),
('D003', '儿科',   '门诊楼1层南区', '0743-8561003'),
('D004', '急诊科', '急诊楼1层',     '0743-8561004');

INSERT INTO doctor (doctor_no, name, gender, title, department_id, phone, email, specialty) VALUES
('DOC001', '张明远', 1, '主任医师', 1, '13800000001', 'zhangmy@hospital.com', '高血压、冠心病'),
('DOC002', '李慧',   2, '副主任医师', 1, '13800000002', 'lihui@hospital.com', '呼吸系统疾病'),
('DOC003', '王建国', 1, '主任医师', 2, '13800000003', 'wangjg@hospital.com', '肝胆外科'),
('DOC004', '陈晓燕', 2, '主治医师', 3, '13800000004', 'chenxy@hospital.com', '小儿呼吸道感染'),
('DOC005', '周涛',   1, '医师',     4, '13800000005', 'zhoutao@hospital.com', '急诊创伤');

INSERT INTO patient (patient_no, name, gender, birth_date, phone, id_card, address) VALUES
('P2026001', '张三', 1, '1990-05-20', '13800000000', '433101199005201234', '吉首市人民路12号'),
('P2026002', '李四', 2, '1985-11-03', '13800000011', '433101198511033456', '吉首市武陵路8号'),
('P2026003', '王芳', 2, '1998-02-17', '13800000012', '433101199802175678', '吉首市乾州新区'),
('P2026004', '赵强', 1, '1976-07-09', '13800000013', '433101197607097890', '吉首市峒河街道'),
('P2026005', '孙丽', 2, '2001-09-28', '13800000014', '433101200109281234', '吉首市小溪桥'),
('P2026006', '刘洋', 1, '2012-04-15', '13800000015', '433101201204155678', '吉首市吉大路');

-- 医生排班：2026-11-27 为演示日，其中陈晓燕（医生4）上午号源已放完
INSERT INTO doctor_schedule (doctor_id, work_date, period, total_source, available_source, status) VALUES
(1, '2026-11-27', 1, 20, 20, 1),
(1, '2026-11-27', 2, 20, 20, 1),
(1, '2026-11-28', 1, 20, 20, 1),
(2, '2026-11-27', 1, 15, 15, 1),
(3, '2026-11-27', 1, 10, 10, 1),
(4, '2026-11-27', 1, 8, 0, 1),
(5, '2026-11-27', 1, 30, 30, 1);

-- 药品库存：氨氯地平片库存仅 2 盒，用于演示"库存不足"触发事务回滚
INSERT INTO medicine (medicine_no, name, spec, unit, unit_price, stock, safety_stock) VALUES
('M001', '阿莫西林胶囊',     '0.25g*24粒', '盒', 18.60, 100, 10),
('M002', '布洛芬混悬液',     '100ml',      '瓶', 22.80,  50,  5),
('M003', '头孢克肟胶囊',     '0.1g*12粒',  '盒', 28.00,   5,  2),
('M004', '氨溴索口服液',     '100ml',      '瓶', 19.90,  80,  5),
('M005', '苯磺酸氨氯地平片', '5mg*28片',   '盒', 32.50,   2,  5);

-- 业务账号授权（与应用配置一致）
GRANT SELECT, INSERT, UPDATE, DELETE ON medical_system.* TO 'medical'@'localhost';
FLUSH PRIVILEGES;

SELECT '科室' AS 表名, COUNT(*) AS 记录数 FROM department
UNION ALL SELECT '医生', COUNT(*) FROM doctor
UNION ALL SELECT '患者', COUNT(*) FROM patient
UNION ALL SELECT '排班', COUNT(*) FROM doctor_schedule
UNION ALL SELECT '药品', COUNT(*) FROM medicine
UNION ALL SELECT '挂号', COUNT(*) FROM registration
UNION ALL SELECT '处方', COUNT(*) FROM prescription
UNION ALL SELECT '处方明细', COUNT(*) FROM prescription_item;
