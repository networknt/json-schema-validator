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
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.Error;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.ExecutionContext.DiscriminatorScope;
import com.networknt.schema.FailFastAssertionException;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.SchemaException;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.utils.JsonType;
import com.networknt.schema.utils.TypeFactory;

/**
 * {@link KeywordValidator} for anyOf.
 */
public class AnyOfValidator extends BaseKeywordValidator {
    private final List<Schema> schemas;

    public AnyOfValidator(SchemaLocation schemaLocation, JsonNode schemaNode,
            Schema parentSchema, SchemaContext schemaContext) {
        super(KeywordType.ANY_OF, schemaNode, schemaLocation, parentSchema, schemaContext);
        if (!schemaNode.isArray()) {
            JsonType nodeType = TypeFactory.getValueNodeType(schemaNode, this.schemaContext.getSchemaRegistryConfig());
            throw new SchemaException(error().instanceNode(schemaNode).instanceLocation(schemaLocation.getFragment())
                    .messageKey("type").arguments(nodeType.toString(), "array").build());
        }
        int size = schemaNode.size();
        this.schemas = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            this.schemas.add(schemaContext.newSchema(schemaLocation.append(i),
                    schemaNode.get(i), parentSchema));
        }
    }

    @Override
    public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation) {
        validate(executionContext, node, rootNode, instanceLocation, false);
    }

    protected void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
            NodePath instanceLocation, boolean walk) {
        int numberOfValidSubSchemas = 0;
        List<Error> existingErrors = executionContext.getErrors();
        List<Error> allErrors = null; // Keeps track of all the errors for reporting if in the end none of the schemas
                                      // match
        List<Error> discriminatorErrors = null; // The errors from the sub schema that match the discriminator
        List<Error> subSchemaErrors = new ArrayList<>(); // Temporary errors from each sub schema execution
        // Even when a parent temporarily suspends fail-fast, it only needs the
        // first error from a failed alternative. Only the active flag can stop it.
        boolean firstOnly = executionContext.getExecutionConfig().isFailFast() || executionContext.isFailFast();
        Error firstError = null;
        int schemaIndex = 0;
        try (FailFastScope ignored = new FailFastScope(executionContext, subSchemaErrors)) {
            for (Schema schema : this.schemas) {
                subSchemaErrors.clear(); // Reuse and clear for each run
                executionContext.evaluationPathAddLast(schemaIndex);
                try (DiscriminatorScope scope = executionContext.openDiscriminatorScope(instanceLocation,
                        this.schemaContext.isDiscriminatorKeywordEnabled())) {
                    if (walk) {
                        schema.walk(executionContext, node, rootNode, instanceLocation, true);
                    } else {
                        schema.validate(executionContext, node, rootNode, instanceLocation);
                    }
                } finally {
                    executionContext.evaluationPathRemoveLast();
                }
                schemaIndex++;

                if (subSchemaErrors.isEmpty()) {
                    numberOfValidSubSchemas++;
                    if (!this.schemaContext.isDiscriminatorKeywordEnabled() && canShortCircuit(executionContext)) {
                        return;
                    }
                }

                // A selected branch takes precedence for diagnostics, but a later
                // success can still satisfy anyOf.
                boolean selected = false;
                if (this.schemaContext.isDiscriminatorKeywordEnabled()) {
                    DiscriminatorState discriminator = executionContext.getDiscriminatorMapping().get(instanceLocation);
                    JsonNode refNode = schema.getSchemaNode().get("$ref");
                    selected = discriminator != null && refNode != null && discriminator.matches(refNode.asText());
                }
                // matches() records a mapping even when the branch succeeds.
                if (subSchemaErrors.isEmpty()) {
                    continue;
                }
                if (firstOnly) {
                    if (selected || firstError == null) {
                        firstError = subSchemaErrors.get(0);
                    }
                } else if (selected) {
                    discriminatorErrors = new ArrayList<>();
                    executionContext.mergeErrors(discriminatorErrors, subSchemaErrors);
                    allErrors = null;
                } else if (discriminatorErrors == null) {
                    if (allErrors == null) {
                        allErrors = new ArrayList<>();
                    }
                    executionContext.mergeErrors(allErrors, subSchemaErrors);
                }
            }
        }

        if (this.schemaContext.isDiscriminatorKeywordEnabled()) {
            /*
             * The only case where the discriminator can change the outcome of the result is
             * if the discriminator value does not match an implicit or explicit mapping
             */
            /*
             * If the discriminator value does not match an implicit or explicit mapping, no
             * schema can be determined and validation SHOULD fail. Mapping keys MUST be
             * string values, but tooling MAY convert response values to strings for
             * comparison.
             * 
             * https://spec.openapis.org/oas/v3.1.2#examples-0
             */
            DiscriminatorState state = executionContext.getDiscriminatorMapping().get(instanceLocation);
            if (state != null && !state.hasMatchedSchema() && state.hasDiscriminatingValue()) {
                // The check for state.hasDiscriminatingValue is due to issue 988
                // Note that this is related to the DiscriminatorValidator by default not
                // generating an assertion
                // if the discriminatingValue is not set in the payload
                // Report through the execution context so fail fast and execution
                // contexts that override addError see the error
                executionContext.addError(error().keyword("discriminator").instanceNode(node)
                        .instanceLocation(instanceLocation).evaluationPath(executionContext.getEvaluationPath()).locale(executionContext.getExecutionConfig().getLocale())
                        .messageKey("discriminator.anyOf.no_match_found").arguments(state.getDiscriminatingValue())
                        .build());
            }
        }

        if (numberOfValidSubSchemas == 0) {
            if (firstError != null) {
                // The child already called addError while fail-fast was suspended.
                executionContext.mergeErrors(existingErrors, java.util.Collections.singletonList(firstError));
                if (executionContext.isFailFast()) {
                    throw new FailFastAssertionException(firstError);
                }
            }
            List<Error> branchErrors = discriminatorErrors != null ? discriminatorErrors : allErrors;
            if (branchErrors != null) {
                executionContext.mergeErrors(existingErrors, branchErrors);
            }
        }
    }

    @Override
    public void walk(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation,
            boolean shouldValidateSchema) {
        if (shouldValidateSchema && node != null) {
            validate(executionContext, node, rootNode, instanceLocation, true);
            return;
        }
        int schemaIndex = 0;
        for (Schema schema : this.schemas) {
            executionContext.evaluationPathAddLast(schemaIndex);
            try {
                schema.walk(executionContext, node, rootNode, instanceLocation, false);
            } finally {
                executionContext.evaluationPathRemoveLast();
            }
            schemaIndex++;
        }
    }

    /**
     * If annotation collection is enabled cannot short circuit.
     * 
     * @see <a href=
     *      "https://github.com/json-schema-org/json-schema-spec/blob/f8967bcbc6cee27753046f63024b55336a9b1b54/jsonschema-core.md?plain=1#L1717-L1720">anyOf</a>
     * @param executionContext the execution context
     * @return true if can short circuit
     */
    protected boolean canShortCircuit(ExecutionContext executionContext) {
        if (hasUnevaluatedItemsInEvaluationPath(executionContext)) {
            return false;
        }
        if (hasUnevaluatedPropertiesInEvaluationPath(executionContext)) {
            return false;
        }
        return !executionContext.getExecutionConfig().isAnnotationCollectionEnabled();
    }

    @Override
    public void preloadSchema() {
        preloadSchemas(this.schemas);
    }
}
