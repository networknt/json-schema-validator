/*
 * Copyright (c) 2024 the original author or authors.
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

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.utils.JsonType;
import com.networknt.schema.utils.TypeFactory;

/**
 * The content vocabulary in Draft 2019-09 and later only annotates strings.
 * Unlike the Draft 7 content validators, it never decodes or validates content.
 */
public enum ContentAnnotationKeyword implements Keyword {
    CONTENT_ENCODING("contentEncoding"),
    CONTENT_MEDIA_TYPE("contentMediaType"),
    CONTENT_SCHEMA("contentSchema");

    private final String value;

    ContentAnnotationKeyword(String value) {
        this.value = value;
    }

    @Override
    public String getValue() {
        return value;
    }

    @Override
    public KeywordValidator newValidator(SchemaLocation schemaLocation, JsonNode schemaNode,
            Schema parentSchema, SchemaContext schemaContext) {
        // contentSchema is meaningful only next to contentMediaType in the same schema object.
        // Do not depend on whether the media type annotation itself is collected by the filter.
        Object annotationValue;
        if (this != CONTENT_SCHEMA) {
            annotationValue = schemaNode.isTextual() ? schemaNode.textValue() : null;
        } else if (!parentSchema.getSchemaNode().path("contentMediaType").isTextual()) {
            annotationValue = null;
        } else if (schemaNode.isBoolean()) {
            annotationValue = schemaNode.booleanValue();
        } else {
            annotationValue = schemaNode.isObject() ? schemaNode : null;
        }

        return new AbstractKeywordValidator(this, schemaNode, schemaLocation) {
            @Override
            public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
                    NodePath instanceLocation) {
                if (annotationValue != null
                        && TypeFactory.getValueNodeType(node, schemaContext.getSchemaRegistryConfig()) == JsonType.STRING
                        && collectAnnotations(executionContext)) {
                    putAnnotation(executionContext,
                            annotation -> annotation.instanceLocation(instanceLocation).value(annotationValue));
                }
            }
        };
    }
}
