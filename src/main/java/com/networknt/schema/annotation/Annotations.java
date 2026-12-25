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

    // Only annotations from the current evaluation are journaled, in insertion order.
    private List<Annotation> evaluationJournal;

    /**
     * Gets the annotations.
     * <p>
     * instancePath to annotation. Use {@link #put(Annotation)} to add annotations
     * so that active schema evaluations can track them.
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
        if (evaluationJournal != null) {
            evaluationJournal.add(annotation);
        }
    }

    /**
     * Marks the start of a schema evaluation. The journal is allocated lazily.
     *
     * @return the position of the first annotation in this evaluation
     */
    public int checkpoint() {
        if (evaluationJournal == null) {
            evaluationJournal = new ArrayList<>();
        }
        return evaluationJournal.size();
    }

    /**
     * Drops annotations added since a checkpoint, without removing them from the
     * diagnostic output. Remove the dropped entries from the journal so failed
     * ancestors do not process them again.
     *
     * @param checkpoint the checkpoint of the failed evaluation
     */
    public void invalidateSince(int checkpoint) {
        if (evaluationJournal != null) {
            for (int i = evaluationJournal.size() - 1; i >= checkpoint; i--) {
                evaluationJournal.remove(i).setValid(false);
            }
        }
    }

    /**
     * Releases the journal after the outermost evaluation, retaining all annotations
     * and their validity flags for output.
     */
    public void finishEvaluation() {
        evaluationJournal = null;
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
            for (List<Annotation> list : annotations.values()) {
                for (Annotation annotation : list) {
                    String keyword = annotation.getKeyword();
                    String instancePath = annotation.getInstanceLocation().toString();
                    String evaluationPath = annotation.getEvaluationPath().toString();
                    Map<String, Object> values = results
                            .computeIfAbsent(instancePath, (key) -> new LinkedHashMap<>())
                            .computeIfAbsent(keyword, (key) -> new LinkedHashMap<>());
                    values.put(evaluationPath, annotation.getValue());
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
