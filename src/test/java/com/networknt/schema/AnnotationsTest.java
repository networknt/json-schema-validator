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
package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.IdentityHashMap;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.annotation.Annotations;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;

/**
 * AnnotationsTest.
 */
class AnnotationsTest {
    @Test
    void put() {
        Annotations annotations = new Annotations();
        Annotation annotation = new Annotation("unevaluatedProperties",
                new NodePath(PathType.JSON_POINTER), SchemaLocation.of(""), new NodePath(PathType.JSON_POINTER),
                "test");
        annotations.put(annotation);
        assertTrue(annotations.asMap().get(annotation.getInstanceLocation()).contains(annotation));
    }

    @Test
    void computedJsonNodeValueIsNotCopied() throws Exception {
        JsonNode value = new ObjectMapper().readTree("{\"a\":1}");
        Annotation annotation = new Annotation("custom", new NodePath(PathType.JSON_POINTER),
                SchemaLocation.of(""), new NodePath(PathType.JSON_POINTER), value);
        assertSame(value, annotation.getValue());
    }

    @Test
    void schemaNodeValueIsCopiedOncePerDistinctNode() throws Exception {
        JsonNode value = new ObjectMapper().readTree("{\"a\":1}");
        Annotation first = Annotation.builder().keyword("default").value(value).schemaNodeAnnotation(true).build();
        Annotation second = Annotation.builder().keyword("default").value(value).schemaNodeAnnotation(true).build();
        IdentityHashMap<Object, Object> copies = new IdentityHashMap<>();

        Object firstCopy = first.getValue(copies);
        Object secondCopy = second.getValue(copies);

        assertNotSame(value, firstCopy);
        assertSame(firstCopy, secondCopy);
    }
}
