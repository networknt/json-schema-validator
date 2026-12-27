package com.networknt.schema.keyword;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Predicate;

import com.networknt.schema.ExecutionConfig;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaException;

/** Determines whether an active execution policy forbids a missing property. */
final class RequiredPropertyPolicy {
    private RequiredPropertyPolicy() {
    }

    static boolean excludes(ExecutionContext context, Schema schema, String name) {
        ExecutionConfig config = context.getExecutionConfig();
        if (!Boolean.TRUE.equals(config.getReadOnly()) && !Boolean.TRUE.equals(config.getWriteOnly())) {
            return false;
        }
        return anyMatch(objectSchemas(context, schema), validator -> {
            if (validator instanceof PropertiesValidator) {
                Schema property = ((PropertiesValidator) validator).getSchemas().get(name);
                if (property != null) {
                    ArrayDeque<Schema> pending = new ArrayDeque<>();
                    pending.add(property);
                    return anyMatch(pending, keyword -> isRestricted(keyword, config));
                }
            }
            return false;
        });
    }

    private static boolean isRestricted(KeywordValidator validator, ExecutionConfig config) {
        return (validator instanceof ReadOnlyValidator && ((ReadOnlyValidator) validator).isRestricted(config))
                || (validator instanceof WriteOnlyValidator && ((WriteOnlyValidator) validator).isRestricted(config));
    }

    // Include each active branch and its enclosing object schemas. Following only
    // the outermost schema would lose restrictions declared inside a selected branch.
    private static ArrayDeque<Schema> objectSchemas(ExecutionContext context, Schema current) {
        ArrayDeque<Schema> pending = new ArrayDeque<>();
        pending.add(current);
        Iterator<Schema> schemas = context.getEvaluationSchema().descendingIterator();
        Iterator<Object> keywords = context.getEvaluationSchemaPath().descendingIterator();
        if (schemas.hasNext() && keywords.hasNext()) {
            schemas.next();
            keywords.next(); // The current required/dependency keyword.
            while (schemas.hasNext() && keywords.hasNext()) {
                Schema parent = schemas.next();
                if (!inheritsOuterPolicy(keywords.next(), parent, current)) {
                    break;
                }
                pending.add(parent);
                current = parent;
            }
        }
        return pending;
    }

    private static boolean inheritsOuterPolicy(Object keyword, Schema parent, Schema child) {
        // IfValidator evaluates all three schemas under "if". Inherit for then and
        // else, but let the condition itself test actual presence, just like not.
        if ("if".equals(keyword)) {
            return parent.getSchemaNode().get("if") != child.getSchemaNode();
        }
        // oneOf counts matching branches. An outer exemption could make a second branch match.
        return "$ref".equals(keyword) || "allOf".equals(keyword) || "anyOf".equals(keyword)
                || "dependentSchemas".equals(keyword) || "dependencies".equals(keyword);
    }

    // Descend only through unconditional applicators, never into sibling alternatives.
    private static boolean anyMatch(ArrayDeque<Schema> pending, Predicate<KeywordValidator> matches) {
        Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        while (!pending.isEmpty()) {
            Schema schema = pending.removeFirst();
            if (!visited.add(schema)) {
                continue;
            }
            for (KeywordValidator validator : schema.getValidators()) {
                if (matches.test(validator)) {
                    return true;
                }
                if (validator instanceof AllOfValidator) {
                    pending.addAll(((AllOfValidator) validator).getSchemas());
                } else if (validator instanceof RefValidator) {
                    Schema target = resolveForLookup((RefValidator) validator);
                    if (target != null) {
                        pending.add(target);
                    }
                }
            }
        }
        return false;
    }

    private static Schema resolveForLookup(RefValidator ref) {
        try {
            return ref.getSchemaRef().getSchema();
        } catch (SchemaException unavailable) {
            // An unresolved reference cannot establish an exemption. Actual validation
            // of a supplied property still reports the original resolution failure.
            if (ref.getParentSchema().getSchemaContext().getSchemaRegistryConfig().isPreloadSchema()) {
                throw unavailable;
            }
            return null;
        }
    }
}
