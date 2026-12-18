package com.hospital.medical.ai;

import com.hospital.medical.cache.HotDataService;
import com.hospital.medical.entity.Department;
import com.hospital.medical.entity.Doctor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 本地规则分诊引擎。
 *
 * 为什么需要它：教学与演示环境下未必有可用的大模型额度，
 * 而分诊/问答又是必须可用的功能，所以用可解释的规则兜底——
 * 每个结论都能说清「命中哪些关键词、为什么推荐这个科室」，
 * 这一点在医疗场景比黑箱模型更重要。
 *
 * 算法：关键词加权打分 → 年龄修正 → 红旗症状提级 → 归一化置信度。
 */
@Component
public class LocalRuleAiEngine implements AiEngine {

    /** 症状关键词及权重，权重越高对科室的指向性越强 */
    private record Keyword(String word, int weight) {
    }

    /** 红旗症状：命中任意一条，直接建议急诊 */
    private static final List<String> RED_FLAGS = List.of(
            "胸痛", "呼吸困难", "意识不清", "昏迷", "抽搐", "大出血", "休克",
            "剧烈腹痛", "高热不退", "中毒", "车祸", "溺水", "昏厥", "咯血");

    private static final Map<String, List<Keyword>> DEPT_RULES = new LinkedHashMap<>();
    /** 与科室名称无关的通用症状词，用于最后兜底 */
    private static final List<Keyword> COMMON = List.of(
            new Keyword("不适", 1), new Keyword("疼痛", 1), new Keyword("乏力", 1));

    static {
        DEPT_RULES.put("内科", List.of(
                new Keyword("发热", 2), new Keyword("发烧", 2), new Keyword("咳嗽", 2),
                new Keyword("咳痰", 2), new Keyword("胸闷", 2), new Keyword("心悸", 2),
                new Keyword("头晕", 2), new Keyword("头痛", 2), new Keyword("乏力", 1),
                new Keyword("高血压", 3), new Keyword("糖尿病", 3), new Keyword("血糖", 2),
                new Keyword("胃痛", 2), new Keyword("腹痛", 1), new Keyword("腹泻", 2),
                new Keyword("恶心", 1), new Keyword("呕吐", 1), new Keyword("失眠", 2),
                new Keyword("贫血", 2), new Keyword("甲状腺", 2), new Keyword("水肿", 2),
                new Keyword("气短", 2), new Keyword("反酸", 2)));
        DEPT_RULES.put("外科", List.of(
                new Keyword("外伤", 3), new Keyword("伤口", 3), new Keyword("骨折", 3),
                new Keyword("扭伤", 3), new Keyword("肿块", 2), new Keyword("包块", 2),
                new Keyword("疝气", 3), new Keyword("腰腿痛", 2), new Keyword("关节痛", 2),
                new Keyword("烧伤", 3), new Keyword("烫伤", 3), new Keyword("痔疮", 3),
                new Keyword("结石", 2), new Keyword("胆囊", 2), new Keyword("换药", 2),
                new Keyword("拆线", 3)));
        DEPT_RULES.put("儿科", List.of(
                new Keyword("儿童", 3), new Keyword("小儿", 3), new Keyword("宝宝", 3),
                new Keyword("孩子", 3), new Keyword("婴儿", 3), new Keyword("幼儿", 3),
                new Keyword("疫苗", 2), new Keyword("生长发育", 2), new Keyword("夜啼", 2)));
        DEPT_RULES.put("急诊", List.of(
                new Keyword("胸痛", 3), new Keyword("呼吸困难", 3), new Keyword("意识不清", 3),
                new Keyword("昏迷", 3), new Keyword("抽搐", 3), new Keyword("大出血", 3),
                new Keyword("休克", 3), new Keyword("高热不退", 3), new Keyword("剧烈腹痛", 3),
                new Keyword("外伤出血", 3)));
        DEPT_RULES.put("妇产", List.of(
                new Keyword("月经", 3), new Keyword("孕", 3), new Keyword("产检", 3),
                new Keyword("白带", 2), new Keyword("腹痛", 1)));
        DEPT_RULES.put("皮肤", List.of(
                new Keyword("皮疹", 3), new Keyword("瘙痒", 3), new Keyword("湿疹", 3),
                new Keyword("痤疮", 2), new Keyword("脱发", 2)));
        DEPT_RULES.put("眼科", List.of(
                new Keyword("视力", 3), new Keyword("眼痛", 3), new Keyword("红眼", 2),
                new Keyword("流泪", 2)));
        DEPT_RULES.put("耳鼻喉", List.of(
                new Keyword("耳痛", 3), new Keyword("耳鸣", 3), new Keyword("鼻塞", 3),
                new Keyword("咽痛", 3), new Keyword("扁桃体", 2)));
    }

