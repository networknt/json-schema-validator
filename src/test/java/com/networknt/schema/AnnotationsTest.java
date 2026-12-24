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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.IdentityHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;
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

    /**
     * Formatting reads every annotation. The annotations that share one schema node
     * must get one copy of it for the whole result, or logging the annotations of a
     * large array with a large default would retain a copy per item.
     */
    @Test
    void formatterMakesOneCopyOfASchemaNodeSharedByManyAnnotations() {
        AtomicInteger copies = new AtomicInteger();
        JsonNode value = new CountingObjectNode(copies).put("a", 1);
        Annotations annotations = new Annotations();
        for (int i = 0; i < 50; i++) {
            annotations.put(Annotation.builder().keyword("default").value(value).schemaNodeAnnotation(true)
                    .instanceLocation(new NodePath(PathType.JSON_POINTER).append(Integer.toString(i)))
                    .evaluationPath(new NodePath(PathType.JSON_POINTER).append("items")).build());
        }

        String formatted = annotations.toString();

        assertEquals(1, copies.get(), "copies of the shared schema node");
        assertEquals(50, formatted.split("\"default\"").length - 1, "every annotation is formatted");
    }

    private static final class CountingObjectNode extends ObjectNode {
        private static final long serialVersionUID = 1L;
        private final AtomicInteger copies;

        private CountingObjectNode(AtomicInteger copies) {
            super(JsonNodeFactory.instance);
            this.copies = copies;
        }

        @Override
        public ObjectNode deepCopy() {
            this.copies.incrementAndGet();
            return super.deepCopy();
        }
    }
}
