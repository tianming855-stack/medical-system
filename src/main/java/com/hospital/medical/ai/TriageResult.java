package com.hospital.medical.ai;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 智能分诊结果。
 * confidence 是规则引擎给出的置信度（0—1），不是医学概率；
 * urgency 取 1 立即急诊 / 2 尽快就诊 / 3 普通门诊，用于前端给出不同颜色提示。
 */
@Getter
@Setter
public class TriageResult {

    private Long departmentId;
    private String departmentName;
    private String departmentLocation;
    /** 置信度 0—1，保留两位小数 */
    private Double confidence;
    /** 1 立即急诊 / 2 尽快就诊 / 3 普通门诊 */
    private Integer urgency;
    private String urgencyLabel;
    /** 命中的症状关键词，便于用户理解推荐依据 */
    private List<String> matchedKeywords;
    /** 推荐的医生（取该科室前三位） */
    private List<DoctorBrief> doctors;
    private String advice;
    /** 危险信号提示，无则为空数组 */
    private List<String> redFlags;
    private String engine;
    private String disclaimer;

    /** 推荐医生摘要 */
    @Getter
    @Setter
    public static class DoctorBrief {
        private Long id;
        private String name;
        private String title;
        private String specialty;

        public DoctorBrief() {
        }

        public DoctorBrief(Long id, String name, String title, String specialty) {
            this.id = id;
            this.name = name;
            this.title = title;
            this.specialty = specialty;
        }
    }
}
