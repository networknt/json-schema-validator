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
package com.networknt.schema.output;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.networknt.schema.ExecutionContext;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.Error;
import com.networknt.schema.annotation.Annotation;

/**
 * Output Unit Data.
 */
public class OutputUnitData {
    private final Map<OutputUnitKey, Boolean> valid = new LinkedHashMap<>();
    private final Map<OutputUnitKey, Map<String, Object>> errors = new LinkedHashMap<>();
    private final Map<OutputUnitKey, Map<String, Object>> annotations = new LinkedHashMap<>();
    private final Map<OutputUnitKey, Map<String, Object>> droppedAnnotations = new LinkedHashMap<>();

    public Map<OutputUnitKey, Boolean> getValid() {
        return valid;
    }

    public Map<OutputUnitKey, Map<String, Object>> getErrors() {
        return errors;
    }

    public Map<OutputUnitKey, Map<String, Object>> getAnnotations() {
        return annotations;
    }

    public Map<OutputUnitKey, Map<String, Object>> getDroppedAnnotations() {
        return droppedAnnotations;
    }

    public static String formatError(Error error) {
        return error.getMessage();
    }

    public static OutputUnitData from(List<Error> validationErrors, ExecutionContext executionContext,
            Function<Error, Object> errorMapper) {
        OutputUnitData data = new OutputUnitData();

        Map<OutputUnitKey, Boolean> valid = data.valid;
        Map<OutputUnitKey, Map<String, Object>> errors = data.errors;
        Map<OutputUnitKey, Map<String, Object>> annotations = data.annotations;
        Map<OutputUnitKey, Map<String, Object>> droppedAnnotations = data.droppedAnnotations;
        IdentityHashMap<Object, Object> annotationValueCopies = new IdentityHashMap<>();

        // A mapper can itself return a list or null, so group results independently of their type.
        Map<OutputUnitKey, Map<String, List<Object>>> groupedErrors = new LinkedHashMap<>();
        for (Error error : validationErrors) {
            SchemaLocation assertionSchemaLocation = new SchemaLocation(error.getSchemaLocation().getAbsoluteIri(),
                    error.getSchemaLocation().getFragment().getParent());
            OutputUnitKey key = new OutputUnitKey(error.getEvaluationPath().getParent(),
                    assertionSchemaLocation, error.getInstanceLocation());
            valid.put(key, false);
            groupedErrors.computeIfAbsent(key, k -> new LinkedHashMap<>())
                    .computeIfAbsent(error.getKeyword(), k -> new ArrayList<>(1))
                    .add(errorMapper.apply(error));
        }
        groupedErrors.forEach((key, byKeyword) -> {
            Map<String, Object> errorMap = new LinkedHashMap<>();
            byKeyword.forEach((keyword, values) -> errorMap.put(keyword, values.size() == 1 ? values.get(0) : values));
            errors.put(key, errorMap);
        });

        for (List<Annotation> annotationsResult : executionContext.getAnnotations().asMap().values()) {
            for (Annotation annotation : annotationsResult) {
                // As some annotations are required for computation, filter those that are not
                // required for reporting
                if (executionContext.getExecutionConfig().getAnnotationCollectionFilter()
                        .test(annotation.getKeyword())) {
                    SchemaLocation annotationSchemaLocation = new SchemaLocation(
                            annotation.getSchemaLocation().getAbsoluteIri(),
                            annotation.getSchemaLocation().getFragment().getParent());

                    OutputUnitKey key = new OutputUnitKey(annotation.getEvaluationPath().getParent(),
                            annotationSchemaLocation, annotation.getInstanceLocation());
//                    boolean validResult = executionContext.getInstanceResults().isValid(annotation.getInstanceLocation(),
//                            annotation.getEvaluationPath());
                    // Schema evaluation drops annotations on failure, including fail-fast.
                    // As a safeguard, errors always take precedence over annotation validity.
                    boolean validResult = annotation.isValid() && !errors.containsKey(key);
                    valid.put(key, validResult);
                    if (validResult) {
                        // annotations
                        Map<String, Object> annotationMap = annotations.computeIfAbsent(key,
                                k -> new LinkedHashMap<>());
                        annotationMap.put(annotation.getKeyword(), annotation.getValue(annotationValueCopies));
                    } else {
                        // dropped annotations
                        Map<String, Object> droppedAnnotationMap = droppedAnnotations.computeIfAbsent(key,
                                k -> new LinkedHashMap<>());
                        droppedAnnotationMap.put(annotation.getKeyword(), annotation.getValue(annotationValueCopies));
                    }
                }
            }
        }
        return data;
    }
}
