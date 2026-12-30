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
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;
import com.networknt.schema.Error;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.FailFastAssertionException;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRef;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.utils.SchemaRefs;
import com.networknt.schema.walk.ItemWalkHandler;
import com.networknt.schema.walk.WalkHandler;

/**
 * {@link KeywordValidator} for items Draft 4 to Draft 2019-09.
 */
public class ItemsLegacyValidator extends BaseKeywordValidator {
    private static final String PROPERTY_ADDITIONAL_ITEMS = "additionalItems";

    private final Schema schema;
    private final List<Schema> tupleSchema;
    private final Boolean additionalItems;
    private final Schema additionalSchema;
    private final Schema booleanAdditionalSchema;

    private final SchemaLocation additionalItemsSchemaLocation;
    private final JsonNode additionalItemsSchemaNode;

    public ItemsLegacyValidator(SchemaLocation schemaLocation, JsonNode schemaNode, Schema parentSchema, SchemaContext schemaContext) {
        super(KeywordType.ITEMS_LEGACY, schemaNode, schemaLocation, parentSchema, schemaContext);

        Boolean additionalItems = null;

        Schema foundSchema = null;
        Schema foundAdditionalSchema = null;
        JsonNode additionalItemsSchemaNode = null;

        if (schemaNode.isObject() || schemaNode.isBoolean()) {
            foundSchema = schemaContext.newSchema(schemaLocation, schemaNode, parentSchema);
            this.tupleSchema = Collections.emptyList();
        } else {
            int i = 0;
            this.tupleSchema = new ArrayList<>(schemaNode.size());
            for (JsonNode s : schemaNode) {
                this.tupleSchema.add(schemaContext.newSchema(schemaLocation.append(i),
                        s, parentSchema));
                i++;
            }

            JsonNode addItemNode = getParentSchema().getSchemaNode().get(PROPERTY_ADDITIONAL_ITEMS);
            if (addItemNode != null) {
                additionalItemsSchemaNode = addItemNode;
                if (addItemNode.isBoolean()) {
                    additionalItems = addItemNode.asBoolean();
                } else if (addItemNode.isObject()) {
                    foundAdditionalSchema = schemaContext.newSchema(
                            parentSchema.getSchemaLocation().append(PROPERTY_ADDITIONAL_ITEMS),
                            addItemNode, parentSchema);
                }
            }
        }
        this.additionalItems = additionalItems;
        this.schema = foundSchema;
        this.additionalSchema = foundAdditionalSchema;
        this.additionalItemsSchemaLocation = parentSchema.getSchemaLocation().append(PROPERTY_ADDITIONAL_ITEMS);
        this.additionalItemsSchemaNode = additionalItemsSchemaNode;
        this.booleanAdditionalSchema = additionalItems == null ? null
                : schemaContext.newSchema(this.additionalItemsSchemaLocation,
                        additionalItemsWalkSchemaNode(schemaContext, additionalItemsSchemaNode), parentSchema);
    }

    private static JsonNode additionalItemsWalkSchemaNode(SchemaContext schemaContext, JsonNode booleanNode) {
        SpecificationVersion version = schemaContext.getDialect().getSpecificationVersion();
        if (version != null && version.getOrder() >= SpecificationVersion.DRAFT_6.getOrder()
                && schemaContext.getDialect().getKeywords().containsKey(booleanNode.asString())) {
            return booleanNode;
        }
        // Draft 4 and unversioned dialects do not support standalone boolean schemas.
        // A custom dialect may also omit boolean or not keywords. Use an object
        // listener schema without introducing unknown keywords; the actual boolean
        // additionalItems assertion is enforced by this validator.
        ObjectNode equivalent = JsonNodeFactory.instance.objectNode();
        if (!booleanNode.booleanValue() && schemaContext.getDialect().getKeywords().containsKey("not")) {
            equivalent.set("not", JsonNodeFactory.instance.objectNode());
        }
        return equivalent;
    }

