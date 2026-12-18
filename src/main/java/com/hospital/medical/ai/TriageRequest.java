package com.hospital.medical.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 智能分诊请求：症状描述必填，年龄、性别、病程为可选补充。
 */
public class TriageRequest {

    @NotBlank(message = "症状描述不能为空")
    @Size(max = 500, message = "症状描述不能超过 500 字")
    private String symptoms;

    @Min(value = 0, message = "年龄不能为负数")
    @Max(value = 130, message = "年龄超出合理范围")
    private Integer age;

    /** M 男 / F 女，可为空 */
    private String gender;

    /** 病程天数，可为空 */
    @Min(value = 0, message = "病程天数不能为负")
    @Max(value = 3650, message = "病程天数超出合理范围")
    private Integer durationDays;

    public String getSymptoms() {
        return symptoms;
    }

    public void setSymptoms(String symptoms) {
        this.symptoms = symptoms;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public Integer getDurationDays() {
        return durationDays;
    }

    public void setDurationDays(Integer durationDays) {
        this.durationDays = durationDays;
    }
}
