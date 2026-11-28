package ru.mirea.bearing.model;

import ru.mirea.bearing.exception.ValidationException;

/**
 * Тип подшипника: обозначение по ГОСТ 3189-89, наименование,
 * наибольший размер партии и допустимая доля брака.
 */
public record BearingType(String code, String name, int maxLot, double allowedRate) {
    public BearingType {
        if (maxLot <= 0) {
            throw new ValidationException("Размер партии должен быть положительным");
        }
        if (allowedRate <= 0 || allowedRate >= 1) {
            throw new ValidationException("Допустимая доля брака должна быть в (0; 1)");
        }
    }
}
