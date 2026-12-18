package com.hospital.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hospital.medical.entity.DoctorSchedule;
import com.hospital.medical.exception.NoSourceException;
import com.hospital.medical.service.ScheduleService;
import com.hospital.medical.service.biz.VisitBizService;
import com.hospital.medical.vo.VisitRequest;
import com.hospital.medical.vo.VisitResult;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 挂号核心业务测试：正常挂号、重复挂号、号源已满，以及高并发下的超卖验证（分布式锁）。
 */
@SpringBootTest
class AppointmentServiceTest {

    @Autowired
    private VisitBizService visitBizService;
    @Autowired
    private ScheduleService scheduleService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private VisitRequest request(Long patientId, Long doctorId, LocalDate date) {
        VisitRequest request = new VisitRequest();
        request.setPatientId(patientId);
        request.setDoctorId(doctorId);
        request.setWorkDate(date);
        request.setPeriod((byte) 1);
        request.setRegType((byte) 1);
        return request;
    }

    /** 造一个干净的排班，避免测试之间互相影响 */
    private DoctorSchedule prepareSchedule(long totalSource) {
        LocalDate date = LocalDate.of(2027, 1, 15);
        // 子表先删，避免外键约束导致重置失败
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
                + "available_source, status) VALUES (5, ?, 1, ?, ?, 1)", date, totalSource, totalSource);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM doctor_schedule WHERE work_date = ? AND period = 1", Long.class, date);
        return scheduleService.getById(id);
    }

    @Test
    @DisplayName("正常挂号：号源减 1，返回挂号编号")
    void shouldRegisterSuccessfully() {
        DoctorSchedule schedule = prepareSchedule(5);
        VisitResult result = visitBizService.registerOnly(
                request(1201L, 5L, LocalDate.of(2027, 1, 15)));
        assertTrue(result.getRegNo().startsWith("R"), "挂号编号应以 R 开头");
        assertEquals(4, scheduleService.getById(schedule.getId()).getAvailableSource());
    }

    @Test
    @DisplayName("重复挂号：同一患者同一排班第二次应被拒绝")
    void shouldRejectDuplicateRegistration() {
        prepareSchedule(5);
        LocalDate date = LocalDate.of(2027, 1, 15);
        visitBizService.registerOnly(request(1202L, 5L, date));
        Exception ex = assertThrows(Exception.class, () -> visitBizService.registerOnly(request(1202L, 5L, date)));
        assertTrue(ex.getMessage().contains("重复") || ex.getMessage().contains("已挂号"),
                "应提示重复挂号，实际：" + ex.getMessage());
    }

    @Test
    @DisplayName("号源已满：余量为 0 时继续挂号抛 NoSourceException")
    void shouldRejectWhenNoSourceLeft() {
        prepareSchedule(1);
        LocalDate date = LocalDate.of(2027, 1, 15);
        visitBizService.registerOnly(request(1203L, 5L, date));
        assertThrows(NoSourceException.class, () -> visitBizService.registerOnly(request(1204L, 5L, date)));
    }

    @Test
    @DisplayName("并发 100 线程抢 10 个号源：成功数恰好 10，不超卖")
    void shouldNotOversellUnderConcurrency() throws Exception {
        int total = 10;
        int threads = 100;
        DoctorSchedule schedule = prepareSchedule(total);
        LocalDate date = LocalDate.of(2027, 1, 15);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        List<String> errors = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            long patientId = 1001 + i;
            pool.submit(() -> {
                try {
                    start.await();
                    visitBizService.registerOnly(request(patientId, 5L, date));
                    success.incrementAndGet();
                } catch (Exception e) {
                    failed.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(120, TimeUnit.SECONDS), "并发任务应在 2 分钟内完成");
        pool.shutdown();

        int left = scheduleService.getById(schedule.getId()).getAvailableSource();
        Integer rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE schedule_id = ?", Integer.class, schedule.getId());

        assertEquals(total, success.get(), "成功挂号数必须等于号源总数");
        assertEquals(threads - total, failed.get(), "其余请求应失败");
        assertEquals(0, left, "余量应为 0");
        assertEquals(total, rows, "库中挂号记录数必须与号源一致，不能超卖");
    }
}
