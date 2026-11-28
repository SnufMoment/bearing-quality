package ru.mirea.bearing.exception;

/** Недостаточная мощность участка для размещения партии. */
public class CapacityException extends QualityException {
    private static final long serialVersionUID = 1L;

    public CapacityException(String message) {
        super(message);
    }
}
