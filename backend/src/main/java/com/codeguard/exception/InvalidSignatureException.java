package com.codeguard.exception;

/**
 * Thrown when an incoming webhook fails HMAC-SHA256 signature verification.
 */
public class InvalidSignatureException extends RuntimeException {

    public InvalidSignatureException(String message) {
        super(message);
    }
}
