/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * A small authorization model for tests: documents in folders, and bundles that need a grant of
 * their own and read access to each of their documents.
 */
final class TestAuthorizationModel {
  static final ResourceCategory CATEGORY = new ResourceCategory("test");
  static final ResourceType FOLDER = new ResourceType(CATEGORY, "FOLDER");
  static final ResourceType DOCUMENT = new ResourceType(CATEGORY, "DOCUMENT");
  static final ResourceType BUNDLE = new ResourceType(CATEGORY, "BUNDLE");

  /** A name resolver that finds no resource. */
  static final ResourceNameResolver NO_NAMES = ids -> Map.of();

  static final Action READ_FOLDER = new Action("ReadFolder", FOLDER);
  static final Action DELETE_FOLDER = new Action("DeleteFolder", FOLDER);
  static final Action READ_DOCUMENT = new Action("ReadDocument", DOCUMENT);
  static final Action READ_BUNDLE = new Action("ReadBundle", BUNDLE);

  static final Permission FOLDER_READ =
      new Permission(UUID.randomUUID(), "FOLDER_READ", FOLDER, Set.of(READ_FOLDER));
  static final Permission FOLDER_ADMIN =
      new Permission(UUID.randomUUID(), "FOLDER_ADMIN", FOLDER, Set.of(READ_FOLDER, DELETE_FOLDER));
  static final Permission DOCUMENT_READ =
      new Permission(UUID.randomUUID(), "DOCUMENT_READ", DOCUMENT, Set.of(READ_DOCUMENT));
  static final Permission BUNDLE_READ =
      new Permission(UUID.randomUUID(), "BUNDLE_READ", BUNDLE, Set.of(READ_BUNDLE));

  /** One call of a resolver. */
  record ResolverCall(Action action, Set<ResourceRef> resources) {}

  private final Set<UUID> folders = new LinkedHashSet<>();
  private final Map<UUID, UUID> documentFolders = new HashMap<>();
  private final Map<UUID, List<UUID>> bundleDocuments = new HashMap<>();
  private final List<ResolverCall> calls = new ArrayList<>();

  UUID addFolder() {
    UUID id = UUID.randomUUID();
    folders.add(id);
    return id;
  }

  UUID addDocument(UUID folderId) {
    UUID id = UUID.randomUUID();
    documentFolders.put(id, folderId);
    return id;
  }

  UUID addBundle(UUID... documentIds) {
    UUID id = UUID.randomUUID();
    bundleDocuments.put(id, List.of(documentIds));
    return id;
  }

  List<ResolverCall> calls() {
    return calls;
  }

  static ResourceRef folder(UUID id) {
    return new ResourceRef(FOLDER, id);
  }

  static ResourceRef document(UUID id) {
    return new ResourceRef(DOCUMENT, id);
  }

  static ResourceRef bundle(UUID id) {
    return new ResourceRef(BUNDLE, id);
  }

  AuthorizationRegistry.Builder registryBuilder() {
    return AuthorizationRegistry.builder()
        .category(CATEGORY)
        .resourceType(
            FOLDER,
            recording(id -> folders.contains(id) ? Requirement.granted() : null),
            this::folderPaths)
        .resourceType(
            DOCUMENT,
            recording(
                id -> {
                  UUID folderId = documentFolders.get(id);
                  return folderId == null
                      ? null
                      : Requirement.grantedOrCan(folder(folderId), READ_FOLDER);
                }),
            this::documentPaths)
        .resourceType(
            BUNDLE,
            recording(
                id -> {
                  List<UUID> documents = bundleDocuments.get(id);
                  if (documents == null) {
                    return null;
                  }
                  List<Requirement> parts = new ArrayList<>();
                  parts.add(Requirement.granted());
                  documents.forEach(d -> parts.add(Requirement.can(document(d), READ_DOCUMENT)));
                  return new Requirement.AllOf(parts);
                }),
            NO_NAMES)
        .action(READ_FOLDER)
        .action(DELETE_FOLDER)
        .action(READ_DOCUMENT)
        .action(READ_BUNDLE)
        .permission(FOLDER_READ)
        .permission(FOLDER_ADMIN)
        .permission(DOCUMENT_READ)
        .permission(BUNDLE_READ);
  }

  /** The path of a folder is its own name, {@code folder-<id>}. */
  private Map<UUID, ResourcePath> folderPaths(Set<UUID> ids) {
    Map<UUID, ResourcePath> result = new HashMap<>();
    for (UUID id : ids) {
      if (folders.contains(id)) {
        result.put(id, new ResourcePath(List.of(part(FOLDER, "folder-" + id))));
      }
    }
    return result;
  }

  /** The path of a document is its folder's path followed by {@code document-<id>}. */
  private Map<UUID, ResourcePath> documentPaths(Set<UUID> ids) {
    Map<UUID, ResourcePath> result = new HashMap<>();
    for (UUID id : ids) {
      UUID folderId = documentFolders.get(id);
      if (folderId != null) {
        result.put(
            id,
            new ResourcePath(
                List.of(part(FOLDER, "folder-" + folderId), part(DOCUMENT, "document-" + id))));
      }
    }
    return result;
  }

  private static ResourcePath.Part part(ResourceType type, String name) {
    return new ResourcePath.Part(type, List.of(name));
  }

  AuthorizationRegistry registry() {
    return registryBuilder().build();
  }

  private RequirementResolver recording(Function<UUID, @Nullable Requirement> resolve) {
    return (resources, action) -> {
      calls.add(new ResolverCall(action, Set.copyOf(resources)));
      Map<ResourceRef, Requirement> result = new HashMap<>();
      for (ResourceRef resource : resources) {
        Requirement requirement = resolve.apply(resource.resourceId());
        if (requirement != null) {
          result.put(resource, requirement);
        }
      }
      return result;
    };
  }
}