    /** 健康问答知识库：关键词命中数最多者胜出 */
    private record Topic(String name, List<String> keywords, String answer, List<String> related) {
    }

    private static final List<Topic> TOPICS = List.of(
            new Topic("发热处理",
                    List.of("发热", "发烧", "体温", "退烧"),
                    "成人腋温 37.3—38℃ 为低热，先物理降温、多饮温水，每 4 小时复测一次体温；"
                            + "超过 38.5℃ 可遵医嘱使用对乙酰氨基酚或布洛芬，两次用药间隔至少 4—6 小时。"
                            + "持续发热超过 3 天、伴寒战或意识改变，请到内科门诊查血常规与炎症指标。",
                    List.of("儿童发热怎么处理", "退烧药能一起吃吗", "发热需要查什么")),
            new Topic("感冒与流感",
                    List.of("感冒", "流感", "鼻塞", "流鼻涕", "打喷嚏", "咽痛"),
                    "普通感冒多为病毒感染，以休息、补水、对症处理为主，一般 5—7 天自愈；"
                            + "流感起病更急，常伴高热、全身酸痛，发病 48 小时内抗病毒治疗效果最好。"
                            + "出现气促、持续高热或基础病加重，应及时就诊而不是继续自行观察。",
                    List.of("感冒要吃抗生素吗", "流感疫苗什么时候打", "咳嗽一直不好怎么办")),
            new Topic("咳嗽与咳痰",
                    List.of("咳嗽", "咳痰", "干咳"),
                    "咳嗽是气道的保护性反射。少于 3 周的为急性咳嗽，多与上呼吸道感染相关；"
                            + "超过 8 周属慢性咳嗽，需排查咳嗽变异性哮喘、鼻后滴漏与胃食管反流。"
                            + "痰中带血、伴消瘦或呼吸困难时，请尽快到内科或呼吸专科就诊。",
                    List.of("咳嗽有黄痰说明什么", "夜间咳嗽加重怎么办", "咳嗽要做胸片吗")),
            new Topic("腹泻与呕吐",
                    List.of("腹泻", "拉肚子", "呕吐", "恶心"),
                    "腹泻首先要防脱水，可少量多次口服补液盐，饮食以清淡易消化为主。"
                            + "出现血便、持续高热、明显口干尿少或精神萎靡，属于需要及时就医的信号。"
                            + "不建议自行长期使用止泻药掩盖症状。",
                    List.of("腹泻能吃蒙脱石散吗", "呕吐后多久能进食", "腹泻需要化验大便吗")),
            new Topic("高血压管理",
                    List.of("高血压", "血压", "降压"),
                    "家庭自测血压建议固定在早晨服药前与晚间睡前，连续记录 7 天取平均值。"
                            + "一般控制目标为 140/90 mmHg 以下，合并糖尿病或肾病者更严格。"
                            + "降压药需长期规律服用，不可血压正常就自行停药，调整方案请到内科门诊。",
                    List.of("血压忽高忽低怎么办", "降压药什么时候吃", "高血压能运动吗")),
            new Topic("血糖与糖尿病",
                    List.of("糖尿病", "血糖", "胰岛素", "糖化"),
                    "空腹血糖 ≥7.0 mmol/L 或餐后 2 小时 ≥11.1 mmol/L，需复查确认是否为糖尿病。"
                            + "已确诊者建议每 3 个月查一次糖化血红蛋白，并每年筛查眼底、尿微量白蛋白与足部感觉。"
                            + "出现心慌、出汗、手抖等低血糖表现，先立即补充 15 g 碳水再复测。",
                    List.of("空腹血糖多少算高", "糖尿病能吃什么水果", "胰岛素会不会成瘾")),
            new Topic("儿童发热",
                    List.of("儿童发热", "小孩发烧", "宝宝发烧", "孩子发烧"),
                    "儿童发热以测量腋温为准，38.5℃ 以下精神好可先物理降温并观察。"
                            + "3 个月以下婴儿出现任何发热都应立即就医；出现抽搐、皮疹、拒食、嗜睡同样需要急诊。"
                            + "退热药按体重计算剂量，儿童禁用阿司匹林。",
                    List.of("孩子反复发烧怎么办", "退热贴有用吗", "疫苗后发烧正常吗")),
            new Topic("用药常识",
                    List.of("抗生素", "消炎药", "吃药", "用药", "副作用"),
                    "抗生素针对细菌感染，对普通感冒等病毒感染无效，滥用会增加耐药风险。"
                            + "服药前请核对说明书中的禁忌与相互作用，多种复方感冒药同服容易造成对乙酰氨基酚过量。"
                            + "长期用药或多种药物联用，建议先咨询医师或药师。",
                    List.of("抗生素要吃满疗程吗", "饭前还是饭后吃药", "漏服药物怎么补")),
            new Topic("就诊与挂号",
                    List.of("挂号", "预约", "就诊流程", "医保", "报销"),
                    "本院支持在线选科室、选医生、选时段完成预约挂号，凭就诊卡或身份证到科室候诊区报到。"
                            + "初诊建议提前 15 分钟到院，携带既往检查报告与用药清单；"
                            + "复诊可直接在「我的挂号」中查看记录并按同一科室预约。",
                    List.of("怎么取消预约", "挂号后能改时间吗", "初诊要带什么材料")),
            new Topic("检查报告解读",
                    List.of("化验单", "报告", "血常规", "CT", "彩超"),
                    "报告中的参考区间是针对健康人群的统计范围，轻微超出并不等于患病，需要结合症状与其他检查综合判断。"
                            + "血常规里白细胞与中性粒细胞升高多提示细菌感染，CRP 升高反映炎症活动度。"
                            + "请把报告交给开单医师解读，不要仅凭数值自行用药。",
                    List.of("白细胞高说明什么", "CT 和彩超怎么选", "报告多久能出")),
            new Topic("胸痛与胸闷",
                    List.of("胸痛", "胸闷", "心慌"),
                    "突发压榨性胸痛、向左肩或下颌放射、伴大汗或呼吸困难，可能是急性冠脉综合征，"
                            + "请立即拨打 120 或前往急诊科，不要自行驾车。"
                            + "若为针刺样、随呼吸或按压加重的短暂疼痛，多与胸壁或情绪相关，可到内科门诊进一步评估。",
                    List.of("胸痛要挂哪个科", "心慌需要做心电图吗", "胸闷和胃病有关吗")));

