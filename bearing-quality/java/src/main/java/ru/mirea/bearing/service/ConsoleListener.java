package ru.mirea.bearing.service;

import ru.mirea.bearing.model.Inspection;
import ru.mirea.bearing.model.LotStatus;

/** Выводит в консоль сообщения о партиях, не принятых с первого предъявления. */
public class ConsoleListener implements QualityListener {
    @Override
    public void onDecision(Inspection inspection) {
        if (inspection.getDecision() != LotStatus.ACCEPTED) {
            System.out.printf("Уведомление мастеру: партия %d (%s) - %s, брак %.2f %%%n",
                inspection.getLot().getId(), inspection.getLot().getType().code(),
                inspection.getDecision(), inspection.rate() * 100);
        }
    }
}
