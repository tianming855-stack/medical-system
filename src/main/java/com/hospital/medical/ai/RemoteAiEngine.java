package com.hospital.medical.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 远程大模型引擎：走 OpenAI 兼容的 /chat/completions 协议，
 * 只要服务方提供同构接口（国产模型大多兼容）改 base-url 即可切换。
 *
 * 设计要点：
 * 1. 任何异常都不上抛，返回 null 交给上层降级，AI 不可用不能拖垮挂号主流程；
 * 2. 用 JSON 约束输出，解析失败即视为失败，不猜模型文字；
 * 3. 超时靠 JdkClientHttpRequestFactory 设定，避免分诊页卡住。
 */
@Component
public class RemoteAiEngine implements AiEngine {

    private static final Logger log = LoggerFactory.getLogger(RemoteAiEngine.class);

    private final AiProperties props;
    private final ObjectMapper mapper;
    private final RestClient client;

    public RemoteAiEngine(AiProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        AiProperties.Remote r = props.getRemote();
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.max(1, r.getTimeoutSeconds())))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(Math.max(1, r.getTimeoutSeconds())));
        this.client = RestClient.builder()
                .baseUrl(r.getBaseUrl())
                .requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + r.getApiKey())
                .build();
    }

    @Override
    public String name() {
        return "REMOTE_LLM";
    }

    @Override
    public boolean remote() {
        return true;
    }

    @Override
    public TriageResult triage(TriageRequest request) {
        if (!available()) {
            return null;
        }
        String prompt = "你是医院导诊助手。根据症状判断最合适的科室，只输出 JSON，不要解释。"
                + "字段：department（科室名称）、urgency（1立即急诊/2尽快就诊/3普通门诊）、"
                + "confidence（0到1）、advice（60字内就诊建议）。\n症状：" + request.getSymptoms()
                + "；年龄：" + (request.getAge() == null ? "未知" : request.getAge())
                + "；性别：" + (request.getGender() == null ? "未知" : request.getGender())
                + "；病程：" + (request.getDurationDays() == null ? "未知" : request.getDurationDays() + "天");
        try {
            JsonNode node = call(prompt);
            TriageResult r = new TriageResult();
            r.setDepartmentName(node.path("department").asText(""));
            int urgency = node.path("urgency").asInt(3);
            r.setUrgency(Math.min(3, Math.max(1, urgency)));
            r.setUrgencyLabel(switch (r.getUrgency()) {
                case 1 -> "立即急诊";
                case 2 -> "尽快就诊";
                default -> "普通门诊";
            });
            r.setConfidence(Math.round(Math.min(1.0, Math.max(0.0, node.path("confidence").asDouble(0.6))) * 100) / 100.0);
            r.setAdvice(node.path("advice").asText("建议到门诊进一步评估。"));
            r.setMatchedKeywords(List.of());
            r.setRedFlags(List.of());
            r.setDoctors(new ArrayList<>());
            r.setEngine(name());
            r.setDisclaimer("");
            if (r.getDepartmentName().isBlank()) {
                return null;
            }
            return r;
        } catch (Exception e) {
            log.warn("远程分诊失败，降级本地规则：{}", e.getMessage());
            return null;
        }
    }

    @Override
    public QaResult qa(QaRequest request) {
        if (!available()) {
            return null;
        }
        String prompt = "你是社区健康科普助手，回答要简明、可执行，并提示何时必须就医。"
                + "只输出 JSON，字段：answer（300字内）、topic（主题）、related（3个追问字符串数组）。\n问题："
                + request.getQuestion();
        try {
            JsonNode node = call(prompt);
            QaResult r = new QaResult();
            r.setAnswer(node.path("answer").asText(""));
            r.setTopic(node.path("topic").asText("AI问答"));
            List<String> related = new ArrayList<>();
            node.path("related").forEach(n -> related.add(n.asText()));
            r.setRelatedQuestions(related);
            r.setEngine(name());
            r.setDisclaimer("");
            if (r.getAnswer().isBlank()) {
                return null;
            }
            return r;
        } catch (Exception e) {
            log.warn("远程问答失败，降级本地知识库：{}", e.getMessage());
            return null;
        }
    }

    private boolean available() {
        return props.getRemote().isEnabled()
                && !props.getRemote().getApiKey().isBlank()
                && ("hybrid".equalsIgnoreCase(props.getEngine()) || "remote".equalsIgnoreCase(props.getEngine()));
    }

    /** 调用 chat/completions 并取出正文，去掉可能出现的 ```json 包裹 */
    private JsonNode call(String prompt) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", props.getRemote().getModel());
        body.put("temperature", 0.2);
        body.put("messages", List.of(
                Map.of("role", "system", "content", "你是严谨的医疗辅助助手，输出必须是合法 JSON。"),
                Map.of("role", "user", "content", prompt)));
        String raw = client.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        JsonNode root = mapper.readTree(raw == null ? "{}" : raw);
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        content = content.replace("```json", "").replace("```", "").trim();
        return mapper.readTree(content);
    }
}
