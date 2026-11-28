package ru.mirea.bearing.model;

/** Строка диаграммы Парето по видам дефектов (алгоритм А6). */
public record ParetoRow(String defect, String name, int count, double share,
                        double cumulative, char paretoClass) {
}
