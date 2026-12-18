package com.hospital.medical.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 文件上传参数，对应 application.yml 的 medical.upload 节点。
 */
@Component
@ConfigurationProperties(prefix = "medical.upload")
public class UploadProperties {

    /** 存储根目录，不存在时启动自动创建 */
    private String dir = "D:/medical-uploads";
    /** 单文件大小上限（字节），默认 5 MB */
    private long maxSize = 5 * 1024 * 1024;
    /** 允许的扩展名，逗号分隔 */
    private String allowedExt = "jpg,jpeg,png,bmp,webp";
    /** 对外访问前缀，与静态资源映射保持一致 */
    private String urlPrefix = "/files";

    public List<String> extList() {
        return Arrays.stream(allowedExt.split(","))
                .map(String::trim)
                .map(String::toLowerCase)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public String getDir() {
        return dir;
    }

    public void setDir(String dir) {
        this.dir = dir;
    }

    public long getMaxSize() {
        return maxSize;
    }

    public void setMaxSize(long maxSize) {
        this.maxSize = maxSize;
    }

    public String getAllowedExt() {
        return allowedExt;
    }

    public void setAllowedExt(String allowedExt) {
        this.allowedExt = allowedExt;
    }

    public String getUrlPrefix() {
        return urlPrefix;
    }

    public void setUrlPrefix(String urlPrefix) {
        this.urlPrefix = urlPrefix;
    }
}
