/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
/**
 * The physical catalog: catalogs, data sources, namespaces, tables, and columns.
 *
 * <p>Holds the use cases over them, including granting permissions by resource name, and the
 * repository interfaces through which they are stored. The use cases check permissions through the
 * auth component, and those that write in several steps run them in one transaction through {@link
 * com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager}, so that every
 * product runs the same steps.
 */
@NullMarked
package com.scalar.db.analytics.physicalcatalog;

import org.jspecify.annotations.NullMarked;
