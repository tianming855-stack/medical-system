package com.hospital.medical.controller;

import com.hospital.medical.ai.AiService;
import com.hospital.medical.ai.QaRequest;
import com.hospital.medical.ai.QaResult;
import com.hospital.medical.ai.TriageRequest;
import com.hospital.medical.ai.TriageResult;
import com.hospital.medical.common.Result;
import com.hospital.medical.entity.AiConsultLog;
import com.hospital.medical.security.RequireRole;
import com.hospital.medical.security.Role;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 拓展功能接口：智能分诊、健康问答。
 * 全部要求登录，避免被外部当作免费问答接口刷量。
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    @PostMapping("/triage")
    public Result<TriageResult> triage(@Valid @RequestBody TriageRequest request) {
        return Result.ok(aiService.triage(request));
    }

    @PostMapping("/qa")
    public Result<QaResult> qa(@Valid @RequestBody QaRequest request) {
        return Result.ok(aiService.qa(request));
    }

    @GetMapping("/topics")
    public Result<List<String>> topics() {
        return Result.ok(aiService.knowledgeTopics());
    }

    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        return Result.ok(aiService.status());
    }

    /** 咨询记录仅管理员可查，用于审计与效果复盘 */
    @GetMapping("/logs")
    @RequireRole(Role.ADMIN)
    public Result<List<AiConsultLog>> logs(@RequestParam(defaultValue = "20") int limit) {
        return Result.ok(aiService.recentLogs(limit));
    }
}
