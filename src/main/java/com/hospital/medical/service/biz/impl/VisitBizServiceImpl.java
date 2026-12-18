package com.hospital.medical.service.biz.impl;

import com.hospital.medical.entity.Doctor;
import com.hospital.medical.entity.DoctorSchedule;
import com.hospital.medical.entity.Medicine;
import com.hospital.medical.entity.Patient;
import com.hospital.medical.entity.Prescription;
import com.hospital.medical.entity.PrescriptionItem;
import com.hospital.medical.entity.Registration;
import com.hospital.medical.exception.BizException;
import com.hospital.medical.exception.DuplicateRegistrationException;
import com.hospital.medical.exception.SimulatedBizException;
import com.hospital.medical.guard.BookingGuard;
import com.hospital.medical.lock.DistributedLock;
import com.hospital.medical.service.DoctorService;
import com.hospital.medical.service.MedicineService;
import com.hospital.medical.service.PatientService;
import com.hospital.medical.service.PrescriptionItemService;
import com.hospital.medical.service.PrescriptionService;
import com.hospital.medical.service.RegistrationService;
import com.hospital.medical.service.ScheduleService;
import com.hospital.medical.service.biz.VisitBizService;
import com.hospital.medical.vo.PrescriptionLine;
import com.hospital.medical.vo.VisitRequest;
import com.hospital.medical.vo.VisitResult;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 挂号业务编排实现。
 *
 * <p>设计要点：</p>
 * 1. 高内聚低耦合：排班、挂号、处方、库存各自独立 Service，本层只做顺序编排与异常转换；
 * 2. 事务边界：三个对外方法都标注 @Transactional(rollbackFor = Exception.class)，
 *    一个 HTTP 请求内的扣号源、写挂号、开处方、扣库存共用一个数据库事务；
 * 3. 异常可读：抛出的 BizException 由全局异常处理器转成前端友好提示，
 *    不把 SQL、堆栈等实现细节暴露给用户。
 */
@Service
public class VisitBizServiceImpl implements VisitBizService {

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Resource
    private ScheduleService scheduleService;
    @Resource
    private RegistrationService registrationService;
    @Resource
    private PrescriptionService prescriptionService;
    @Resource
    private PrescriptionItemService prescriptionItemService;
    @Resource
    private MedicineService medicineService;
    @Resource
    private PatientService patientService;
    @Resource
    private DoctorService doctorService;
    @Resource
    private BookingGuard bookingGuard;

    /**
     * 仅挂号。实验七在此叠加两层保护：
     * 1. {@link DistributedLock} 以“医生 + 日期 + 时段”为粒度加 Redisson 锁，
     *    同一排班的并发请求串行进入临界区，从根上消除“读余量 → 扣余量”的超卖窗口；
     * 2. {@link BookingGuard} 在外层做熔断与降级，数据库异常累积到阈值即快速失败。
     */
    @Override
    @DistributedLock(key = "'schedule:' + #request.doctorId + ':' + #request.workDate + ':' + #request.period")
    @Transactional(rollbackFor = Exception.class)
    public VisitResult registerOnly(VisitRequest request) {
        return bookingGuard.protect("挂号", () -> doVisit(request, false));
    }

