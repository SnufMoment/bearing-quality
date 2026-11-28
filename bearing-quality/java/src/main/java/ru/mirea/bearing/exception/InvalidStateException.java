package ru.mirea.bearing.exception;

/** Недопустимый переход статуса партии или заказа. */
public class InvalidStateException extends QualityException {
    private static final long serialVersionUID = 1L;

    public InvalidStateException(String message) {
        super(message);
    }
}
