package com.hospital.medical.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hospital.medical.cache.HotDataService;
import com.hospital.medical.entity.AiConsultLog;
import com.hospital.medical.entity.Department;
import com.hospital.medical.entity.Doctor;
import com.hospital.medical.mapper.AiConsultLogMapper;
import com.hospital.medical.security.LoginUser;
import com.hospital.medical.security.UserContext;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * AI 应用服务：编排引擎选择、科室落地与日志审计。
 *
 * 降级链：远程大模型 → 本地规则引擎。任何一环失败都能出结果，
 * 这是医疗系统"辅助功能不能成为单点故障"的落地方式。
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private final LocalRuleAiEngine local;
    private final RemoteAiEngine remote;
    private final AiProperties props;
    private final HotDataService hotData;
    private final AiConsultLogMapper logMapper;

    public AiService(LocalRuleAiEngine local, RemoteAiEngine remote, AiProperties props,
                     HotDataService hotData, AiConsultLogMapper logMapper) {
        this.local = local;
        this.remote = remote;
        this.props = props;
        this.hotData = hotData;
        this.logMapper = logMapper;
    }

    public TriageResult triage(TriageRequest request) {
        long start = System.currentTimeMillis();
        TriageResult result = null;
        // 1. 远程优先（配置开启时）
        TriageResult remoteResult = remote.triage(request);
        if (remoteResult != null) {
            result = attachDepartment(remoteResult);
            if (result == null) {
                log.info("远程返回的科室「{}」不在本院科室表中，改用本地规则", remoteResult.getDepartmentName());
            }
        }
        // 2. 本地兜底
        if (result == null) {
            result = local.triage(request);
        }
        result.setDisclaimer(props.getDisclaimer());
        long cost = System.currentTimeMillis() - start;
        saveLog("TRIAGE", request.getSymptoms(),
                result.getDepartmentName() + " / " + result.getUrgencyLabel(),
                result.getDepartmentName(), result.getConfidence(), result.getEngine(), cost);
        log.info("智能分诊完成 科室={} 置信度={} 引擎={} 耗时={}ms",
                result.getDepartmentName(), result.getConfidence(), result.getEngine(), cost);
        return result;
    }

    public QaResult qa(QaRequest request) {
        long start = System.currentTimeMillis();
        QaResult result = remote.qa(request);
        if (result == null) {
            result = local.qa(request);
        }
        result.setDisclaimer(props.getDisclaimer());
        long cost = System.currentTimeMillis() - start;
        saveLog("QA", request.getQuestion(), abbreviate(result.getTopic() + "：" + result.getAnswer(), 180),
                result.getTopic(), null, result.getEngine(), cost);
        return result;
    }

    /** 知识库主题列表，前端用作快捷提问 */
    public List<String> knowledgeTopics() {
        List<String> topics = new ArrayList<>();
        for (String q : List.of("发热", "咳嗽", "腹泻", "高血压", "血糖", "儿童发热", "用药", "挂号", "报告", "胸痛")) {
            QaRequest r = new QaRequest();
            r.setQuestion(q);
            QaResult res = local.qa(r);
            if (!"通用建议".equals(res.getTopic()) && !topics.contains(res.getTopic())) {
                topics.add(res.getTopic());
            }
        }
        return topics;
    }

    /** 运行状态：给前端展示当前引擎与可用性 */
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("engine", props.getEngine());
        m.put("localEngine", local.name());
        m.put("remoteEngine", remote.name());
        m.put("remoteEnabled", props.getRemote().isEnabled());
        m.put("remoteModel", props.getRemote().getModel());
        Long total = logMapper.selectCount(null);
        m.put("consultCount", total == null ? 0 : total);
        m.put("disclaimer", props.getDisclaimer());
        return m;
    }

    /** 按远程返回的科室名称落到本院科室，并补齐医生推荐 */
    private TriageResult attachDepartment(TriageResult r) {
        String name = r.getDepartmentName();
        if (name == null || name.isBlank()) {
            return null;
        }
        Department target = hotData.listDepartments().stream()
                .filter(d -> name.contains(d.getDeptName()) || d.getDeptName().contains(name))
                .findFirst()
                .orElse(null);
        if (target == null) {
            return null;
        }
        r.setDepartmentId(target.getId());
        r.setDepartmentName(target.getDeptName());
        r.setDepartmentLocation(target.getLocation());
        if (r.getUrgency() == null) {
            r.setUrgency(3);
            r.setUrgencyLabel("普通门诊");
        }
        List<Doctor> doctors = hotData.listDoctorsByDept(target.getId());
        r.setDoctors(doctors.stream()
                .filter(d -> d.getStatus() == null || d.getStatus() == 1)
                .limit(3)
                .map(d -> new TriageResult.DoctorBrief(d.getId(), d.getName(), d.getTitle(), d.getSpecialty()))
                .toList());
        if (r.getMatchedKeywords() == null) {
            r.setMatchedKeywords(List.of());
        }
        if (r.getRedFlags() == null) {
            r.setRedFlags(List.of());
        }
        return r;
    }

    /** 落审计表：失败只记日志，绝不影响主流程返回 */
    private void saveLog(String type, String question, String summary, String dept,
                         Double confidence, String engine, long costMs) {
        try {
            LoginUser user = UserContext.get();
            AiConsultLog row = new AiConsultLog();
            row.setConsultType(type);
            row.setQuestion(abbreviate(question, 400));
            row.setAnswerSummary(abbreviate(summary, 200));
            row.setDepartmentName(dept);
            row.setConfidence(confidence);
            row.setEngine(engine);
            row.setCostMs(costMs);
            row.setUserId(user == null ? null : user.getUserId());
            row.setUserName(user == null ? null : user.getRealName());
            row.setCreatedTime(LocalDateTime.now());
            logMapper.insert(row);
        } catch (Exception e) {
            log.warn("AI 咨询日志写入失败：{}", e.getMessage());
        }
    }

    private String abbreviate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    /** 供控制器展示最近的咨询记录 */
    public List<AiConsultLog> recentLogs(int limit) {
        return logMapper.selectList(new LambdaQueryWrapper<AiConsultLog>()
                .orderByDesc(AiConsultLog::getId)
                .last("limit " + Math.max(1, Math.min(50, limit))));
    }
}
