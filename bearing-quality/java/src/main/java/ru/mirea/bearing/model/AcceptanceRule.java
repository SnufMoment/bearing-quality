package ru.mirea.bearing.model;

/** Правило принятия решения по доле брака (паттерн «Стратегия»). */
public interface AcceptanceRule {
    /** Коэффициент предельной доли брака относительно нормы. */
    int REWORK_FACTOR = 3;

    LotStatus decide(double rate, double allowedRate);
}
