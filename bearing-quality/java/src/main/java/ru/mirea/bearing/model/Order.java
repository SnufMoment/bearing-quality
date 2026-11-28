package ru.mirea.bearing.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import ru.mirea.bearing.exception.InvalidStateException;

/** Заказ покупателя. Статус заказа вычисляется по статусам его партий. */
public class Order extends AbstractEntity {
    private final String number;
    private final String customer;
    private final LocalDate due;
    private final List<OrderItem> items = new ArrayList<>();
    private OrderStatus status = OrderStatus.REGISTERED;

    public Order(long id, String number, String customer, LocalDate due) {
        super(id);
        this.number = number;
        this.customer = customer;
        this.due = due;
    }

    public OrderItem addItem(long itemId, BearingType type, int quantity) {
        OrderItem item = new OrderItem(itemId, this, type, quantity);
        items.add(item);
        return item;
    }

    /** Пересчитывает статус: все партии приняты - READY, есть брак - REPLAN. */
    public void refreshStatus() {
        boolean allAccepted = true;
        boolean anyRejected = false;
        for (OrderItem item : items) {
            for (ProductionLot lot : item.getLots()) {
                allAccepted &= lot.getStatus() == LotStatus.ACCEPTED;
                anyRejected |= lot.getStatus() == LotStatus.REJECTED;
            }
        }
        if (allAccepted) {
            status = OrderStatus.READY;
        } else if (anyRejected) {
            status = OrderStatus.REPLAN;
        }
    }

    /** Отгружает заказ, если все партии приняты. */
    public void ship() {
        if (status != OrderStatus.READY) {
            throw new InvalidStateException("Заказ " + number + " не готов к отгрузке");
        }
        items.forEach(item -> item.getLots().forEach(ProductionLot::ship));
        status = OrderStatus.SHIPPED;
    }

    public String getNumber() {
        return number;
    }

    public String getCustomer() {
        return customer;
    }

    public LocalDate getDue() {
        return due;
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public OrderStatus getStatus() {
        return status;
    }
}