    @Override
    @DistributedLock(key = "'schedule:' + #request.doctorId + ':' + #request.workDate + ':' + #request.period")
    @Transactional(rollbackFor = Exception.class)
    public VisitResult registerWithPrescription(VisitRequest request) {
        return bookingGuard.protect("挂号开方", () -> doVisit(request, true));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public VisitResult simulateRollback(VisitRequest request) {
        // 完整走一遍流程（号源已扣、挂号与处方已写入、库存已扣），再抛异常验证回滚
        doVisit(request, true);
        throw new SimulatedBizException();
    }

    /**
     * 挂号主流程。
     *
     * @param prescribe 是否需要开方并扣库存
     */
    private VisitResult doVisit(VisitRequest request, boolean prescribe) {
        validate(request);

        Patient patient = patientService.getById(request.getPatientId());
        if (patient == null) {
            throw new BizException(404, "患者不存在，请先建档");
        }
        Doctor doctor = doctorService.getById(request.getDoctorId());
        if (doctor == null) {
            throw new BizException(404, "医生不存在");
        }

        // 1. 排班校验：确认医生在该日期时段出诊
        DoctorSchedule schedule = scheduleService.requireSchedule(
                request.getDoctorId(), request.getWorkDate(), request.getPeriod());

        // 2. 重复挂号校验：同一患者同一排班不允许两个有效号
        if (registrationService.countActiveBySchedule(patient.getId(), schedule.getId()) > 0) {
            throw new DuplicateRegistrationException();
        }

        // 3. 号源扣减：条件更新，余量为 0 时影响行数为 0，抛 NoSourceException
        scheduleService.deductSource(schedule.getId());

        // 4. 写入挂号记录
        Registration registration = new Registration();
        registration.setRegNo(nextNo("R"));
        registration.setPatientId(patient.getId());
        registration.setDoctorId(doctor.getId());
        registration.setScheduleId(schedule.getId());
        registration.setRegTime(LocalDateTime.now());
        registration.setRegType(request.getRegType() == null ? (byte) 1 : request.getRegType());
        registration.setChargeAmount(feeOf(registration.getRegType()));
        registration.setStatus((byte) 0);
        registration.setCreatedTime(LocalDateTime.now());
        registrationService.save(registration);

        VisitResult result = new VisitResult();
        result.setRegistrationId(registration.getId());
        result.setRegNo(registration.getRegNo());
        result.setScheduleId(schedule.getId());
        result.setPatientName(patient.getName());
        result.setDoctorName(doctor.getName());
        result.setWorkDate(schedule.getWorkDate());
        result.setPeriod(schedule.getPeriod());

        // 5. 处方生成 + 6. 库存扣减：与上面步骤同处一个事务
        if (prescribe) {
            if (request.getItems() == null || request.getItems().isEmpty()) {
                throw new BizException(400, "开方时请至少录入一条药品明细");
            }
            Prescription prescription = new Prescription();
            prescription.setPrescNo(nextNo("PC"));
            prescription.setRegistrationId(registration.getId());
            prescription.setDiagnosis(request.getDiagnosis() == null ? "门诊处方" : request.getDiagnosis());
            prescription.setAdvice(request.getAdvice());
            prescription.setStatus((byte) 1);
            prescription.setCreatedTime(LocalDateTime.now());
            prescriptionService.save(prescription);

            List<String> changes = new ArrayList<>();
            for (PrescriptionLine line : request.getItems()) {
                if (line.getMedicineId() == null || line.getQuantity() == null) {
                    throw new BizException(400, "药品明细缺少药品或数量");
                }
                Medicine medicine = medicineService.getById(line.getMedicineId());
                if (medicine == null) {
                    throw new BizException(404, "药品不存在，无法开方");
                }
                // 库存不足在这里抛出 StockInsufficientException，整个事务回滚
                medicineService.deductStock(medicine.getId(), line.getQuantity(), registration.getRegNo());

                PrescriptionItem item = new PrescriptionItem();
                item.setPrescriptionId(prescription.getId());
                item.setMedicineId(medicine.getId());
                item.setDrugName(medicine.getName());
                item.setSpec(medicine.getSpec());
                item.setDosage(line.getDosage());
                item.setQuantity(line.getQuantity());
                item.setUnitPrice(medicine.getUnitPrice());
                item.setUsageMethod(line.getUsageMethod());
                prescriptionItemService.save(item);

                changes.add(String.format("%s -%d（剩余 %d）", medicine.getName(), line.getQuantity(),
                        medicineService.getById(medicine.getId()).getStock()));
            }
            result.setPrescNo(prescription.getPrescNo());
            result.setStockChanges(changes);
        }

        // 回读最新号源余量，便于接口调用方核对扣减结果
        result.setAvailableSource(scheduleService.getById(schedule.getId()).getAvailableSource());
        return result;
    }

    private void validate(VisitRequest request) {
        if (request.getPatientId() == null || request.getDoctorId() == null
                || request.getWorkDate() == null || request.getPeriod() == null) {
            throw new BizException(400, "请完整选择患者、医生、就诊日期与时段");
        }
    }

    private BigDecimal feeOf(Byte regType) {
        return switch (regType) {
            case 2 -> new BigDecimal("30.00");
            case 3 -> new BigDecimal("50.00");
            default -> new BigDecimal("12.00");
        };
    }

    /** 业务编号：前缀 + 秒级时间戳 + 4 位随机，满足业务唯一键 */
    private String nextNo(String prefix) {
        return prefix + LocalDateTime.now().format(NO_FMT)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
