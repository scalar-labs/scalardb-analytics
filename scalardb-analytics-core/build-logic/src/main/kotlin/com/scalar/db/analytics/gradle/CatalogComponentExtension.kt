/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */

package com.scalar.db.analytics.gradle

import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.provider.ListProperty

/** Configures the dependency check of a catalog component (`build-logic.catalog-component`). */
interface CatalogComponentExtension {
    /**
     * Paths of the projects that this component must not depend on, such as `:physical-catalog`.
     */
    val forbiddenProjects: ListProperty<String>
}

/**
 * Returns whether a catalog component must not depend on a library: Spring, or ScalarDB and
 * ScalarDB SQL, which share the `com.scalar-labs` group with this repository's own artifacts.
 */
fun isForbiddenInCatalogComponent(id: ModuleComponentIdentifier): Boolean =
    id.group.startsWith("org.springframework") ||
        (id.group == "com.scalar-labs" &&
            id.module.startsWith("scalardb") &&
            !id.module.startsWith("scalardb-analytics"))
