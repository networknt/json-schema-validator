/*
 * Copyright (c) 2023 the original author or authors.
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
package com.networknt.schema.annotation;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JacksonException;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.serialization.JsonMapperFactory;

/**
 * The JSON Schema annotations.
 * 
 * @see <a href=
 *      "https://github.com/json-schema-org/json-schema-spec/issues/530">Details
 *      of annotation collection</a>
 */
public class Annotations {

    /**
     * Stores the annotations.
     * <p>
     * instancePath to annotation
     */
    private final Map<NodePath, List<Annotation>> values = new LinkedHashMap<>();

    /**
     * Gets the annotations.
     * <p>
     * instancePath to annotation
     * <p>
     * Use {@link #put(Annotation)} to add annotations during schema evaluation.
     * Adding directly to the returned map or its lists bypasses tracking of
     * annotations that must be dropped when an evaluation fails.
     * 
     * @return the annotations
     */
    public Map<NodePath, List<Annotation>> asMap() {
        return this.values;
    }

    /**
     * Puts the annotation.
     * 
     * @param annotation the annotation
     */
    public void put(Annotation annotation) {
        this.values.computeIfAbsent(annotation.getInstanceLocation(), (k) -> new ArrayList<>()).add(annotation);

    }

    @Override
    public String toString() {
        return Formatter.format(this.values);
    }

    /**
     * Formatter for pretty printing the annotations.
     */
    public static class Formatter {
        /**
         * Formats the annotations.
         * 
         * @param annotations the annotations
         * @return the formatted JSON
         */
        public static String format(Map<NodePath, List<Annotation>> annotations) {
            Map<String, Map<String, Map<String, Object>>> results = new LinkedHashMap<>();
            // One copy of each distinct schema node for the whole result: the
            // annotations that share a large default or examples node would
            // otherwise each keep their own copy until serialization finishes.
            IdentityHashMap<Object, Object> copies = new IdentityHashMap<>();
            for (List<Annotation> list : annotations.values()) {
                for (Annotation annotation : list) {
                    String keyword = annotation.getKeyword();
                    String instancePath = annotation.getInstanceLocation().toString();
                    String evaluationPath = annotation.getEvaluationPath().toString();
                    Map<String, Object> values = results
                            .computeIfAbsent(instancePath, (key) -> new LinkedHashMap<>())
                            .computeIfAbsent(keyword, (key) -> new LinkedHashMap<>());
                    values.put(evaluationPath, annotation.getValue(copies));
                }
            }

            try {
                return JsonMapperFactory.getInstance().writerWithDefaultPrettyPrinter().writeValueAsString(results);
            } catch (JacksonException e) {
                return "";
            }
        }

    }

}
