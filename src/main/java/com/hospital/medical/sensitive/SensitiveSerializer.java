package com.hospital.medical.sensitive;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.ContextualSerializer;
import com.hospital.medical.security.Role;
import com.hospital.medical.security.UserContext;
import java.io.IOException;

/**
 * 脱敏序列化器。
 * 通过 ContextualSerializer 在序列化时读取字段上的 @Sensitive 类型，
 * 再根据当前请求角色决定输出明文还是打码值：
 * 管理员 → 原文（办理业务需要核对身份）；患者、医生 → 脱敏值。
 */
public class SensitiveSerializer extends JsonSerializer<String> implements ContextualSerializer {

    private final SensitiveType type;

    public SensitiveSerializer() {
        this.type = null;
    }

    public SensitiveSerializer(SensitiveType type) {
        this.type = type;
    }

    @Override
    public void serialize(String value, JsonGenerator gen, SerializerProvider serializers)
            throws IOException {
        if (value == null) {
            gen.writeNull();
            return;
        }
        if (type == null || UserContext.role() == Role.ADMIN) {
            gen.writeString(value);
            return;
        }
        gen.writeString(DesensitizeUtil.mask(type, value));
    }

    @Override
    public JsonSerializer<?> createContextual(SerializerProvider prov, BeanProperty property)
            throws JsonMappingException {
        Sensitive annotation = property == null ? null : property.getAnnotation(Sensitive.class);
        if (annotation == null) {
            return this;
        }
        return new SensitiveSerializer(annotation.value());
    }
}
