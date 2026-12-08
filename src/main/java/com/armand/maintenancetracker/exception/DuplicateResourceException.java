package com.armand.maintenancetracker.exception;

/**
 * Thrown when a resource would violate a uniqueness constraint.
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
