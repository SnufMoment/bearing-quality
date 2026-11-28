package ru.mirea.bearing.model;

/** Базовый класс сущностей с идентификатором; равенство по идентификатору. */
public abstract class AbstractEntity implements Identifiable {
    private final long id;

    protected AbstractEntity(long id) {
        this.id = id;
    }

    @Override
    public long getId() {
        return id;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        return id == ((AbstractEntity) other).id;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(id);
    }
}
