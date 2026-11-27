-- =============================================================
-- 实验四：系统安全认证模块 —— 统一账号表
-- 库：medical_system   作者：田明（2023400662）
-- 说明：患者、医生、管理员三类角色统一由 sys_user 承载，
--       ref_id 关联业务主键（患者→patient.id，医生→doctor.id，管理员为空），
--       密码为 SHA-256(明文 + 固定盐)，生产环境应替换为 BCrypt。
-- =============================================================

USE medical_system;

DROP TABLE IF EXISTS sys_user;

CREATE TABLE sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '账号主键',
    username    VARCHAR(40)  NOT NULL COMMENT '登录账号',
    password    VARCHAR(100) NOT NULL COMMENT '密码摘要 SHA-256(明文+盐)',
    role        VARCHAR(20)  NOT NULL COMMENT '角色 PATIENT/DOCTOR/ADMIN',
    ref_id      BIGINT       NULL     COMMENT '业务主键：patient.id 或 doctor.id',
    real_name   VARCHAR(30)  NULL     COMMENT '姓名，仅用于界面展示',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_role (role)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '系统统一账号表';

-- 患者账号：ref_id 对应 patient 表主键，登录后只能访问自己的医疗数据
INSERT INTO sys_user (username, password, role, ref_id, real_name, status) VALUES
('patient01', '6ffff1af7bc06d0a5b843bf0ecc1d487225bfa4ec54dce7eed701a8ea29471ad', 'PATIENT', 1, '张三', 1),
('patient02', '6ffff1af7bc06d0a5b843bf0ecc1d487225bfa4ec54dce7eed701a8ea29471ad', 'PATIENT', 2, '李四', 1),
('doctor01',  '6ffff1af7bc06d0a5b843bf0ecc1d487225bfa4ec54dce7eed701a8ea29471ad', 'DOCTOR',  1, '张明远', 1),
('admin',     '899157be3b6f2e95fef9ee25d2abfcf7775cab5d1de81e104a15d34643dd6620', 'ADMIN',  NULL, '系统管理员', 1);

-- 校验
SELECT id, username, role, ref_id, real_name, status FROM sys_user ORDER BY id;
