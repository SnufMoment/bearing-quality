package ru.mirea.bearing.exception;

/** Базовое исключение нарушения бизнес-правил учёта и контроля качества. */
public class QualityException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public QualityException(String message) {
        super(message);
    }
}
