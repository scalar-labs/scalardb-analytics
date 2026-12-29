/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */

plugins {
    id("build-logic.java-common-conventions")
    id("build-logic.publishing-maven-local")
}

dependencies {
    implementation(project(":lib"))
}

publishing.publications.named<MavenPublication>("maven") {
    artifactId = "scalardb-analytics-repository-transaction"
}
