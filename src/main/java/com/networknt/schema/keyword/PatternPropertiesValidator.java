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

import tools.jackson.databind.JsonNode;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaException;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.regex.RegularExpression;
import java.util.*;
import java.util.Map.Entry;

/**
 * {@link KeywordValidator} for patternProperties.
 */
public class PatternPropertiesValidator extends BaseKeywordValidator {
    public static final String PROPERTY = "patternProperties";
    private final Map<String, RegularExpression> patterns = new LinkedHashMap<>();
    private final Map<String, Schema> schemas = new LinkedHashMap<>();

    public PatternPropertiesValidator(SchemaLocation schemaLocation, JsonNode schemaNode, Schema parentSchema,
                                      SchemaContext schemaContext) {
        super(KeywordType.PATTERN_PROPERTIES, schemaNode, schemaLocation, parentSchema, schemaContext);
        if (!schemaNode.isObject()) {
            throw new SchemaException("patternProperties must be an object node");
        }
        Iterator<String> names = schemaNode.propertyNames().iterator();
        while (names.hasNext()) {
            String name = names.next();
            patterns.put(name, RegularExpression.compile(name, schemaContext));
            schemas.put(name, schemaContext.newSchema(schemaLocation.append(name), 
                    schemaNode.get(name), parentSchema));
        }
    }

    @Override
    public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation) {
        evaluate(executionContext, node, rootNode, instanceLocation, false, true);
    }

    @Override
    public void walk(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation,
            boolean shouldValidateSchema) {
        evaluate(executionContext, node, rootNode, instanceLocation, true, shouldValidateSchema);
    }

    private void evaluate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation,
            boolean walk, boolean shouldValidateSchema) {
        if (node == null || !node.isObject()) {
            return;
        }
        Set<String> matchedInstancePropertyNames = null;
        boolean collectAnnotations = shouldValidateSchema
                && (hasUnevaluatedPropertiesInEvaluationPath(executionContext) || collectAnnotations(executionContext));
        // A child listener can add properties to the object being walked.
        Set<Entry<String, JsonNode>> fields = node.properties();
        for (Entry<String, JsonNode> field : walk ? new ArrayList<>(fields) : fields) {
            String name = field.getKey();
            JsonNode n = field.getValue();
            for (Map.Entry<String, Schema> entry : schemas.entrySet()) {
                String regex = entry.getKey();
                if (executionContext.matchesRegex(patterns.get(regex), regex, name, this.schemaLocation,
                        instanceLocation)) {
                    NodePath path = instanceLocation.append(name);
                    int currentErrors = collectAnnotations ? executionContext.getErrors().size() : 0;
                    Schema schema = entry.getValue();
                    executionContext.evaluationPathAddLast(regex);
                    try {
                        if (walk) {
                            schema.walk(executionContext, n, rootNode, path, shouldValidateSchema);
                        } else {
                            schema.validate(executionContext, n, rootNode, path);
                        }
                    } finally {
                        executionContext.evaluationPathRemoveLast();
                    }
                    if (collectAnnotations && currentErrors == executionContext.getErrors().size()) {
                        if (matchedInstancePropertyNames == null) {
                            matchedInstancePropertyNames = new LinkedHashSet<>();
                        }
                        matchedInstancePropertyNames.add(name);
                    }
                }
            }
        }
        if (collectAnnotations) {
            executionContext.getAnnotations()
                    .put(Annotation.builder().instanceLocation(instanceLocation)
                            .evaluationPath(executionContext.getEvaluationPath()).schemaLocation(this.schemaLocation)
                            .keyword(getKeyword())
                            .value(matchedInstancePropertyNames != null ? matchedInstancePropertyNames
                                    : Collections.emptySet())
                            .build());
        }
    }
    
    @Override
    public void preloadSchema() {
        preloadSchemas(schemas.values());
    }
}
