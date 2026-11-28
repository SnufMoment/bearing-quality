package ru.mirea.bearing.model;

/** Решение после сплошной разбраковки: до трёх норм - принять годные, иначе брак. */
public class SortingAcceptanceRule implements AcceptanceRule {
    @Override
    public LotStatus decide(double rate, double allowedRate) {
        return rate <= REWORK_FACTOR * allowedRate ? LotStatus.ACCEPTED : LotStatus.REJECTED;
    }
}