    @Override
    public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation) {
        if (node.isArray()) {
            validateItems(executionContext, node, rootNode, instanceLocation);
        } else if (LooseArraySupport.applies(node, this.parentSchema, this.schemaContext, executionContext)) {
            executionContext.withSingletonArray(this.parentSchema, node, rootNode, instanceLocation,
                    () -> validateItems(executionContext, node, rootNode, instanceLocation));
        }
    }

    private void validateItems(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation) {
        boolean collectAnnotations = hasUnevaluatedItemsInEvaluationPath(executionContext);

        // Add items annotation
        if (collectAnnotations || collectAnnotations(executionContext)) {
            if (this.schema != null) {
                // Applies to all
                executionContext.getAnnotations()
                        .put(Annotation.builder().instanceLocation(instanceLocation)
                                .evaluationPath(executionContext.getEvaluationPath()).schemaLocation(this.schemaLocation)
                                .keyword(getKeyword()).value(true).build());
            } else if (this.tupleSchema != null) {
                // Tuples
                int items = node.isArray() ? node.size() : 1;
                int schemas = this.tupleSchema.size();
                if (items > schemas) {
                    // More items than schemas so the keyword only applied to the number of schemas
                    executionContext.getAnnotations()
                            .put(Annotation.builder().instanceLocation(instanceLocation)
                                    .evaluationPath(executionContext.getEvaluationPath()).schemaLocation(this.schemaLocation)
                                    .keyword(getKeyword()).value(schemas).build());
                } else {
                    // Applies to all
                    executionContext.getAnnotations()
                            .put(Annotation.builder().instanceLocation(instanceLocation)
                                    .evaluationPath(executionContext.getEvaluationPath()).schemaLocation(this.schemaLocation)
                                    .keyword(getKeyword()).value(true).build());
                }
            }
        }

        boolean hasAdditionalItem = false;
        if (node.isArray()) {
            int i = 0;
            for (JsonNode n : node) {
                if (doValidate(executionContext, i, n, node, rootNode, instanceLocation)) {
                    hasAdditionalItem = true;
                }
                i++;
            }
        } else {
            if (doValidate(executionContext, 0, node, node, rootNode, instanceLocation)) {
                hasAdditionalItem = true;
            }
        }

        if (hasAdditionalItem) {
            addAdditionalItemsAnnotation(executionContext, instanceLocation, collectAnnotations);
        }
    }

    private void addAdditionalItemsAnnotation(ExecutionContext executionContext, NodePath instanceLocation,
            boolean collectAnnotations) {
        if (collectAnnotations || collectAnnotations(executionContext, PROPERTY_ADDITIONAL_ITEMS)) {
            executionContext.evaluationPathRemoveLast(); // remove items
            executionContext.evaluationPathAddLast(PROPERTY_ADDITIONAL_ITEMS);
            try {
                executionContext.getAnnotations()
                        .put(Annotation.builder().instanceLocation(instanceLocation)
                                .evaluationPath(executionContext.getEvaluationPath())
                                .schemaLocation(this.additionalItemsSchemaLocation)
                                .keyword(PROPERTY_ADDITIONAL_ITEMS).value(true).build());
            } finally {
                executionContext.evaluationPathRemoveLast();
                executionContext.evaluationPathAddLast("items");
            }
        }
    }

    private boolean doValidate(ExecutionContext executionContext, int i, JsonNode node,
            JsonNode container, JsonNode rootNode, NodePath instanceLocation) {
        boolean isAdditionalItem = false;
        NodePath path = instanceLocation.append(i);

        if (this.schema != null) {
            // validate with item schema (the whole array has the same item
            // schema)
            this.schema.validate(executionContext, node, rootNode, path);
        } else if (this.tupleSchema != null) {
            if (i < this.tupleSchema.size()) {
                // validate against tuple schema
                executionContext.evaluationPathAddLast(i);
                try {
                    this.tupleSchema.get(i).validate(executionContext, node, rootNode, path);
                } finally {
                    executionContext.evaluationPathRemoveLast();
                }
                
            } else {
                if ((this.additionalItems != null && this.additionalItems) || this.additionalSchema != null) {
                    isAdditionalItem = true;
                }

                if (this.additionalSchema != null) {
                    // validate against additional item schema
                    executionContext.evaluationPathRemoveLast(); // remove items
                    executionContext.evaluationPathAddLast("additionalItems");
                    try {
                        this.additionalSchema.validate(executionContext, node, rootNode, path);
                    } finally {
                        executionContext.evaluationPathRemoveLast();
                        executionContext.evaluationPathAddLast("items");
                    }
                } else if (this.additionalItems != null) {
                    if (!this.additionalItems) {
                        // no additional item allowed, return error
                        executionContext.evaluationPathRemoveLast(); // remove items
                        executionContext.evaluationPathAddLast("additionalItems");
                        try  {
                            addAdditionalItemsError(executionContext, container, instanceLocation, i);
                        } finally {
                            executionContext.evaluationPathRemoveLast();
                            executionContext.evaluationPathAddLast("items");
                        }
                    }
                }
            }
        }
        return isAdditionalItem;
    }

    private void addAdditionalItemsError(ExecutionContext executionContext, JsonNode container,
            NodePath instanceLocation, int index) {
        executionContext.addError(error().instanceNode(container).instanceLocation(instanceLocation)
                .keyword(PROPERTY_ADDITIONAL_ITEMS).messageKey(PROPERTY_ADDITIONAL_ITEMS)
                .evaluationPath(executionContext.getEvaluationPath())
                .schemaLocation(this.additionalItemsSchemaLocation).schemaNode(this.additionalItemsSchemaNode)
                .locale(executionContext.getExecutionConfig().getLocale()).index(index).arguments(index).build());
    }

    @Override
    public void walk(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation, boolean shouldValidateSchema) {
        if (shouldValidateSchema
                && LooseArraySupport.applies(node, this.parentSchema, this.schemaContext, executionContext)) {
            executionContext.withSingletonArray(this.parentSchema, node, rootNode, instanceLocation,
                    () -> walkItems(executionContext, node, rootNode, instanceLocation, true, true));
        } else {
            walkItems(executionContext, node, rootNode, instanceLocation, shouldValidateSchema, false);
        }
    }

    private void walkItems(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation, boolean shouldValidateSchema, boolean singleton) {
        boolean collectAnnotations = hasUnevaluatedItemsInEvaluationPath(executionContext);

        // Add items annotation
        if (node != null && (node.isArray() || singleton)
                && (collectAnnotations || collectAnnotations(executionContext))) {
            if (this.schema != null) {
                // Applies to all
                executionContext.getAnnotations()
                        .put(Annotation.builder().instanceLocation(instanceLocation)
                                .evaluationPath(executionContext.getEvaluationPath()).schemaLocation(this.schemaLocation)
                                .keyword(getKeyword()).value(true).build());
            } else if (this.tupleSchema != null) {
                // Tuples
                int items = singleton ? 1 : node.size();
                int schemas = this.tupleSchema.size();
                if (items > schemas) {
                    // More items than schemas so the keyword only applied to the number of schemas
                    executionContext.getAnnotations()
                            .put(Annotation.builder().instanceLocation(instanceLocation)
                                    .evaluationPath(executionContext.getEvaluationPath()).schemaLocation(this.schemaLocation)
                                    .keyword(getKeyword()).value(schemas).build());
                } else {
                    // Applies to all
                    executionContext.getAnnotations()
                            .put(Annotation.builder().instanceLocation(instanceLocation)
                                    .evaluationPath(executionContext.getEvaluationPath()).schemaLocation(this.schemaLocation)
                                    .keyword(getKeyword()).value(true).build());
                }
            }
        }

        if (this.schema != null) {
            // Walk the schema.
            if (node instanceof ArrayNode) {
                int count = Math.max(1, node.size());
                ArrayNode arrayNode = (ArrayNode) node;
                JsonNode defaultNode = null;
                if (executionContext.getApplyDefaultsStrategy(rootNode, instanceLocation).shouldApplyArrayDefaults()) {
                    defaultNode = getDefaultNode(this.schema, executionContext);
                }
                for (int i = 0; i < count; i++) {
                    JsonNode n = arrayNode.get(i);
                    if (n != null) {
                        if (n.isNull() && defaultNode != null) {
                            n = defaultNode.deepCopy();
                            arrayNode.set(i, n);
                        }
                    }
                    walkSchema(executionContext, this.schema, n, rootNode, instanceLocation.append(i), shouldValidateSchema, KeywordType.ITEMS_LEGACY.getValue());
                }
            } else {
                walkSchema(executionContext, this.schema, singleton ? node : null, rootNode, instanceLocation.append(0), shouldValidateSchema, KeywordType.ITEMS_LEGACY.getValue());
            }
        }
        else if (this.tupleSchema != null) {
            int prefixItems = this.tupleSchema.size();
            for (int i = 0; i < prefixItems; i++) {
                // walk tuple schema
                if (node instanceof ArrayNode) {
                    ArrayNode arrayNode = (ArrayNode) node;
                    JsonNode defaultNode = null;
                    JsonNode n = arrayNode.get(i);
                    if (executionContext.getApplyDefaultsStrategy(rootNode, instanceLocation).shouldApplyArrayDefaults()) {
                        defaultNode = getDefaultNode(this.tupleSchema.get(i), executionContext);
                    }
                    if (n != null) {
                        if (n.isNull() && defaultNode != null) {
                            n = defaultNode.deepCopy();
                            arrayNode.set(i, n);
                        }
                    }
                    executionContext.evaluationPathAddLast(i);
                    try {
                        walkSchema(executionContext, this.tupleSchema.get(i), n, rootNode, instanceLocation.append(i),
                                shouldValidateSchema, KeywordType.ITEMS_LEGACY.getValue());
                    } finally {
                        executionContext.evaluationPathRemoveLast();
                    }
                } else {
                    executionContext.evaluationPathAddLast(i);
                    try {
                        walkSchema(executionContext, this.tupleSchema.get(i), singleton && i == 0 ? node : null, rootNode,
                                instanceLocation.append(i), shouldValidateSchema, KeywordType.ITEMS_LEGACY.getValue());
                    } finally {
                        executionContext.evaluationPathRemoveLast();
                    }
                }
            }
            boolean hasAdditionalItem = false;
            if (this.additionalSchema != null) {
                int size = singleton ? 1 : node != null && node.isArray() ? node.size() : 0;
                int additionalItems = Math.max(1, size - prefixItems);
                for (int x = 0; x < additionalItems; x++) {
                    int i = x + prefixItems;
                    // walk additional item schema
                    if (node instanceof ArrayNode) {
                        ArrayNode arrayNode = (ArrayNode) node;
                        JsonNode defaultNode = null;
                        JsonNode n = arrayNode.get(i);
                        if (executionContext.getApplyDefaultsStrategy(rootNode, instanceLocation).shouldApplyArrayDefaults()) {
                            defaultNode = getDefaultNode(this.additionalSchema, executionContext);
                        }
                        if (n != null) {
                            if (n.isNull() && defaultNode != null) {
                                n = defaultNode.deepCopy();
                                arrayNode.set(i, n);
                            }
                        }
                        walkSchema(executionContext, this.additionalSchema, n, rootNode, instanceLocation.append(i),
                                shouldValidateSchema, PROPERTY_ADDITIONAL_ITEMS);
                        if (n != null) {
                            hasAdditionalItem = true;
                        }
                    } else {
                        JsonNode n = singleton && i == 0 ? node : null;
                        walkSchema(executionContext, this.additionalSchema, n, rootNode, instanceLocation.append(i),
                                shouldValidateSchema, PROPERTY_ADDITIONAL_ITEMS);
                        if (n != null) {
                            hasAdditionalItem = true;
                        }
                    }
                }

            } else if (shouldValidateSchema && this.additionalItems != null) {
                int size = singleton ? 1 : node != null && node.isArray() ? node.size() : 0;
                for (int i = prefixItems; i < size; i++) {
                    int index = i;
                    JsonNode item = singleton ? node : node.get(i);
                    walkSchema(executionContext, this.booleanAdditionalSchema, item, rootNode,
                            instanceLocation.append(i), PROPERTY_ADDITIONAL_ITEMS, () -> {
                                if (!this.additionalItems) {
                                    addAdditionalItemsError(executionContext, node, instanceLocation, index);
                                }
                            });
                    if (this.additionalItems) {
                        hasAdditionalItem = true;
                    }
                }
            }
            if (hasAdditionalItem) {
                addAdditionalItemsAnnotation(executionContext, instanceLocation, collectAnnotations);
            }
        }
    }

    private static JsonNode getDefaultNode(Schema schema, ExecutionContext executionContext) {
        JsonNode result = schema.getSchemaNode().get("default");
        if (result == null) {
            SchemaRef schemaRef = SchemaRefs.from(schema, executionContext);
            if (schemaRef != null) {
                result = getDefaultNode(schemaRef.getSchema(), executionContext);
            }
        }
        return result;
    }

    private void walkSchema(ExecutionContext executionContext, Schema walkSchema, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation, boolean shouldValidateSchema, String keyword) {
        walkSchema(executionContext, walkSchema, node, rootNode, instanceLocation, keyword,
                () -> walkSchema.walk(executionContext, node, rootNode, instanceLocation, shouldValidateSchema));
    }

    private void walkSchema(ExecutionContext executionContext, Schema walkSchema, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation, String keyword, Runnable action) {
        boolean additionalItems = "additionalItems".equals(keyword);
        if (additionalItems) {
            executionContext.evaluationPathRemoveLast(); // remove items
            executionContext.evaluationPathAddLast(keyword);
        }
        try {
            WalkHandler handler = ItemWalkHandler.forItem(executionContext.getWalkConfig().getItemWalkHandler());
            int currentErrors = executionContext.getErrors().size();
            List<Error> itemErrors;
            FailFastAssertionException failure = null;
            try {
                boolean executeWalk = handler.preWalk(executionContext, keyword, node, rootNode, instanceLocation,
                        walkSchema, this);
                currentErrors = executionContext.getErrors().size();
                if (executeWalk) {
                    action.run();
                }
                itemErrors = executionContext.getErrorsSince(currentErrors);
            } catch (FailFastAssertionException e) {
                // A listener or the child schema may stop validation at the first assertion.
                failure = e;
                itemErrors = executionContext.getErrorsSince(currentErrors);
                if (!itemErrors.contains(e.getError())) {
                    // Preserve the failure even if a nested evaluation restored its error list.
                    itemErrors = new ArrayList<>(itemErrors);
                    itemErrors.add(e.getError());
                }
            }
            try {
                handler.postWalk(executionContext, keyword, node, rootNode, instanceLocation, walkSchema, this, itemErrors);
            } catch (FailFastAssertionException e) {
                if (failure == null) {
                    throw e;
                }
                if (failure != e) {
                    failure.addSuppressed(e);
                }
            }
            if (failure != null) {
                throw failure;
            }
        } finally {
            if (additionalItems) {
                executionContext.evaluationPathRemoveLast();
                executionContext.evaluationPathAddLast("items");
            }
        }
    }

    public List<Schema> getTupleSchema() {
        return this.tupleSchema;
    }

    public Schema getSchema() {
        return this.schema;
    }
    
    @Override
    public void preloadSchema() {
        if (null != this.schema) {
            this.schema.initializeValidators();
        }
        preloadSchemas(this.tupleSchema);
        if (null != this.additionalSchema) {
            this.additionalSchema.initializeValidators();
        }
    }
}