package ru.mirea.bearing.model;

/** Итоги контроля по типу подшипника за период (алгоритм А6). */
public record TypeQuality(String type, int inspections, int inspected, int defective,
                          double allowedRate) {
    public double rate() {
        return (double) defective / inspected;
    }
}
