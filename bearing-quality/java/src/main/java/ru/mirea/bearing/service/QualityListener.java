package ru.mirea.bearing.service;

import ru.mirea.bearing.model.Inspection;

/** Получатель событий контроля качества (например, мастер участка). */
public interface QualityListener {
    void onDecision(Inspection inspection);
}
