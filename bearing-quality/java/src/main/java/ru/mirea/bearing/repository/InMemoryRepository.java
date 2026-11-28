package ru.mirea.bearing.repository;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import ru.mirea.bearing.model.Identifiable;

/** Хранилище в оперативной памяти на основе LinkedHashMap (порядок вставки). */
public class InMemoryRepository<T extends Identifiable> implements Repository<T> {
    private final Map<Long, T> items = new LinkedHashMap<>();
    private long sequence;

    @Override
    public void save(T entity) {
        items.put(entity.getId(), entity);
        sequence = Math.max(sequence, entity.getId());
    }

    @Override
    public Optional<T> findById(long id) {
        return Optional.ofNullable(items.get(id));
    }

    @Override
    public Collection<T> findAll() {
        return Collections.unmodifiableCollection(items.values());
    }

    @Override
    public long nextId() {
        return sequence + 1;
    }
}
