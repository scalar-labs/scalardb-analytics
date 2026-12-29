/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
/**
 * The transaction contract of the catalog's persistence SPIs: the context every SPI is
 * parameterized by, and how an implementation runs transactions and reports their failures.
 *
 * <p>This package is a shared kernel. The components of the catalog cannot depend on each other,
 * yet their SPIs, and the use cases that run the operations of several components in one
 * transaction, must agree on one transaction context, so the contract sits below all of them. Keep
 * it limited to that contract.
 *
 * <p>Transaction boundaries belong to use cases, which open them through {@link
 * RepositoryTransactionManager}. The context is passed to every repository operation explicitly
 * rather than bound to the running thread, so that the SPIs and their callers need no framework and
 * show in their signatures which transaction an operation runs in.
 */
@NullMarked
package com.scalar.db.analytics.repository.transaction;

import org.jspecify.annotations.NullMarked;
