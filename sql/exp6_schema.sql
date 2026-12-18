-- ============================================================
-- 实验六：医疗文件表 与 AI 咨询日志表
-- 说明：图片二进制不落库，只存相对路径与元信息，
--       便于备份、迁移到对象存储与按业务类型检索。
-- ============================================================
USE medical_system;

CREATE TABLE IF NOT EXISTS medical_file (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  file_no       VARCHAR(32)  NOT NULL COMMENT '文件业务编号',
  original_name VARCHAR(255) NOT NULL COMMENT '原始文件名（仅展示）',
  stored_name   VARCHAR(80)  NOT NULL COMMENT '落盘文件名 UUID.ext',
  file_path     VARCHAR(255) NOT NULL COMMENT '相对路径 yyyy/MM/dd/xxx.ext',
  file_url      VARCHAR(255) NOT NULL COMMENT '对外访问地址 /files/...',
  biz_type      VARCHAR(20)  NOT NULL COMMENT 'IMAGING 影像 / PRESCRIPTION 处方',
  biz_id        BIGINT       DEFAULT NULL COMMENT '关联业务主键',
  content_type  VARCHAR(80)  DEFAULT NULL COMMENT 'MIME 类型',
  file_size     BIGINT       DEFAULT NULL COMMENT '字节数',
  sha256        CHAR(64)     DEFAULT NULL COMMENT '内容摘要，用于去重与校验',
  uploader_id   BIGINT       DEFAULT NULL COMMENT '上传人 sys_user.id',
  uploader_name VARCHAR(30)  DEFAULT NULL COMMENT '上传人姓名',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1 有效 0 删除',
  created_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_file_no (file_no),
  KEY idx_biz (biz_type, biz_id),
  KEY idx_uploader (uploader_id),
  KEY idx_created (created_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='医疗影像与处方图片元信息';

CREATE TABLE IF NOT EXISTS ai_consult_log (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  consult_type    VARCHAR(16)  NOT NULL COMMENT 'TRIAGE 分诊 / QA 问答',
  question        VARCHAR(400) NOT NULL COMMENT '用户输入摘要',
  answer_summary  VARCHAR(220) DEFAULT NULL COMMENT '结论摘要',
  department_name VARCHAR(50)  DEFAULT NULL COMMENT '推荐科室/命中主题',
  confidence      DECIMAL(4,2) DEFAULT NULL COMMENT '置信度 0—1',
  engine          VARCHAR(20)  DEFAULT NULL COMMENT 'LOCAL_RULE / REMOTE_LLM',
  cost_ms         BIGINT       DEFAULT NULL COMMENT '耗时毫秒',
  user_id         BIGINT       DEFAULT NULL COMMENT '提问人',
  user_name       VARCHAR(30)  DEFAULT NULL,
  created_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_type_time (consult_type, created_time),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 咨询审计日志';
