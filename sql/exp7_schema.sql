-- ============================================================
-- 实验七：高并发场景模拟与测试部署 初始化脚本
-- 说明：
--   1. 为挂号表补一条唯一索引，作为分布式锁之外的“最后一道防线”，
--      即使锁失效也不会出现同一患者同一排班两条有效号；
--   2. 准备 300 个压测患者与 2 个专用压测排班（20 号源 / 40 号源）；
--   3. 提供压测前的复位语句，保证每轮压测起点一致。
-- ============================================================
USE medical_system;

-- 1. 唯一索引：同一患者在同一排班下只允许存在一个“已挂号”状态（status=0）
SET @idx := (SELECT COUNT(*) FROM information_schema.statistics
             WHERE table_schema = 'medical_system' AND table_name = 'registration'
               AND index_name = 'uk_patient_schedule_active');
SET @sql := IF(@idx = 0,
    'ALTER TABLE registration ADD UNIQUE KEY uk_patient_schedule_active (patient_id, schedule_id, status)',
    'SELECT "index already exists" AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 压测患者：patient_id 1001~1300，身份证号按序号生成，保证唯一
DROP PROCEDURE IF EXISTS init_bench_patients;
DELIMITER $$
CREATE PROCEDURE init_bench_patients()
BEGIN
    DECLARE i INT DEFAULT 1001;
    WHILE i <= 1300 DO
        INSERT INTO patient (id, patient_no, name, gender, birth_date, id_card, phone, address, status)
        VALUES (i, CONCAT('BL', LPAD(i, 8, '0')), CONCAT('压测患者', i), IF(i % 2 = 0, 2, 1),
                '1990-01-01', CONCAT('433101199001', LPAD(i, 6, '0')),
                CONCAT('139', LPAD(i, 8, '0')),
                '湖南省吉首市人民南路120号', 1)
        ON DUPLICATE KEY UPDATE name = VALUES(name);
        SET i = i + 1;
    END WHILE;
END$$
DELIMITER ;
CALL init_bench_patients();
DROP PROCEDURE IF EXISTS init_bench_patients;

-- 3. 专用压测排班：医生 5（周涛）2026-12-20 上午 20 个号源，医生 3 2026-12-20 上午 40 个号源
INSERT INTO doctor_schedule (doctor_id, work_date, period, total_source, available_source, status, created_time)
VALUES (5, '2026-12-20', 1, 20, 20, 1, NOW()),
       (3, '2026-12-20', 1, 40, 40, 1, NOW())
ON DUPLICATE KEY UPDATE available_source = VALUES(available_source);

-- 4. 压测前复位：清空 2026-12-20 的挂号记录并把号源恢复
--    （压测前手动执行以下三条语句即可重复实验）
-- DELETE FROM registration WHERE schedule_id IN (SELECT id FROM doctor_schedule WHERE work_date = '2026-12-20');
-- UPDATE doctor_schedule SET available_source = total_source WHERE work_date = '2026-12-20';
-- DELETE FROM prescription WHERE registration_id NOT IN (SELECT id FROM registration);
