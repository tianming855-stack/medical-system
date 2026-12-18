package com.hospital.medical.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hospital.medical.common.Result;
import com.hospital.medical.entity.MedicalFile;
import com.hospital.medical.exception.BizException;
import com.hospital.medical.mapper.MedicalFileMapper;
import com.hospital.medical.security.RequireRole;
import com.hospital.medical.security.Role;
import com.hospital.medical.security.UserContext;
import com.hospital.medical.service.FileStorageService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 医疗影像与处方图片接口。
 * 上传、查看要求已登录；删除限医生与管理员。
 * 患者只能看到自己上传的文件，避免通过列表接口遍历他人影像。
 */
@RestController
@RequestMapping("/api/v1/file")
public class FileController {

    private final FileStorageService storage;
    private final MedicalFileMapper mapper;

    public FileController(FileStorageService storage, MedicalFileMapper mapper) {
        this.storage = storage;
        this.mapper = mapper;
    }

    @PostMapping("/upload")
    public Result<MedicalFile> upload(@RequestParam("file") MultipartFile file,
                                      @RequestParam(defaultValue = "IMAGING") String bizType,
                                      @RequestParam(required = false) Long bizId) {
        return Result.ok("上传成功", storage.store(file, bizType, bizId, UserContext.get()));
    }

    /** 列表：患者只看本人，医生与管理员可按业务类型筛选全部 */
    @GetMapping("/list")
    public Result<List<MedicalFile>> list(@RequestParam(required = false) String bizType,
                                          @RequestParam(required = false) Long bizId) {
        LambdaQueryWrapper<MedicalFile> w = new LambdaQueryWrapper<MedicalFile>()
                .eq(MedicalFile::getStatus, (byte) 1)
                .eq(bizType != null && !bizType.isBlank(), MedicalFile::getBizType,
                        bizType == null ? null : bizType.toUpperCase())
                .eq(bizId != null, MedicalFile::getBizId, bizId)
                .orderByDesc(MedicalFile::getId);
        Role role = UserContext.role();
        if (role == Role.PATIENT) {
            w.eq(MedicalFile::getUploaderId, UserContext.get().getUserId());
        }
        return Result.ok(mapper.selectList(w));
    }

    @GetMapping("/{id}")
    public Result<MedicalFile> detail(@PathVariable Long id) {
        MedicalFile f = storage.getById(id);
        Role role = UserContext.role();
        if (role == Role.PATIENT && !f.getUploaderId().equals(UserContext.get().getUserId())) {
            throw new BizException(403, "无权查看他人的医疗影像");
        }
        return Result.ok(f);
    }

    @DeleteMapping("/{id}")
    @RequireRole({Role.DOCTOR, Role.ADMIN})
    public Result<Void> delete(@PathVariable Long id) {
        storage.delete(id);
        return Result.ok("删除成功", null);
    }

    /** 存储概况，仅统计数量与体积，不含患者隐私，登录即可查看 */
    @GetMapping("/stat")
    public Result<Map<String, Object>> stat() {
        List<MedicalFile> all = mapper.selectList(
                new LambdaQueryWrapper<MedicalFile>().eq(MedicalFile::getStatus, (byte) 1));
        long imaging = all.stream().filter(f -> "IMAGING".equals(f.getBizType())).count();
        long prescription = all.stream().filter(f -> "PRESCRIPTION".equals(f.getBizType())).count();
        long bytes = all.stream().mapToLong(f -> f.getFileSize() == null ? 0 : f.getFileSize()).sum();
        return Result.ok(Map.of(
                "total", all.size(),
                "imaging", imaging,
                "prescription", prescription,
                "totalBytes", bytes,
                "totalMb", Math.round(bytes / 1048576.0 * 100) / 100.0));
    }
}
