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
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.regex.RegularExpression;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

/**
 * {@link KeywordValidator} for additionalProperties.
 */
public class AdditionalPropertiesValidator extends BaseKeywordValidator {
    private final boolean allowAdditionalProperties;
    private final Schema additionalPropertiesSchema;
    private final Set<String> allowedProperties;
    private final Map<String, RegularExpression> patternProperties;

    public AdditionalPropertiesValidator(SchemaLocation schemaLocation, JsonNode schemaNode, Schema parentSchema,
                                         SchemaContext schemaContext) {
        super(KeywordType.ADDITIONAL_PROPERTIES, schemaNode, schemaLocation, parentSchema, schemaContext);
        if (schemaNode.isBoolean()) {
            allowAdditionalProperties = schemaNode.booleanValue();
            additionalPropertiesSchema = null;
        } else if (schemaNode.isObject()) {
            allowAdditionalProperties = true;
            additionalPropertiesSchema = schemaContext.newSchema(schemaLocation, schemaNode, parentSchema);
        } else {
            allowAdditionalProperties = false;
            additionalPropertiesSchema = null;
        }

        JsonNode propertiesNode = parentSchema.getSchemaNode().get(PropertiesValidator.PROPERTY);
        if (propertiesNode != null) {
            allowedProperties = new HashSet<>();
            for (Iterator<String> it = propertiesNode.propertyNames().iterator(); it.hasNext(); ) {
                allowedProperties.add(it.next());
            }
        } else {
            allowedProperties = Collections.emptySet();
        }

        JsonNode patternPropertiesNode = parentSchema.getSchemaNode().get(PatternPropertiesValidator.PROPERTY);
        if (patternPropertiesNode != null) {
            this.patternProperties = new LinkedHashMap<>();
            for (Iterator<String> it = patternPropertiesNode.propertyNames().iterator(); it.hasNext(); ) {
                String regex = it.next();
                patternProperties.put(regex, RegularExpression.compile(regex, schemaContext));
            }
        } else {
            this.patternProperties = Collections.emptyMap();
        }
    }

    @Override
    public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation) {
        validate(executionContext, node, rootNode, instanceLocation, false);
    }

    protected void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation, boolean walk) {
        if (!node.isObject()) {
            // ignore no object
            return;
        }

        Set<String> matchedInstancePropertyNames = null;
        
        boolean collectAnnotations = hasUnevaluatedPropertiesInEvaluationPath(executionContext)
                || collectAnnotations(executionContext);
        // if allowAdditionalProperties is true, add all the properties as evaluated.
        if (allowAdditionalProperties && collectAnnotations) {
            for (Iterator<String> it = node.propertyNames().iterator(); it.hasNext();) {
                if (matchedInstancePropertyNames == null) {
                    matchedInstancePropertyNames = new LinkedHashSet<>();
                }
                String fieldName = it.next();
                matchedInstancePropertyNames.add(fieldName);
            }
        }

        // Child walk listeners can add properties to the object being traversed.
        Collection<Entry<String, JsonNode>> fields = node.properties();
        if (walk && additionalPropertiesSchema != null) {
            fields = new ArrayList<>(fields);
        }
        for (Entry<String, JsonNode> entry : fields) {
            String pname = entry.getKey();
            if (!allowedProperties.contains(pname)
                    && !handledByPatternProperties(executionContext, pname, instanceLocation)) {
                if (!allowAdditionalProperties) {
                    executionContext.addError(error().instanceNode(node).property(pname)
                            .instanceLocation(instanceLocation)
                            .evaluationPath(executionContext.getEvaluationPath())
                            .locale(executionContext.getExecutionConfig().getLocale())
                            .arguments(pname).build());
                } else {
                    if (additionalPropertiesSchema != null) {
                        if (!walk) {
                            additionalPropertiesSchema.validate(executionContext, entry.getValue(), rootNode,
                                    instanceLocation.append(pname));
                        } else {
                            additionalPropertiesSchema.walk(executionContext, entry.getValue(), rootNode,
                                    instanceLocation.append(pname), true);   
                        }
                    }
                }
            }
        }
        if (collectAnnotations) {
            executionContext.getAnnotations().put(Annotation.builder().instanceLocation(instanceLocation)
                    .evaluationPath(executionContext.getEvaluationPath()).schemaLocation(this.schemaLocation).keyword(getKeyword())
                    .value(matchedInstancePropertyNames != null ? matchedInstancePropertyNames : Collections.emptySet())
                    .build());
        }
    }

    @Override
    public void walk(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation, boolean shouldValidateSchema) {
        if (shouldValidateSchema && node != null) {
            validate(executionContext, node, rootNode, instanceLocation, true);
            return;
        }

        if (node == null || !node.isObject()) {
            // ignore no object
            return;
        }

        Collection<String> names = node.propertyNames();
        if (additionalPropertiesSchema != null) {
            names = new ArrayList<>(names);
        }
        for (String pname : names) {
            if (!allowedProperties.contains(pname)
                    && !handledByPatternProperties(executionContext, pname, instanceLocation)) {
                if (allowAdditionalProperties) {
                    if (additionalPropertiesSchema != null) {
                        additionalPropertiesSchema.walk(executionContext, node.get(pname), rootNode,
                                instanceLocation.append(pname), shouldValidateSchema);
                    }
                }
            }
        }
    }

    private boolean handledByPatternProperties(ExecutionContext executionContext, String pname,
            NodePath instanceLocation) {
        for (Entry<String, RegularExpression> pattern : this.patternProperties.entrySet()) {
            // Metered like the patternProperties match itself, including on
            // the walk path where patternProperties may not run first.
            if (executionContext.matchesRegex(pattern.getValue(), pattern.getKey(), pname, this.schemaLocation,
                    instanceLocation)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void preloadSchema() {
        if(additionalPropertiesSchema != null) {
            additionalPropertiesSchema.initializeValidators();
        }
    }
}
