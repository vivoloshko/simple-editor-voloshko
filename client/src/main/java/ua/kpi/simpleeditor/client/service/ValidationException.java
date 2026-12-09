package ua.kpi.simpleeditor.client.service;

/**
 * Помилка перевірки параметрів операції.
 */
public class ValidationException extends RuntimeException {

    public ValidationException(String message) {
        super(message);
    }
}
