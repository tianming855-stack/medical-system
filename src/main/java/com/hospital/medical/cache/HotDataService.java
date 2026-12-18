package com.hospital.medical.cache;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.hospital.medical.entity.Department;
import com.hospital.medical.entity.Doctor;
import com.hospital.medical.mapper.DepartmentMapper;
import com.hospital.medical.mapper.DoctorMapper;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * 热点医疗数据缓存：科室与医生的列表、详情、按科室分组。
 * 控制器只调这里，不再直接查 Mapper，从而保证读路径统一走缓存。
 */
@Service
public class HotDataService {

    private static final TypeReference<List<Department>> DEPT_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<Department> DEPT_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<Doctor>> DOCTOR_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<Doctor> DOCTOR_TYPE = new TypeReference<>() {
    };

    private final RedisCacheService cache;
    private final CacheProperties props;
    private final DepartmentMapper departmentMapper;
    private final DoctorMapper doctorMapper;
    /** 本轮各键的读取次数，用于识别热点并决定是否续期 */
    private final Map<String, Integer> hitCounter = new ConcurrentHashMap<>();

    public HotDataService(RedisCacheService cache, CacheProperties props,
                          DepartmentMapper departmentMapper, DoctorMapper doctorMapper) {
        this.cache = cache;
        this.props = props;
        this.departmentMapper = departmentMapper;
        this.doctorMapper = doctorMapper;
    }

    public List<Department> listDepartments() {
        bump(CacheKeys.DEPT_LIST);
        return cache.getOrLoad(CacheKeys.DEPT_LIST, DEPT_LIST_TYPE,
                () -> departmentMapper.selectList(
                        new LambdaQueryWrapper<Department>().orderByAsc(Department::getId)),
                props.getDeptTtl());
    }

    public Department getDepartment(Long id) {
        String key = CacheKeys.DEPT_ITEM + id;
        bump(key);
        return cache.getOrLoad(key, DEPT_TYPE,
                () -> departmentMapper.selectById(id), props.getDeptTtl());
    }

    public List<Doctor> listDoctors() {
        bump(CacheKeys.DOCTOR_LIST);
        return cache.getOrLoad(CacheKeys.DOCTOR_LIST, DOCTOR_LIST_TYPE,
                () -> doctorMapper.selectList(
                        new LambdaQueryWrapper<Doctor>().orderByAsc(Doctor::getId)),
                props.getDoctorTtl());
    }

    public Doctor getDoctor(Long id) {
        String key = CacheKeys.DOCTOR_ITEM + id;
        bump(key);
        return cache.getOrLoad(key, DOCTOR_TYPE,
                () -> doctorMapper.selectById(id), props.getDoctorTtl());
    }

    public List<Doctor> listDoctorsByDept(Long deptId) {
        String key = CacheKeys.DOCTOR_BY_DEPT + deptId;
        bump(key);
        return cache.getOrLoad(key, DOCTOR_LIST_TYPE,
                () -> doctorMapper.selectList(new LambdaQueryWrapper<Doctor>()
                        .eq(Doctor::getDepartmentId, deptId)
                        .orderByAsc(Doctor::getId)),
                props.getDoctorTtl());
    }

    /** 科室写操作后失效：列表、详情、以及该科室下的医生分组 */
    public void evictDepartment(Long id) {
        cache.delete(CacheKeys.DEPT_LIST);
        if (id != null) {
            cache.delete(CacheKeys.DEPT_ITEM + id);
            cache.delete(CacheKeys.DOCTOR_BY_DEPT + id);
        }
    }

    /** 医生写操作后失效：列表、详情与所有按科室分组（分组归属可能变化） */
    public void evictDoctor(Long id) {
        cache.delete(CacheKeys.DOCTOR_LIST);
        if (id != null) {
            cache.delete(CacheKeys.DOCTOR_ITEM + id);
        }
        cache.deleteByPrefix(CacheKeys.DOCTOR_BY_DEPT);
    }

    /** 全量失效，供运维接口调用 */
    public Map<String, Long> evictAll() {
        Map<String, Long> r = new java.util.LinkedHashMap<>();
        r.put("department", cache.deleteByPrefix(CacheKeys.DEPT_PREFIX));
        r.put("doctor", cache.deleteByPrefix(CacheKeys.DOCTOR_PREFIX));
        return r;
    }

    private void bump(String key) {
        hitCounter.merge(key, 1, Integer::sum);
    }

    /** 定时任务读取：本轮热点键（读次数大于阈值），用于续期 */
    public Map<String, Integer> hotspots(int threshold) {
        Map<String, Integer> r = new java.util.LinkedHashMap<>();
        hitCounter.forEach((k, v) -> {
            if (v >= threshold) {
                r.put(k, v);
            }
        });
        return r;
    }

    public void resetHotspots() {
        hitCounter.clear();
    }
}
