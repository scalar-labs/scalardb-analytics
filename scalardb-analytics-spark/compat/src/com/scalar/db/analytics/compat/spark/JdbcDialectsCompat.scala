/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */

package com.scalar.db.analytics.compat.spark

object JdbcDialectsCompat {

  /** Does nothing: Spark 4 registers its own Databricks dialect by default.
    *
    * Registering another dialect for `jdbc:databricks` URLs would make Spark combine both into an
    * `AggregatedDialect`, in which the registered one takes precedence and hides the improvements
    * of the built-in dialect, such as escaping backticks in identifiers.
    */
  def registerDatabricksDialect(): Unit = ()
}
