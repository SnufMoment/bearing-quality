package ru.mirea.bearing.model;

/** План контроля: кодовая буква, объём выборки и признак сплошного контроля. */
public record SamplingPlan(char codeLetter, int sampleSize, boolean full) {
}
