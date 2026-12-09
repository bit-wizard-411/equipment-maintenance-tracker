package com.armand.maintenancetracker.exception;

/**
 * Thrown when the local AI copilot cannot serve a request, for example because it is
 * disabled or the local Ollama server is not running.
 */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
