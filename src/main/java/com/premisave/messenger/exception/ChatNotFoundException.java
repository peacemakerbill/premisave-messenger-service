package com.premisave.messenger.exception;

public class ChatNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ChatNotFoundException(String message) {
        super(message);
    }
}