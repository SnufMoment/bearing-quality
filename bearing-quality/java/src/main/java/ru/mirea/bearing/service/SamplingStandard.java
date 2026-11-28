package ru.mirea.bearing.service;

import ru.mirea.bearing.model.SamplingPlan;

/** Источник планов контроля по объёму партии. */
public interface SamplingStandard {
    SamplingPlan planFor(int lotSize);
}
