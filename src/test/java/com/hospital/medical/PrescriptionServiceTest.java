package com.hospital.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hospital.medical.entity.Medicine;
import com.hospital.medical.exception.StockInsufficientException;
import com.hospital.medical.service.MedicineService;
import com.hospital.medical.service.biz.VisitBizService;
import com.hospital.medical.vo.PrescriptionLine;
import com.hospital.medical.vo.VisitRequest;
import com.hospital.medical.vo.VisitResult;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 处方核心业务测试：正常开方扣库存、库存不足回滚、药品不存在等异常场景。
 */
@SpringBootTest
class PrescriptionServiceTest {

    @Autowired
    private VisitBizService visitBizService;
    @Autowired
    private MedicineService medicineService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long medicineId;

    @BeforeEach
    void prepare() {
        // 每个用例前重建一个独立排班，库存使用库里第 1 个药品
        LocalDate date = LocalDate.of(2027, 2, 10);
        // 先清理子表（处方明细 → 处方），再清理挂号与排班，避免外键约束阻止重置
        jdbcTemplate.update("DELETE FROM prescription_item WHERE prescription_id IN "
                + "(SELECT id FROM prescription WHERE registration_id IN "
                + "(SELECT id FROM registration WHERE schedule_id IN "
                + "(SELECT id FROM doctor_schedule WHERE work_date = ?)))", date);
        jdbcTemplate.update("DELETE FROM prescription WHERE registration_id IN "
                + "(SELECT id FROM registration WHERE schedule_id IN "
                + "(SELECT id FROM doctor_schedule WHERE work_date = ?))", date);
        jdbcTemplate.update("DELETE FROM registration WHERE schedule_id IN "
                + "(SELECT id FROM doctor_schedule WHERE work_date = ?)", date);
        jdbcTemplate.update("DELETE FROM doctor_schedule WHERE work_date = ?", date);
        jdbcTemplate.update("INSERT INTO doctor_schedule (doctor_id, work_date, period, total_source, "
                + "available_source, status) VALUES (5, ?, 2, 5, 5, 1)", date);
        medicineId = jdbcTemplate.queryForObject("SELECT id FROM medicine ORDER BY id LIMIT 1", Long.class);
    }

    private VisitRequest visitRequest(long patientId, int quantity) {
        VisitRequest request = new VisitRequest();
        request.setPatientId(patientId);
        request.setDoctorId(5L);
        request.setWorkDate(LocalDate.of(2027, 2, 10));
        request.setPeriod((byte) 2);
        request.setRegType((byte) 1);
        request.setDiagnosis("上呼吸道感染");
        request.setAdvice("多饮水，注意休息");
        PrescriptionLine line = new PrescriptionLine();
        line.setMedicineId(medicineId);
        line.setQuantity(quantity);
        line.setDosage("1 片/次");
        line.setUsageMethod("口服");
        request.setItems(List.of(line));
        return request;
    }

    @Test
    @DisplayName("正常开方：生成处方号，库存按数量扣减")
    void shouldCreatePrescriptionAndDeductStock() {
        Medicine before = medicineService.getById(medicineId);
        VisitResult result = visitBizService.registerWithPrescription(visitRequest(1210L, 2));
        assertNotNull(result.getPrescNo());
        assertTrue(result.getPrescNo().startsWith("PC"));
        Medicine after = medicineService.getById(medicineId);
        assertEquals(before.getStock() - 2, after.getStock(), "库存应精确扣减 2");
    }

    @Test
    @DisplayName("库存不足：抛 StockInsufficientException，库存与挂号记录全部回滚")
    void shouldRollbackWhenStockInsufficient() {
        Medicine before = medicineService.getById(medicineId);
        Integer regBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM registration", Integer.class);
        int tooMany = before.getStock() + 1000;

        assertThrows(StockInsufficientException.class,
                () -> visitBizService.registerWithPrescription(visitRequest(1211L, tooMany)));

        Medicine after = medicineService.getById(medicineId);
        Integer regAfter = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM registration", Integer.class);
        assertEquals(before.getStock(), after.getStock(), "库存必须回滚");
        assertEquals(regBefore, regAfter, "挂号记录也必须回滚");
    }

    @Test
    @DisplayName("开方未录入明细：提示至少一条药品，且不扣号源")
    void shouldRejectEmptyItems() {
        VisitRequest request = visitRequest(1212L, 1);
        request.setItems(List.of());
        Exception ex = assertThrows(Exception.class, () -> visitBizService.registerWithPrescription(request));
        assertTrue(ex.getMessage().contains("药品明细"), "应提示录入药品明细，实际：" + ex.getMessage());
        Integer left = jdbcTemplate.queryForObject(
                "SELECT available_source FROM doctor_schedule WHERE work_date = '2027-02-10'", Integer.class);
        assertEquals(5, left, "号源不应被扣减");
    }
}
