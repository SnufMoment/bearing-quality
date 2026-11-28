package ru.mirea.bearing;

import java.util.ArrayList;
import java.util.List;
import ru.mirea.bearing.model.Inspection;
import ru.mirea.bearing.service.QualityListener;

/** Тестовый получатель событий: запоминает решения по партиям. */
public class RecordingListener implements QualityListener {
    final List<Inspection> received = new ArrayList<>();

    @Override
    public void onDecision(Inspection inspection) {
        received.add(inspection);
    }
}
