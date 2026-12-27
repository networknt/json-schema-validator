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

/** Determines whether an active execution policy forbids a missing property. */
final class RequiredPropertyPolicy {
    private RequiredPropertyPolicy() {
    }

    static boolean excludes(ExecutionContext context, Schema schema, String name) {
        ExecutionConfig config = context.getExecutionConfig();
        if (!Boolean.TRUE.equals(config.getReadOnly()) && !Boolean.TRUE.equals(config.getWriteOnly())) {
            return false;
        }
        return anyMatch(objectSchema(context, schema), validator -> {
            if (validator instanceof PropertiesValidator) {
                Schema property = ((PropertiesValidator) validator).getSchemas().get(name);
                return property != null && anyMatch(property, keyword -> isRestricted(keyword, config));
            }
            return false;
        });
    }

    private static boolean isRestricted(KeywordValidator validator, ExecutionConfig config) {
        return (validator instanceof ReadOnlyValidator && ((ReadOnlyValidator) validator).isRestricted(config))
                || (validator instanceof WriteOnlyValidator && ((WriteOnlyValidator) validator).isRestricted(config));
    }

    // Follow the actual evaluation path, not lexical parents of a shared $ref target.
    // Stop before moving to another instance or an alternative/conditional branch.
    private static Schema objectSchema(ExecutionContext context, Schema schema) {
        Iterator<Schema> schemas = context.getEvaluationSchema().descendingIterator();
        Iterator<Object> keywords = context.getEvaluationSchemaPath().descendingIterator();
        if (schemas.hasNext() && keywords.hasNext()) {
            schemas.next();
            keywords.next(); // The current required/dependency keyword.
            while (schemas.hasNext() && keywords.hasNext()) {
                Object keyword = keywords.next();
                if (!"allOf".equals(keyword) && !"$ref".equals(keyword)) {
                    break;
                }
                schema = schemas.next();
            }
        }
        return schema;
    }

    // Only unconditional applicators can establish a restriction without a property value.
    // Use compiled validators so dialect rules (including ignored $ref siblings) still apply.
    private static boolean anyMatch(Schema root, Predicate<KeywordValidator> matches) {
        Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Schema> pending = new ArrayDeque<>();
        pending.add(root);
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
                    Schema target = ((RefValidator) validator).getSchemaRef().getSchema();
                    if (target != null) {
                        pending.add(target);
                    }
                }
            }
        }
        return false;
    }
}
