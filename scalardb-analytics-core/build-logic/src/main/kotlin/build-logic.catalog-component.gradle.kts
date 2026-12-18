/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */

import com.scalar.db.analytics.gradle.CatalogComponentExtension
import com.scalar.db.analytics.gradle.isForbiddenInCatalogComponent
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

// A catalog component is embedded by products other than the catalog server, such as labs, which
// implement its persistence SPIs with their own store. It must therefore not bring in ScalarDB,
// ScalarDB SQL, or Spring, directly or transitively, and must not depend on the modules that are
// layered above it. `checkComponentDependencies`, part of `check`, fails the build when it does.

plugins {
    id("build-logic.java-common-conventions")
}

val component = extensions.create<CatalogComponentExtension>("catalogComponent")

val checkComponentDependencies =
    tasks.register("checkComponentDependencies") {
        group = "verification"
        description = "Fails if this catalog component depends on ScalarDB, Spring, or a forbidden project."

        val graphs =
            listOf("compileClasspath", "runtimeClasspath").associateWith { name ->
                configurations.named(name).flatMap { it.incoming.resolutionResult.rootComponent }
            }
        val forbiddenProjects = component.forbiddenProjects
        val componentPath = project.path

        doLast {
            val violations = sortedSetOf<String>()
            graphs.forEach { (configuration, rootProvider) ->
                val seen = mutableSetOf<ResolvedComponentResult>()
                val queue = ArrayDeque(listOf(rootProvider.get()))
                while (queue.isNotEmpty()) {
                    val node = queue.removeFirst()
                    if (!seen.add(node)) continue
                    when (val id = node.id) {
                        is ModuleComponentIdentifier ->
                            if (isForbiddenInCatalogComponent(id)) violations += "$configuration: ${id.displayName}"
                        is ProjectComponentIdentifier ->
                            if (id.projectPath in forbiddenProjects.get()) {
                                violations += "$configuration: project ${id.projectPath}"
                            }
                    }
                    node.dependencies
                        .filterIsInstance<ResolvedDependencyResult>()
                        .forEach { queue += it.selected }
                }
            }
            if (violations.isNotEmpty()) {
                throw GradleException(
                    "$componentPath is a catalog component and must not depend on ScalarDB, Spring, " +
                        "or ${forbiddenProjects.get().ifEmpty { listOf("(none)") }.joinToString()}:\n" +
                        violations.joinToString("\n") { "  $it" },
                )
            }
        }
    }

tasks.named("check") {
    dependsOn(checkComponentDependencies)
}
