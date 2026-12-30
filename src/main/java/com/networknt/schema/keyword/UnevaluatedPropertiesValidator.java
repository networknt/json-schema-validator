/*
 * Copyright (c) 2016 Network New Technologies Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.networknt.schema.keyword;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import tools.jackson.databind.JsonNode;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.path.NodePath;

/**
 * {@link KeywordValidator} for unevaluatedProperties.
 */
public class UnevaluatedPropertiesValidator extends BaseKeywordValidator {
    private final Schema schema;

    public UnevaluatedPropertiesValidator(SchemaLocation schemaLocation, JsonNode schemaNode, Schema parentSchema, SchemaContext schemaContext) {
        super(KeywordType.UNEVALUATED_PROPERTIES, schemaNode, schemaLocation, parentSchema, schemaContext);

        if (schemaNode.isObject() || schemaNode.isBoolean()) {
            this.schema = schemaContext.newSchema(schemaLocation, schemaNode, parentSchema);
        } else {
            throw new IllegalArgumentException("The value of 'unevaluatedProperties' MUST be a valid JSON Schema.");
        }
    }

    @Override
    public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation) {
        evaluate(executionContext, node, rootNode, instanceLocation, false);
    }

    @Override
    public void walk(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation,
            boolean shouldValidateSchema) {
        // The set of unevaluated properties depends on successful validation annotations.
        if (shouldValidateSchema && node != null) {
            evaluate(executionContext, node, rootNode, instanceLocation, true);
        }
    }

    private void evaluate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation, boolean walk) {
        if (!node.isObject()) {
            return;
        }

        
        // Get all the valid adjacent annotations
        Predicate<Annotation> validEvaluationPathFilter = a -> a.isValid();
        //Predicate<Annotation> validEvaluationPathFilter = a -> executionContext.getInstanceResults().isValid(instanceLocation, a.getEvaluationPath());

        // An annotation collected from a schema node may share a name with a keyword this
        // validator consumes. It reports the raw schema value, not the evaluation result, so it
        // must not count as an evaluated-properties annotation. This covers unknown keywords,
        // document-container root fields, keywords a dialect registers as annotation keywords,
        // and readOnly/writeOnly.
        Predicate<Annotation> schemaNodeAnnotationFilter = a -> !a.isSchemaNodeAnnotation();

        Predicate<Annotation> adjacentEvaluationPathFilter = a -> a.getEvaluationPath()
                .startsWith(executionContext.getEvaluationPath().getParent());

        List<Annotation> instanceLocationAnnotations = executionContext.getAnnotations().asMap()
                .getOrDefault(instanceLocation, Collections.emptyList());

        Set<String> evaluatedProperties = new LinkedHashSet<>(); // The properties that unevaluatedProperties schema
        Set<String> existingEvaluatedProperties = new LinkedHashSet<>();
        // Get all the "properties" for the instanceLocation
        List<Annotation> properties = instanceLocationAnnotations.stream()
                .filter(a -> "properties".equals(a.getKeyword())).filter(schemaNodeAnnotationFilter)
                .filter(adjacentEvaluationPathFilter)
                .filter(validEvaluationPathFilter).collect(Collectors.toList());
        for (Annotation annotation : properties) {
            if (annotation.getValue() instanceof Set) {
                Set<String> p = annotation.getValue();
                existingEvaluatedProperties.addAll(p);
            }
        }

        // Get all the "patternProperties" for the instanceLocation
        List<Annotation> patternProperties = instanceLocationAnnotations.stream()
                .filter(a -> "patternProperties".equals(a.getKeyword())).filter(schemaNodeAnnotationFilter)
                .filter(adjacentEvaluationPathFilter)
                .filter(validEvaluationPathFilter).collect(Collectors.toList());
        for (Annotation annotation : patternProperties) {
            if (annotation.getValue() instanceof Set) {
                Set<String> p = annotation.getValue();
                existingEvaluatedProperties.addAll(p);
            }
        }

        // Get all the "patternProperties" for the instanceLocation
        List<Annotation> additionalProperties = instanceLocationAnnotations.stream()
                .filter(a -> "additionalProperties".equals(a.getKeyword())).filter(schemaNodeAnnotationFilter)
                .filter(adjacentEvaluationPathFilter)
                .filter(validEvaluationPathFilter).collect(Collectors.toList());
        for (Annotation annotation : additionalProperties) {
            if (annotation.getValue() instanceof Set) {
                Set<String> p = annotation.getValue();
                existingEvaluatedProperties.addAll(p);
            }
        }

        // Get all the "unevaluatedProperties" for the instanceLocation
        List<Annotation> unevaluatedProperties = instanceLocationAnnotations.stream()
                .filter(a -> "unevaluatedProperties".equals(a.getKeyword())).filter(schemaNodeAnnotationFilter)
                .filter(adjacentEvaluationPathFilter)
                .filter(validEvaluationPathFilter).collect(Collectors.toList());
        for (Annotation annotation : unevaluatedProperties) {
            if (annotation.getValue() instanceof Set) {
                Set<String> p = annotation.getValue();
                existingEvaluatedProperties.addAll(p);
            }
        }

        // Only child walks can invoke listeners that modify the object.
        boolean rejectUnevaluated = this.schemaNode.isBoolean() && !this.schemaNode.booleanValue();
        Set<Entry<String, JsonNode>> fields = node.properties();
        for (Entry<String, JsonNode> field : walk && !rejectUnevaluated ? new ArrayList<>(fields) : fields) {
            String fieldName = field.getKey();
            if (!existingEvaluatedProperties.contains(fieldName)) {
                evaluatedProperties.add(fieldName);
                if (rejectUnevaluated) {
                    // All fails as "unevaluatedProperties: false"
                    executionContext.addError(error().instanceNode(node).instanceLocation(instanceLocation).property(fieldName)
                            .evaluationPath(executionContext.getEvaluationPath()).arguments(fieldName).locale(executionContext.getExecutionConfig().getLocale())
                            .build());
                } else {
                    // Schema errors will be reported as is
                    NodePath path = instanceLocation.append(fieldName);
                    if (walk) {
                        this.schema.walk(executionContext, field.getValue(), rootNode, path, true);
                    } else {
                        this.schema.validate(executionContext, field.getValue(), rootNode, path);
                    }
                }
            }
        }
        executionContext.getAnnotations()
                .put(Annotation.builder().instanceLocation(instanceLocation).evaluationPath(executionContext.getEvaluationPath())
                        .schemaLocation(this.schemaLocation).keyword(getKeyword()).value(evaluatedProperties).build());

        return;
    }
}
