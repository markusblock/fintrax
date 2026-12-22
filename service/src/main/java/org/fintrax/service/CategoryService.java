package org.fintrax.service;

import lombok.extern.slf4j.Slf4j;
import org.fintrax.model.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CategoryService {
    private static final int MAX_DEPTH = 5;
    private final PersistenceService persistence;
    private final ActivityLogger activityLogger;
    private long nextId = 1;

    public CategoryService(PersistenceService persistence, ActivityLogger activityLogger) {
        this.persistence = persistence;
        this.activityLogger = activityLogger;
        initializeNextId();
    }

    private void initializeNextId() {
        nextId = persistence.root().getCategories().stream()
                .mapToLong(Category::getId)
                .max()
                .orElse(0) + 1;
    }

    public Category createCategory(String name, Long parentId, String comment) {
        if (parentId != null) {
            int depth = calculateDepth(parentId);
            if (depth >= MAX_DEPTH) {
                throw new IllegalArgumentException("Maximum category depth (" + MAX_DEPTH + ") exceeded");
            }
        }

        if (hasSiblingWithName(name, parentId, null)) {
            throw new IllegalArgumentException("A sibling category with name '" + name + "' already exists");
        }

        Category category = Category.builder()
                .id(allocateNextId())
                .name(name)
                .parentId(parentId)
                .comment(comment)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        persistence.root().getCategories().add(category);
        persistence.save(persistence.root().getCategories());

        activityLogger.log(ActivityAction.CREATE, EntityType.CATEGORY, category.getId(),
                "Created category: " + name);

        log.info("Created category {} with name {}", category.getId(), name);
        return category;
    }

    private long allocateNextId() {
        long maxStoredId = persistence.root().getCategories().stream()
                .mapToLong(Category::getId)
                .max()
                .orElse(0);
        nextId = Math.max(nextId, maxStoredId + 1);
        return nextId++;
    }

    private boolean hasSiblingWithName(String name, Long parentId, Long exceptId) {
        return persistence.root().getCategories().stream()
                .anyMatch(c -> !Objects.equals(c.getId(), exceptId)
                        && c.getName().equalsIgnoreCase(name) && Objects.equals(parentId, c.getParentId()));
    }

    private int calculateDepth(Long parentId) {
        int depth = 0;
        Long currentId = parentId;

        while (currentId != null) {
            Category parent = persistence.findCategory(currentId);
            if (parent == null) break;
            depth++;
            currentId = parent.getParentId();
        }

        return depth;
    }

    public Optional<Category> getCategory(Long id) {
        return Optional.ofNullable(persistence.findCategory(id));
    }

    public List<Category> getAllCategories() {
        return List.copyOf(persistence.root().getCategories());
    }

    public List<Category> getRootCategories() {
        return persistence.root().getCategories().stream()
                .filter(c -> c.getParentId() == null)
                .toList();
    }

    public List<Category> getChildCategories(Long parentId) {
        return persistence.root().getCategories().stream()
                .filter(c -> parentId.equals(c.getParentId()))
                .toList();
    }

    public Category updateCategory(Long id, String name, String comment) {
        Category category = persistence.findCategory(id);
        if (category == null) {
            throw new IllegalArgumentException("Category not found: " + id);
        }

        return updateCategory(id, name, category.getParentId(), comment);
    }

    public Category updateCategory(Long id, String name, Long parentId, String comment) {
        Category category = persistence.findCategory(id);
        if (category == null) {
            throw new IllegalArgumentException("Category not found: " + id);
        }

        boolean parentChanged = !Objects.equals(parentId, category.getParentId());
        boolean nameChanged = !Objects.equals(name, category.getName());
        if (parentChanged) {
            validateNewParent(category, parentId);
        }

        if ((nameChanged || parentChanged) && hasSiblingWithName(name, parentId, id)) {
            throw new IllegalArgumentException("A sibling category with name '" + name + "' already exists");
        }

        category.setName(name);
        category.setParentId(parentId);
        category.setComment(comment);
        category.setUpdatedAt(LocalDateTime.now());

        persistence.save(category);

        activityLogger.log(ActivityAction.UPDATE, EntityType.CATEGORY, id,
                "Updated category: " + name);

        log.info("Updated category {}", id);
        return category;
    }

    private void validateNewParent(Category category, Long parentId) {
        if (parentId == null) return;

        if (persistence.findCategory(parentId) == null) {
            throw new IllegalArgumentException("Parent category not found: " + parentId);
        }

        Long currentId = parentId;
        while (currentId != null) {
            if (category.getId().equals(currentId)) {
                throw new IllegalArgumentException("A category cannot be moved under itself or its descendant");
            }
            Category ancestor = persistence.findCategory(currentId);
            currentId = ancestor == null ? null : ancestor.getParentId();
        }

        if (calculateDepth(parentId) + calculateSubtreeHeight(category.getId()) > MAX_DEPTH) {
            throw new IllegalArgumentException("Maximum category depth (" + MAX_DEPTH + ") exceeded");
        }
    }

    private int calculateSubtreeHeight(Long categoryId) {
        return 1 + getChildCategories(categoryId).stream()
                .mapToInt(child -> calculateSubtreeHeight(child.getId()))
                .max()
                .orElse(0);
    }

    public void deleteCategory(Long id, Long reassignToId) {
        deleteCategory(id, reassignToId, true);
    }

    public void deleteCategory(Long id, Long reassignToId, boolean moveChildrenToParent) {
        Category category = persistence.findCategory(id);
        if (category == null) {
            throw new IllegalArgumentException("Category not found: " + id);
        }

        List<Category> children = getChildCategories(id);
        Set<Long> categoriesToDelete = new HashSet<>();
        categoriesToDelete.add(id);
        if (moveChildrenToParent) {
            for (Category child : children) {
                child.setParentId(category.getParentId());
                persistence.save(child);
            }
        } else {
            collectDescendantIds(id, categoriesToDelete);
        }

        persistence.root().getTransactions().stream()
                .filter(t -> categoriesToDelete.contains(t.getCategoryId()))
                .forEach(t -> {
                    t.setCategoryId(reassignToId);
                    persistence.save(t);
                });

        persistence.root().getCategories().removeIf(candidate -> categoriesToDelete.contains(candidate.getId()));
        persistence.save(persistence.root().getCategories());

        activityLogger.log(ActivityAction.DELETE, EntityType.CATEGORY, id,
                "Deleted category: " + category.getName());

        log.info("Deleted category {} and reassigned transactions to {}", id, reassignToId);
    }

    private void collectDescendantIds(Long parentId, Set<Long> descendantIds) {
        for (Category child : getChildCategories(parentId)) {
            descendantIds.add(child.getId());
            collectDescendantIds(child.getId(), descendantIds);
        }
    }

    public List<Transaction> getTransactionsInCategory(Long categoryId) {
        return persistence.root().getTransactions().stream()
                .filter(t -> categoryId.equals(t.getCategoryId()))
                .toList();
    }

    public List<Transaction> getTransactionsInCategoryAndDescendants(Long categoryId) {
        Set<Long> categoryIds = new HashSet<>();
        categoryIds.add(categoryId);
        collectDescendantIds(categoryId, categoryIds);

        return persistence.root().getTransactions().stream()
                .filter(transaction -> categoryIds.contains(transaction.getCategoryId()))
                .toList();
    }
}
