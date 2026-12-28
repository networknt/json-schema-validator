/*
 * Copyright (c) 2020 Network New Technologies Inc.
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
import java.util.Iterator;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.StringNode;
import com.networknt.schema.Error;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.ExecutionConfig;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.SchemaContext;

public class PropertyNamesValidator extends BaseKeywordValidator implements KeywordValidator {
    private final Schema innerSchema;
    public PropertyNamesValidator(SchemaLocation schemaLocation, JsonNode schemaNode, Schema parentSchema, SchemaContext schemaContext) {
        super(KeywordType.PROPERTY_NAMES, schemaNode, schemaLocation, parentSchema, schemaContext);
        innerSchema = schemaContext.newSchema(schemaLocation, schemaNode, parentSchema);
    }

    public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation) {
        List<Error> schemaErrors = new ArrayList<>();
        for (Iterator<String> it = node.propertyNames().iterator(); it.hasNext(); ) {
            String pname = it.next();
            schemaErrors.clear();
            ExecutionConfig config = executionContext.getExecutionConfig();
            boolean collecting = config.isAnnotationCollectionEnabled();
            try (FailFastScope ignored = new FailFastScope(executionContext, schemaErrors)) {
                // A property name is a synthetic string, not the value at this location.
                if (collecting) {
                    executionContext.setExecutionConfig(ExecutionConfig.builder(config)
                            .annotationCollectionEnabled(false).build());
                }
                innerSchema.validate(executionContext, StringNode.valueOf(pname), node, instanceLocation.append(pname));
            } finally {
                if (collecting) {
                    executionContext.setExecutionConfig(config);
                }
            }
            // Report each name immediately, with the enclosing list and fail-fast policy restored.
            for (Error schemaError : schemaErrors) {
                executionContext.addError(error().property(pname).instanceNode(node).instanceLocation(instanceLocation)
                        .evaluationPath(executionContext.getEvaluationPath()).locale(executionContext.getExecutionConfig().getLocale())
                        .arguments(pname, schemaError.getMessage()).build());
            }
        }
    }


    @Override
    public void preloadSchema() {
        innerSchema.initializeValidators();
    }
}
