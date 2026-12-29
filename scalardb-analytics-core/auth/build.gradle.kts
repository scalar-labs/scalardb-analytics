/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */

plugins {
    id("build-logic.spring-boot-platform")
    id("build-logic.publishing-maven-local")
}

dependencies {
    implementation(project(":lib"))
    implementation(project(":api"))
    implementation(project(":repository-transaction"))
    implementation(libs.caffeine)
    implementation(libs.slf4j)
    implementation(libs.spring.security.crypto)
}

@Suppress("UnstableApiUsage")
testing.suites {
    named<JvmTestSuite>("test") {
        useJUnitJupiter(libs.versions.junit.jupiter)
        dependencies {
            implementation(project())
            implementation(libs.assertj.core)
            implementation(libs.mockito.core)
            implementation(libs.mockito.junit.jupiter)
        }
    }
}

publishing.publications.named<MavenPublication>("maven") {
    artifactId = "scalardb-analytics-auth"
}
