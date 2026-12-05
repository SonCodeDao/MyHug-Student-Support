package edu.myhug.service;

public class AssistantUnavailableException extends RuntimeException {
    private final String code;

    public AssistantUnavailableException(String code) {
        super(code);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
