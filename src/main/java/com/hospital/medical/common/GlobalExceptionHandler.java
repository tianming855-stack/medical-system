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

    /**
     * 实验八补充：请求参数类异常的兜底。
     *
     * <p>集成测试发现的问题：缺参数、路径参数类型错误、请求体不是合法 JSON 时，
     * 原先由 Spring 默认错误页返回 {timestamp,status,error,path}，
     * 结构与业务响应的 code/message/data 不一致，前端统一解析会拿到 undefined。
     * 这里统一转成 400 + 标准结构。</p>
     */
    @ExceptionHandler({
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class,
            jakarta.validation.ConstraintViolationException.class
    })
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleBadRequest(Exception e) {
        String detail = e.getMessage() == null ? "" : e.getMessage();
        if (e instanceof org.springframework.web.bind.MissingServletRequestParameterException missing) {
            detail = "缺少必填参数 " + missing.getParameterName();
        } else if (e instanceof org.springframework.web.method.annotation.MethodArgumentTypeMismatchException mismatch) {
            detail = "参数 " + mismatch.getName() + " 类型不正确";
        } else if (e instanceof org.springframework.http.converter.HttpMessageNotReadableException) {
            detail = "请求体格式不正确，应为合法 JSON";
        }
        return Result.fail(400, "请求参数不合法：" + detail);
    }

    /** 日期格式错误：例如 workDate=2026-13-45，转成 400 而不是 500 */
    @ExceptionHandler(java.time.format.DateTimeParseException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleDate(java.time.format.DateTimeParseException e) {
        return Result.fail(400, "日期格式不正确，应为 yyyy-MM-dd：" + e.getParsedString());
    }
}
