package ru.mirea.bearing.service;

import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import ru.mirea.bearing.exception.ValidationException;
import ru.mirea.bearing.model.SamplingPlan;

/**
 * Объём выборки по ГОСТ Р ИСО 2859-1-2007 для общего уровня контроля II
 * (таблица 1 - кодовая буква, таблица 2-А - объём выборки).
 */
public class Iso2859LevelTwo implements SamplingStandard {
    private static final NavigableMap<Integer, Character> LETTERS = new TreeMap<>();
    private static final Map<Character, Integer> SAMPLE = Map.ofEntries(
        Map.entry('A', 2), Map.entry('B', 3), Map.entry('C', 5), Map.entry('D', 8),
        Map.entry('E', 13), Map.entry('F', 20), Map.entry('G', 32), Map.entry('H', 50),
        Map.entry('J', 80), Map.entry('K', 125), Map.entry('L', 200), Map.entry('M', 315),
        Map.entry('N', 500), Map.entry('P', 800), Map.entry('Q', 1250));

    static {
        int[] bounds = {8, 15, 25, 50, 90, 150, 280, 500, 1200, 3200, 10000, 35000, 150000,
            500000, Integer.MAX_VALUE};
        String letters = "ABCDEFGHJKLMNPQ";
        for (int i = 0; i < bounds.length; i++) {
            LETTERS.put(bounds[i], letters.charAt(i));
        }
    }

    @Override
    public SamplingPlan planFor(int lotSize) {
        if (lotSize < 2) {
            throw new ValidationException("Объём партии должен быть не меньше 2 шт.");
        }
        char letter = LETTERS.ceilingEntry(lotSize).getValue();
        int sample = SAMPLE.get(letter);
        return sample >= lotSize ? new SamplingPlan(letter, lotSize, true)
                                 : new SamplingPlan(letter, sample, false);
    }
}
