package ru.mirea.bearing.model;

import java.util.EnumSet;
import java.util.Set;

/** Статус производственной партии; конечный автомат допустимых переходов. */
public enum LotStatus {
    PLANNED, PRODUCED, ACCEPTED, REWORK, REJECTED, SHIPPED;

    /** Статусы, в которые разрешён переход из текущего. */
    public Set<LotStatus> allowedNext() {
        return switch (this) {
            case PLANNED -> EnumSet.of(PRODUCED);
            case PRODUCED -> EnumSet.of(ACCEPTED, REWORK, REJECTED);
            case REWORK -> EnumSet.of(ACCEPTED, REJECTED);
            case ACCEPTED -> EnumSet.of(SHIPPED);
            case REJECTED, SHIPPED -> EnumSet.noneOf(LotStatus.class);
        };
    }

    /** Можно ли регистрировать проверку партии в этом статусе. */
    public boolean inspectable() {
        return this == PRODUCED || this == REWORK;
    }
}
