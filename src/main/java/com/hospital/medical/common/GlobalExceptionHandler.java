package com.hospital.medical.common;

import com.hospital.medical.exception.BizException;
import com.hospital.medical.exception.RateLimitException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * 全局异常处理：把参数校验失败与数据库约束冲突转成可读的提示。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 实体校验失败，返回 400 与具体字段提示 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        return Result.fail(400, msg);
    }

    /** 唯一键冲突，例如病历号、身份证号重复 */
    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Result<Void> handleDuplicate(DuplicateKeyException e) {
        return Result.fail(409, "数据已存在：业务编号或身份证号不能重复");
    }

    /**
     * 限流：返回 429，并带 Retry-After 头告诉调用方多久后可以重试，
     * 这是限流与普通业务失败的区别——它是可恢复的瞬时状态。
     */
    @ExceptionHandler(RateLimitException.class)
    public ResponseEntity<Result<Void>> handleRateLimit(RateLimitException e) {
        long retrySeconds = Math.max(1, (e.getRetryAfterMillis() + 999) / 1000);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", String.valueOf(retrySeconds))
                .header("X-RateLimit-Limit", String.valueOf(e.getCapacity()))
                .header("X-RateLimit-Window", String.valueOf(e.getWindowSeconds()))
                .body(Result.fail(429, e.getMessage() + "（" + retrySeconds + " 秒后可重试）"));
    }

    /** 业务异常：重复挂号、号源已满、库存不足、熔断降级等 */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> handleBiz(BizException e) {
        return ResponseEntity.status(e.getCode()).body(Result.fail(e.getCode(), e.getMessage()));
    }

    /** 外键约束冲突，例如删除仍有挂号记录的医生 */
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Result<Void> handleIntegrity(org.springframework.dao.DataIntegrityViolationException e) {
        return Result.fail(409, "数据存在关联记录，无法完成当前操作");
    }
}
