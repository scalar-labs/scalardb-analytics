/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */

plugins {
    id("build-logic.spring-boot-platform")
    id("build-logic.publishing-maven-local")
    alias(libs.plugins.spring.boot)
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

dependencies {
    implementation(project(":lib"))
    implementation(project(":api"))
    implementation(project(":domain"))
    implementation(project(":repository"))
    implementation(project(":repository-transaction"))
    implementation(project(":repository-impl-spring-data-jdbc"))
    implementation(project(":service"))
    implementation(project(":usecase"))
    implementation(project(":usecase-impl"))
    implementation(project(":grpc"))
    implementation(project(":schema-resolver"))
    implementation(project(":datasource-jdbc"))
    implementation(project(":datasource-scalardb"))

    // Spring Boot
    implementation(libs.spring.boot.starter)
    implementation(libs.spring.boot.starter.data.jdbc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.jackson2)
    implementation(libs.spring.security.crypto)
    implementation(libs.javax.annotation)
    implementation(libs.jakarta.annotation)
    
    // MapStruct
    implementation(libs.mapstruct)
    annotationProcessor(libs.mapstruct.processor)

    // gRPC with Spring Boot
    implementation(libs.grpc.netty)
    implementation(libs.grpc.protobuf)
    implementation(libs.grpc.stub)
    implementation(libs.grpc.core)
    implementation(libs.grpc.services)
    implementation(libs.proto.google.common.protos)

    // CLI
    implementation(libs.picocli)
    // Database drivers for multi-database support
    runtimeOnly(libs.bundles.jdbc.drivers11)
    runtimeOnly(libs.bundles.jdbc.drivers.extra)

    // Cache
    implementation(libs.caffeine)


}

tasks.bootJar {
    enabled = false
}

tasks.jar {
    enabled = true
    // The Spring Boot plugin moves the ordinary jar to the "plain" classifier so the executable
    // bootJar can take the main coordinate. bootJar is disabled here, so the main coordinate is
    // free and the ordinary jar has to claim it: consumers resolving this module from a
    // repository get no classes otherwise, and the POM is published with "pom" packaging.
    archiveClassifier.set("")
}

@Suppress("UnstableApiUsage")
testing.suites {
    named<JvmTestSuite>("test") {
        useJUnitJupiter(libs.versions.junit.jupiter)
        dependencies {
            implementation(project())
            // Asserts the error that the SDK reconstructs from a server failure.
            implementation(project(":client-sdk"))
            implementation(libs.assertj.core)
            implementation(libs.mockito.core)
            implementation(libs.grpc.inprocess)
            implementation(libs.grpc.testing)
            implementation(libs.spring.boot.starter.test)
        }
    }
    register<JvmTestSuite>("integrationTest") {
        useJUnitJupiter(libs.versions.junit.jupiter)
        targets.all {
            dependencies {
                implementation(project())
                implementation(project(":api"))
                implementation(project(":domain"))
                implementation(project(":usecase"))
                implementation(project(":usecase-impl"))
                implementation(project(":service"))
                implementation(project(":repository-transaction"))
                implementation(project(":schema-resolver"))
                implementation(libs.spring.boot.starter.data.jdbc)
                implementation(libs.spring.boot.starter.test)
                implementation(libs.assertj.core)
                implementation(libs.testcontainers.core)
                implementation(libs.testcontainers.junit.jupiter)
                implementation(libs.testcontainers.postgresql)
                implementation(libs.bouncycastle.bcpkix)
                runtimeOnly(libs.postgresql)
            }
        }
    }
}

tasks.check {
    dependsOn(testing.suites.named("integrationTest"))
}

tasks.named<Test>("integrationTest") {
    maxParallelForks = 1
}

publishing.publications.named<MavenPublication>("maven") {
    artifactId = "scalardb-analytics-server-base"
}
