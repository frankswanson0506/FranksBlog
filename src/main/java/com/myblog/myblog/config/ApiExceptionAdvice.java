package com.myblog.myblog.config;

import com.myblog.myblog.exception.AiException;
import com.myblog.myblog.model.Result;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class ApiExceptionAdvice {
    @ExceptionHandler(NoSuchElementException.class)
    public Result<Void> notFound(NoSuchElementException ex) {
        String msg = ex.getMessage() == null ? "not found" : ex.getMessage();
        return Result.fail(404, msg);
    }

    @ExceptionHandler(AiException.class)
    public Result<Void> aiFailure(AiException ex) {
        String msg = ex.getMessage() == null ? "AI request failed" : ex.getMessage();
        return Result.fail(ex.getCode(), msg);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Result<Void> badRequest(IllegalArgumentException ex) {
        String msg = ex.getMessage() == null ? "invalid request" : ex.getMessage();
        return Result.fail(400, msg);
    }
}