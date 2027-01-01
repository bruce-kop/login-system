package com.example.loginsystem.api;

public class AppException extends RuntimeException {
    private final ErrorCode errorCode;
    private final Object details;

    public AppException(ErrorCode errorCode) {
        this(errorCode, null);
    }

    public AppException(ErrorCode errorCode, Object details) {
        super(errorCode.message());
        this.errorCode = errorCode;
        this.details = details;
    }

    public ErrorCode errorCode() { return errorCode; }
    public Object details() { return details; }
}