    private final HotDataService hotData;

    public LocalRuleAiEngine(HotDataService hotData) {
        this.hotData = hotData;
    }

    @Override
    public String name() {
        return "LOCAL_RULE";
    }

    @Override
    public boolean remote() {
        return false;
    }

    @Override
    public TriageResult triage(TriageRequest request) {
        String text = request.getSymptoms() == null ? "" : request.getSymptoms().toLowerCase(Locale.ROOT);
        List<Department> departments = hotData.listDepartments();
        List<String> redFlags = RED_FLAGS.stream().filter(text::contains).toList();

        // 1. 各科室加权打分
        Map<Department, Integer> scoreMap = new LinkedHashMap<>();
        Map<Department, Set<String>> keywordMap = new LinkedHashMap<>();
        for (Department d : departments) {
            List<Keyword> rules = rulesFor(d.getDeptName());
            int score = 0;
            Set<String> hit = new LinkedHashSet<>();
            for (Keyword k : rules) {
                if (text.contains(k.word())) {
                    score += k.weight();
                    hit.add(k.word());
                }
            }
            // 2. 年龄修正：儿童症状向儿科倾斜，老年症状向外科普外倾斜
            Integer age = request.getAge();
            if (age != null) {
                if (age <= 14 && d.getDeptName().contains("儿科")) {
                    score += 3;
                    hit.add("年龄≤14岁");
                }
                if (age >= 65 && (d.getDeptName().contains("内科") || d.getDeptName().contains("外科"))) {
                    score += 1;
                }
            }
            scoreMap.put(d, score);
            keywordMap.put(d, hit);
        }

        Department best = null;
        int topScore = 0;
        for (Map.Entry<Department, Integer> e : scoreMap.entrySet()) {
            if (e.getValue() > topScore) {
                topScore = e.getValue();
                best = e.getKey();
            }
        }

        TriageResult result = new TriageResult();
        result.setEngine(name());
        result.setRedFlags(redFlags);
        result.setDisclaimer("");

        if (best == null) {
            result.setConfidence(0.0);
            result.setUrgency(3);
            result.setUrgencyLabel("普通门诊");
            result.setMatchedKeywords(List.of());
            result.setAdvice("暂未匹配到科室，请补充主要症状、持续时间与年龄后再试，或直接到导诊台咨询。");
            result.setDoctors(List.of());
            return result;
        }

        result.setDepartmentId(best.getId());
        result.setDepartmentName(best.getDeptName());
        result.setDepartmentLocation(best.getLocation());
        result.setMatchedKeywords(new ArrayList<>(keywordMap.get(best)));
        result.setConfidence(confidence(topScore, redFlags.size()));

        // 3. 分级：红旗症状直接急诊，否则按得分给出紧迫度
        if (!redFlags.isEmpty()) {
            result.setUrgency(1);
            result.setUrgencyLabel("立即急诊");
            result.setAdvice("描述中包含危险信号（" + String.join("、", redFlags)
                    + "），请立即前往急诊科或拨打 120，不要等待门诊号源。");
        } else if (topScore >= 6) {
            result.setUrgency(2);
            result.setUrgencyLabel("尽快就诊");
            result.setAdvice("建议 24 小时内到" + best.getDeptName() + "门诊就诊，就诊前记录体温、症状变化与用药情况。");
        } else {
            result.setUrgency(3);
            result.setUrgencyLabel("普通门诊");
            result.setAdvice("建议预约" + best.getDeptName() + "门诊，携带既往检查报告；症状加重时随时改为急诊。");
        }

        result.setDoctors(hotData.listDoctorsByDept(best.getId()).stream()
                .filter(d -> d.getStatus() == null || d.getStatus() == 1)
                .limit(3)
                .map(this::brief)
                .toList());
        return result;
    }

