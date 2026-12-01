package com.floodguard.dao;

import java.util.List;
import java.util.Optional;

/**
 * Generic DAO contract defining standard CRUD operations.
 *
 * @param <T> domain or persistence entity type
 */
public interface BaseDao<T> {

    Optional<T> findById(long id);

    List<T> findAll();

    long save(T entity);

    boolean update(T entity);

    boolean deleteById(long id);
}
