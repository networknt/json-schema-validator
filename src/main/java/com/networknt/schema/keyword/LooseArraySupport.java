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
import com.networknt.schema.SchemaContext;
import com.networknt.schema.utils.JsonNodeTypes;
import com.networknt.schema.utils.JsonType;
import com.networknt.schema.utils.TypeFactory;

/**
 * Singleton-array applicability for legacy items and array size constraints.
 */
final class LooseArraySupport {
    private LooseArraySupport() {
    }

    static boolean applies(JsonNode node, Schema parentSchema, SchemaContext schemaContext,
            ExecutionContext executionContext) {
        if (node == null || node.isArray() || !schemaContext.getSchemaRegistryConfig().isTypeLoose()) {
            return false;
        }
        JsonNode type = parentSchema.getSchemaNode().get("type");
        if (type == null || parentSchema.getValidators().stream().noneMatch(TypeValidator.class::isInstance)) {
            // Without a type assertion (including dialects without validation), keep existing loose behaviour.
            return true;
        }
        boolean includesArray = false;
        if (type.isArray()) {
            for (JsonNode alternative : type) {
                if (TypeFactory.getSchemaNodeType(alternative) == JsonType.ARRAY) {
                    includesArray = true;
                    break;
                }
            }
            if (!includesArray) {
                return false;
            }
            JsonType valueType = TypeFactory.getValueNodeType(node, schemaContext.getSchemaRegistryConfig());
            for (JsonNode alternative : type) {
                JsonType schemaType = TypeFactory.getSchemaNodeType(alternative);
                if (schemaType == JsonType.ARRAY) {
                    continue;
                }
                // Jackson also classifies binary/POJO values as strings, but
                // they may not support the string conversion used by loose type checks.
                if (valueType == JsonType.STRING && !node.isString()
                        && (schemaType == JsonType.NUMBER || schemaType == JsonType.INTEGER
                                || schemaType == JsonType.BOOLEAN)
                        && node.asString(null) == null) {
                    continue;
                }
                // Integral NUMBER nodes count as integers only under Draft 6 or later.
                // An unversioned dialect does not establish that version-dependent rule.
                if (schemaType == JsonType.INTEGER && valueType == JsonType.NUMBER
                        && node.canConvertToExactIntegral()
                        && schemaContext.getDialect().getSpecificationVersion() == null) {
                    continue;
                }
                if (JsonNodeTypes.equalsToSchemaType(node, schemaType, parentSchema,
                        schemaContext, executionContext)) {
                    return false;
                }
            }
        } else {
            includesArray = TypeFactory.getSchemaNodeType(type) == JsonType.ARRAY;
        }
        // A nullable array schema already permits null without singleton conversion.
        return includesArray && !(node.isNull() && schemaContext.isNullableKeywordEnabled()
                && JsonNodeTypes.isNullableAncestor(executionContext));
    }
}
