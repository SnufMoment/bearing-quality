package ru.mirea.bearing.model;

/** Решение по выборке: в норме - принять, до трёх норм - доработать, иначе брак. */
public class SampleAcceptanceRule implements AcceptanceRule {
    @Override
    public LotStatus decide(double rate, double allowedRate) {
        if (rate <= allowedRate) {
            return LotStatus.ACCEPTED;
        }
        return rate <= REWORK_FACTOR * allowedRate ? LotStatus.REWORK : LotStatus.REJECTED;
    }
}
