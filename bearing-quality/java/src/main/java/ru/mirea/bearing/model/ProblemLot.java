package ru.mirea.bearing.model;

/** Строка результата алгоритма А5: проверка с превышением нормы брака. */
public record ProblemLot(long inspectionId, long lotId, String type, double rate, double excess) {
}
