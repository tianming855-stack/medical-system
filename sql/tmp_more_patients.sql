USE medical_system;
DROP PROCEDURE IF EXISTS more_bench_patients;
DELIMITER $$
CREATE PROCEDURE more_bench_patients()
BEGIN
  DECLARE i INT DEFAULT 2000;
  WHILE i < 3000 DO
    INSERT INTO patient (id, patient_no, name, gender, birth_date, id_card, phone, address, status)
    VALUES (i, CONCAT('BL', LPAD(i,8,'0')), CONCAT('压测患者', i), IF(i%2=0,2,1), '1990-01-01',
            CONCAT('4331011990', LPAD(i,6,'0')), CONCAT('137', LPAD(i,8,'0')),
            '湖南省吉首市人民南路120号', 1)
    ON DUPLICATE KEY UPDATE name = VALUES(name);
    SET i = i + 1;
  END WHILE;
END$$
DELIMITER ;
CALL more_bench_patients();
DROP PROCEDURE IF EXISTS more_bench_patients;
SELECT COUNT(*) AS patients FROM patient;
