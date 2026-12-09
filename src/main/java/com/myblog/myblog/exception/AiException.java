package com.myblog.myblog.exception;

/** AI 能力的诚实失败：带业务码，交给 ApiExceptionAdvice 装进 Result。 */
public class AiException extends RuntimeException {
    private final int code;

    public AiException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() { return code; }
}
