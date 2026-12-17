/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The resource types, actions, and permissions that authorization knows, with the requirement
 * resolver and the name resolver of each resource type. A product registers those of the resource
 * categories it uses when it assembles the catalog; the registry is immutable once built.
 *
 * <p>Resource types, actions, and permissions are unique by qualified name, and permissions also by
 * ID.
 */
public final class AuthorizationRegistry {
  private final Set<Action> actions;
  private final Map<UUID, Permission> permissions;
  private final Map<ResourceType, Resolvers> resolvers;
  private final Map<Action, Set<Permission>> satisfyingPermissions;

  private AuthorizationRegistry(Builder builder) {
    this.actions = Set.copyOf(builder.actions);
    this.permissions = Map.copyOf(builder.permissions);
    this.resolvers = Map.copyOf(builder.resolvers);
    Map<Action, Set<Permission>> satisfying = new HashMap<>();
    for (Action action : actions) {
      Set<Permission> allowing = new LinkedHashSet<>();
      for (Permission permission : builder.permissions.values()) {
        if (permission.allows(action)) {
          allowing.add(permission);
        }
      }
      satisfying.put(action, Set.copyOf(allowing));
    }
    this.satisfyingPermissions = Map.copyOf(satisfying);
  }

  public static Builder builder() {
    return new Builder();
  }

  /** Returns the registered permission with the given ID, if any. */
  public Optional<Permission> findPermission(UUID permissionId) {
    return Optional.ofNullable(permissions.get(permissionId));
  }

  /** Returns the permissions that allow {@code action}. */
  public Set<Permission> satisfyingPermissions(Action action) {
    Set<Permission> result = satisfyingPermissions.get(action);
    if (result == null) {
      throw new IllegalArgumentException("Unregistered action: " + action.qualifiedName());
    }
    return result;
  }

  /** Returns the requirement resolver of {@code resourceType}. */
  public RequirementResolver resolver(ResourceType resourceType) {
    return resolvers(resourceType).requirements();
  }

  /** Returns the name resolver of {@code resourceType}. */
  public ResourceNameResolver nameResolver(ResourceType resourceType) {
    return resolvers(resourceType).names();
  }

  /** Returns whether {@code action} is registered. */
  public boolean isRegistered(Action action) {
    return actions.contains(action);
  }

  private Resolvers resolvers(ResourceType resourceType) {
    Resolvers result = resolvers.get(resourceType);
    if (result == null) {
      throw new IllegalArgumentException(
          "Unregistered resource type: " + resourceType.qualifiedName());
    }
    return result;
  }

  private record Resolvers(RequirementResolver requirements, ResourceNameResolver names) {}

  /** Builds an {@link AuthorizationRegistry}. */
  public static final class Builder {
    private final Set<ResourceCategory> categories = new LinkedHashSet<>();
    private final Map<ResourceType, Resolvers> resolvers = new LinkedHashMap<>();
    private final Set<Action> actions = new LinkedHashSet<>();
    private final Map<UUID, Permission> permissions = new LinkedHashMap<>();
    private final Set<String> qualifiedNames = new HashSet<>();
    private final List<String> errors = new ArrayList<>();

    private Builder() {}

    /**
     * Registers a resource category. A category is registered once, by the module that owns its
     * resource types, so that two modules cannot share one category by accident.
     */
    public Builder category(ResourceCategory category) {
      if (!categories.add(category)) {
        errors.add("Duplicate category: " + category.name());
      }
      return this;
    }

    /**
     * Registers a resource type of a registered category with the resolvers of its requirements and
     * of its names.
     */
    public Builder resourceType(
        ResourceType resourceType,
        RequirementResolver requirementResolver,
        ResourceNameResolver nameResolver) {
      if (claimName(resourceType.qualifiedName())) {
        resolvers.put(resourceType, new Resolvers(requirementResolver, nameResolver));
      }
      return this;
    }

    /** Registers an action of a registered resource type. */
    public Builder action(Action action) {
      if (claimName(action.qualifiedName())) {
        actions.add(action);
      }
      return this;
    }

    /** Registers a permission of a registered resource type and its registered actions. */
    public Builder permission(Permission permission) {
      if (permissions.containsKey(permission.id())) {
        errors.add("Duplicate permission ID: " + permission.id());
      } else if (claimName(permission.qualifiedName())) {
        permissions.put(permission.id(), permission);
      }
      return this;
    }

    private boolean claimName(String qualifiedName) {
      if (!qualifiedNames.add(qualifiedName)) {
        errors.add("Duplicate name: " + qualifiedName);
        return false;
      }
      return true;
    }

    /**
     * Builds the registry.
     *
     * @throws IllegalStateException if a registration is a duplicate or refers to a category,
     *     resource type, or action that is not registered
     */
    public AuthorizationRegistry build() {
      List<String> problems = new ArrayList<>(errors);
      for (ResourceType resourceType : resolvers.keySet()) {
        if (!categories.contains(resourceType.category())) {
          problems.add(
              "Resource type "
                  + resourceType.qualifiedName()
                  + " has an unregistered category: "
                  + resourceType.category().name());
        }
      }
      for (Action action : actions) {
        if (!resolvers.containsKey(action.resourceType())) {
          problems.add(
              "Action "
                  + action.qualifiedName()
                  + " has an unregistered resource type: "
                  + action.resourceType().qualifiedName());
        }
      }
      for (Permission permission : permissions.values()) {
        if (!resolvers.containsKey(permission.resourceType())) {
          problems.add(
              "Permission "
                  + permission.qualifiedName()
                  + " has an unregistered resource type: "
                  + permission.resourceType().qualifiedName());
        }
        for (Action action : permission.actions()) {
          if (!actions.contains(action)) {
            problems.add(
                "Permission "
                    + permission.qualifiedName()
                    + " allows an unregistered action: "
                    + action.qualifiedName());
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
