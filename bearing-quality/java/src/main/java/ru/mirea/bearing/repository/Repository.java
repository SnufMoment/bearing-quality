package ru.mirea.bearing.repository;

import java.util.Collection;
import java.util.Optional;
import ru.mirea.bearing.model.Identifiable;

/** Хранилище сущностей по идентификатору. */
public interface Repository<T extends Identifiable> {
    void save(T entity);

    Optional<T> findById(long id);

    Collection<T> findAll();

    /** Выдаёт следующий свободный идентификатор. */
    long nextId();
}
