/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The resource types, actions, permissions, and requirement resolvers that authorization knows. A
 * product registers those of the resource categories it uses when it assembles the catalog; the
 * registry is immutable once built.
 */
public final class AuthorizationRegistry {
  private final Map<UUID, ResourceType> resourceTypes;
  private final Set<Action> actions;
  private final Map<UUID, Permission> permissions;
  private final Map<ResourceType, RequirementResolver> resolvers;
  private final Map<Action, Set<Permission>> satisfyingPermissions;

  private AuthorizationRegistry(Builder builder) {
    this.resourceTypes = Map.copyOf(builder.resourceTypes);
    this.actions = Set.copyOf(builder.actions);
    this.permissions = Map.copyOf(builder.permissions);
    this.resolvers = Map.copyOf(builder.resolvers);
    Map<Action, Set<Permission>> satisfying = new HashMap<>();
    for (Action action : actions) {
      satisfying.put(action, new LinkedHashSet<>());
    }
    for (Permission permission : builder.permissions.values()) {
      for (Action action : permission.actions()) {
        satisfying.computeIfAbsent(action, a -> new LinkedHashSet<>()).add(permission);
      }
    }
    Map<Action, Set<Permission>> copy = new HashMap<>();
    satisfying.forEach((action, set) -> copy.put(action, Set.copyOf(set)));
    this.satisfyingPermissions = Map.copyOf(copy);
  }

  public static Builder builder() {
    return new Builder();
  }

  /** Returns the registered permission with the given ID, if any. */
  public Optional<Permission> findPermission(UUID permissionId) {
    return Optional.ofNullable(permissions.get(permissionId));
  }

  /** Returns the registered resource type with the given ID, if any. */
  public Optional<ResourceType> findResourceType(UUID resourceTypeId) {
    return Optional.ofNullable(resourceTypes.get(resourceTypeId));
  }

  /** Returns the permissions that allow {@code action}. */
  public Set<Permission> satisfyingPermissions(Action action) {
    Set<Permission> result = satisfyingPermissions.get(action);
    if (result == null) {
      throw new IllegalArgumentException("Unregistered action: " + action);
    }
    return result;
  }

  /** Returns the resolver of {@code resourceType}. */
  public RequirementResolver resolver(ResourceType resourceType) {
    RequirementResolver resolver = resolvers.get(resourceType);
    if (resolver == null) {
      throw new IllegalArgumentException("Unregistered resource type: " + resourceType);
    }
    return resolver;
  }

  /** Returns whether {@code action} is registered. */
  public boolean isRegistered(Action action) {
    return actions.contains(action);
  }

  /** Builds an {@link AuthorizationRegistry}. */
  public static final class Builder {
    private final Map<UUID, ResourceType> resourceTypes = new LinkedHashMap<>();
    private final Set<Action> actions = new LinkedHashSet<>();
    private final Map<UUID, Permission> permissions = new LinkedHashMap<>();
    private final Map<ResourceType, RequirementResolver> resolvers = new LinkedHashMap<>();
    private final List<String> errors = new ArrayList<>();

    private Builder() {}

    /** Registers a resource type with the resolver of its actions. */
    public Builder resourceType(ResourceType resourceType, RequirementResolver resolver) {
      if (resourceTypes.containsKey(resourceType.id())) {
        errors.add("Duplicate resource type ID: " + resourceType.id());
      } else if (resourceTypes.values().stream()
          .anyMatch(t -> t.name().equals(resourceType.name()))) {
        errors.add("Duplicate resource type name: " + resourceType.name());
      } else {
        resourceTypes.put(resourceType.id(), resourceType);
        resolvers.put(resourceType, resolver);
      }
      return this;
    }

    /** Registers an action of a registered resource type. */
    public Builder action(Action action) {
      if (actions.stream()
          .anyMatch(
              a ->
                  a.resourceType().equals(action.resourceType())
                      && a.name().equals(action.name()))) {
        errors.add("Duplicate action " + action.name() + " of " + action.resourceType().name());
      } else {
        actions.add(action);
      }
      return this;
    }

    /** Registers a permission of a registered resource type and its registered actions. */
    public Builder permission(Permission permission) {
      if (permissions.containsKey(permission.id())) {
        errors.add("Duplicate permission ID: " + permission.id());
      } else if (permissions.values().stream().anyMatch(p -> p.name().equals(permission.name()))) {
        errors.add("Duplicate permission name: " + permission.name());
      } else {
        permissions.put(permission.id(), permission);
      }
      return this;
    }

    /**
     * Builds the registry.
     *
     * @throws IllegalStateException if a registration is a duplicate or refers to a resource type
     *     or action that is not registered
     */
    public AuthorizationRegistry build() {
      List<String> problems = new ArrayList<>(errors);
      for (Action action : actions) {
        if (!resolvers.containsKey(action.resourceType())) {
          problems.add(
              "Action "
                  + action.name()
                  + " has an unregistered resource type: "
                  + action.resourceType().name());
        }
      }
      for (Permission permission : permissions.values()) {
        if (!resolvers.containsKey(permission.resourceType())) {
          problems.add(
              "Permission "
                  + permission.name()
                  + " has an unregistered resource type: "
                  + permission.resourceType().name());
        }
        for (Action action : permission.actions()) {
          if (!actions.contains(action)) {
            problems.add(
                "Permission " + permission.name() + " allows an unregistered action: " + action);
          }
        }
      }
      if (!problems.isEmpty()) {
        throw new IllegalStateException("Invalid authorization registry: " + problems);
      }
      return new AuthorizationRegistry(this);
    }
  }
}
