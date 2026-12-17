/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.repository.transaction;

import com.scalar.db.analytics.lib.functional.ThrowableFunction;
import org.jspecify.annotations.Nullable;

/**
 * Runs repository operations in transactions.
 *
 * <p>Every persistence SPI of the catalog is parameterized by the same {@link
 * RepositoryTransactionContext}, so one implementation can run the operations of several SPIs in
 * one transaction when they share a store.
 *
 * <p>An implementation reports the failures of a transaction so that callers can tell which ones
 * are safe to retry:
 *
 * <ul>
 *   <li>A transaction that conflicts with a concurrent one, whether during an operation or at
 *       commit, is aborted as a whole, so none of its changes are applied. The conflict is reported
 *       as an {@code AnalyticsException} with {@code ANALYTICS_DB_TRANSACTION_CONFLICT}, which
 *       clients retry.
 *   <li>A commit whose outcome is unknown is not reported as a conflict or with any other retryable
 *       error: it may have succeeded, so a retry could apply the request twice.
 * </ul>
 *
 * @param <T> the type of the transaction context that the repositories of this implementation take
 */
public interface RepositoryTransactionManager<T extends RepositoryTransactionContext> {
  /**
   * Executes the given function within a single transaction if transactions are supported. This is
   * intended to be used to execute multiple repository operations within a single transaction.
   *
   * <p>If {@code f} throws, the transaction is rolled back and the exception is rethrown unchanged.
   *
   * <p>Called while another call of this method runs on the same thread, it joins that transaction
   * instead of starting one: {@code f} sees the changes of the outer transaction, its own changes
   * are committed or rolled back with the outer transaction, and if {@code f} throws, the outer
   * transaction is rolled back too. A component that a use case calls, such as authorization, can
   * therefore open a transaction without knowing whether its caller has one.
   *
   * @param f the function to execute that receives a transaction context
   * @param <R> the type of the return value from the function
   * @param <E> the type of the checked exception
   * @return the result of the function
   * @throws E if the function throws an exception
   */
  <R extends @Nullable Object, E extends Throwable> R withTransaction(ThrowableFunction<T, R, E> f)
      throws E;

  /**
   * Creates a new transaction context to execute a single repository operation. The returned
   * context must not be shared among multiple operations.
   *
   * @return a new transaction context
   */
  T single();
}
