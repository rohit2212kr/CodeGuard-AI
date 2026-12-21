package com.codeguard.exception;

/**
 * Thrown when attempting to register a resource that already exists.
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
