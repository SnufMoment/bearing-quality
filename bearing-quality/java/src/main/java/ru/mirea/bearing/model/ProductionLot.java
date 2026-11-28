package ru.mirea.bearing.model;

import java.time.LocalDate;
import ru.mirea.bearing.exception.InvalidStateException;

/** Производственная партия. Статус меняется только через методы с проверкой перехода. */
public final class ProductionLot extends AbstractEntity {
    private final OrderItem item;
    private final int size;
    private final String line;
    private final LocalDate date;
    private LotStatus status = LotStatus.PLANNED;
    private int acceptedQuantity;

    public ProductionLot(long id, OrderItem item, int size, String line, LocalDate date) {
        super(id);
        this.item = item;
        this.size = size;
        this.line = line;
        this.date = date;
        item.addLot(this);
    }

    private void moveTo(LotStatus next) {
        if (!status.allowedNext().contains(next)) {
            throw new InvalidStateException("Переход " + status + " -> " + next + " недопустим");
        }
        status = next;
    }

    public void markProduced() {
        moveTo(LotStatus.PRODUCED);
    }

    /** Фиксирует решение ОТК; при приёмке запоминает число годных изделий. */
    public void applyDecision(LotStatus decision, int defectiveRemoved) {
        moveTo(decision);
        if (decision == LotStatus.ACCEPTED) {
            acceptedQuantity = size - defectiveRemoved;
        }
        item.getOrder().refreshStatus();
    }

    void ship() {
        moveTo(LotStatus.SHIPPED);
    }

    public boolean isLate() {
        return date.isAfter(item.getOrder().getDue());
    }

    public OrderItem getItem() {
        return item;
    }

    public BearingType getType() {
        return item.getType();
    }

    public int getSize() {
        return size;
    }

    public String getLine() {
        return line;
    }

    public LocalDate getDate() {
        return date;
    }

    public LotStatus getStatus() {
        return status;
    }

    public int getAcceptedQuantity() {
        return acceptedQuantity;
    }
}