    @Override
    public QaResult qa(QaRequest request) {
        String q = request.getQuestion() == null ? "" : request.getQuestion().toLowerCase(Locale.ROOT);
        Topic best = null;
        int bestHits = 0;
        for (Topic t : TOPICS) {
            int hits = (int) t.keywords().stream().filter(q::contains).count();
            if (hits > bestHits) {
                bestHits = hits;
                best = t;
            }
        }
        QaResult r = new QaResult();
        r.setEngine(name());
        r.setDisclaimer("");
        if (best == null) {
            r.setTopic("通用建议");
            r.setAnswer("暂时没有匹配到知识库条目。建议按「主要症状 + 持续时间 + 伴随表现 + 年龄」"
                    + "补充描述，我可以帮你判断该挂哪个科室；症状明显或持续加重时，请直接到内科门诊或急诊就诊。");
            r.setRelatedQuestions(List.of("发热三天不退怎么办", "胸痛要挂哪个科", "怎么在线挂号"));
            return r;
        }
        r.setTopic(best.name());
        r.setAnswer(best.answer());
        r.setRelatedQuestions(best.related());
        return r;
    }

    /** 按科室名称匹配规则集；名称含多个关键字时取最长的那个，避免「急诊科」误用通用规则 */
    private List<Keyword> rulesFor(String deptName) {
        if (deptName == null) {
            return COMMON;
        }
        String matched = DEPT_RULES.keySet().stream()
                .filter(deptName::contains)
                .max(Comparator.comparingInt(String::length))
                .orElse(null);
        return matched == null ? COMMON : DEPT_RULES.get(matched);
    }

    /** 置信度：得分越高越接近 1，红旗症状额外加权，上限 0.95 */
    private double confidence(int score, int redFlagCount) {
        double base = score / (score + 2.0);
        double bonus = Math.min(0.15, redFlagCount * 0.05);
        return Math.round(Math.min(0.95, base + bonus) * 100) / 100.0;
    }

    private TriageResult.DoctorBrief brief(Doctor d) {
        return new TriageResult.DoctorBrief(d.getId(), d.getName(), d.getTitle(), d.getSpecialty());
    }
}
