package ru.mirea.bearing.exception;

/** Некорректные входные данные: количество, вид дефекта, объём выборки. */
public class ValidationException extends QualityException {
    private static final long serialVersionUID = 1L;

    public ValidationException(String message) {
        super(message);
    }
}
