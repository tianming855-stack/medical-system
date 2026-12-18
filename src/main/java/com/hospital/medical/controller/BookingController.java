package com.hospital.medical.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hospital.medical.common.Result;
import com.hospital.medical.entity.DoctorSchedule;
import com.hospital.medical.entity.Medicine;
import com.hospital.medical.exception.BizException;
import com.hospital.medical.guard.RateLimit;
import com.hospital.medical.security.LoginUser;
import com.hospital.medical.security.RequireRole;
import com.hospital.medical.security.Role;
import com.hospital.medical.security.UserContext;
import com.hospital.medical.service.MedicineService;
import com.hospital.medical.service.ScheduleService;
import com.hospital.medical.service.biz.VisitBizService;
import com.hospital.medical.vo.VisitRequest;
import com.hospital.medical.vo.VisitResult;
import jakarta.annotation.Resource;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 在线挂号与就诊接口。
 * Controller 只负责参数接收与结果包装，业务流程全部在 VisitBizService 中编排。
 */
@RestController
@RequestMapping("/api/v1/booking")
public class BookingController {

    @Resource
    private VisitBizService visitBizService;
    @Resource
    private ScheduleService scheduleService;
    @Resource
    private MedicineService medicineService;

    /** 查询医生排班与剩余号源（高频读接口，套上限流） */
    @GetMapping("/schedules")
    @RateLimit(name = "schedule-query")
    public Result<List<DoctorSchedule>> schedules(@RequestParam Long doctorId,
                                                  @RequestParam(required = false) String workDate) {
        LocalDate date = workDate == null || workDate.isBlank() ? null : LocalDate.parse(workDate);
        return Result.ok(scheduleService.listByDoctor(doctorId, date));
    }

    /** 查询药品库存列表 */
    @GetMapping("/medicines")
    public Result<List<Medicine>> medicines() {
        return Result.ok(medicineService.list(
                new LambdaQueryWrapper<Medicine>().orderByAsc(Medicine::getId)));
    }

    /** 仅挂号：校验排班、重复挂号与号源；患者只能为本人挂号 */
    @PostMapping("/register")
    @RateLimit(name = "booking")
    @RequireRole({Role.ADMIN, Role.DOCTOR, Role.PATIENT})
    public Result<VisitResult> register(@RequestBody VisitRequest request) {
        LoginUser user = UserContext.get();
        if (user.getRole() == Role.PATIENT) {
            if (request.getPatientId() == null) {
                request.setPatientId(user.getRefId());
            } else if (!user.isPatient(request.getPatientId())) {
                throw new BizException(403, "只能为本人挂号，患者编号由登录身份确定");
            }
        }
        return Result.ok("挂号成功", visitBizService.registerOnly(request));
    }

    /** 挂号 + 开方 + 扣库存：同一事务；开方属于医生诊疗行为 */
    @PostMapping("/visit")
    @RequireRole({Role.ADMIN, Role.DOCTOR})
    public Result<VisitResult> visit(@RequestBody VisitRequest request) {
        return Result.ok("挂号与处方生成成功", visitBizService.registerWithPrescription(request));
    }

    /** 事务回滚演示：完整流程走完后人为抛异常 */
    @PostMapping("/rollback-demo")
    @RequireRole({Role.ADMIN, Role.DOCTOR})
    public Result<VisitResult> rollbackDemo(@RequestBody VisitRequest request) {
        return Result.ok(visitBizService.simulateRollback(request));
    }
}

