/*
 * Copyright (c) 2026 the original author or authors.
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Result;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.ApplyDefaultsStrategy;
import com.networknt.schema.walk.KeywordWalkHandler;
import com.networknt.schema.walk.WalkConfig;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

class DependenciesWalkTest {
    private static final WalkConfig DEFAULTS = WalkConfig.builder()
            .applyDefaultsStrategy(ApplyDefaultsStrategy.builder().applyPropertyDefaults(true).build()).build();

    private static Schema schema(SpecificationVersion draft) {
        return SchemaRegistry.withDefaultDialect(draft).getSchema(
                "{\"properties\":{\"payment\":{\"dependencies\":{"
                + "\"card\":{\"required\":[\"number\"]},"
                + "\"transfer\":{\"required\":[\"account\"]},"
                + "\"cash\":[\"currency\"]"
                + "}}}}");
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_4", "DRAFT_6", "DRAFT_7"})
    void validatingWalkVisitsOnlyActiveSchemaDependencies(SpecificationVersion draft) {
        Schema schema = schema(draft);
        List<String> paths = new ArrayList<>();
        String input = "{\"payment\":{\"card\":true,\"cash\":true}}";
        List<Error> errors = schema.walk(input, InputFormat.JSON, true,
                context -> context.setWalkConfig(config(paths))).getErrors();
        assertEquals(Arrays.asList("/properties/payment/dependencies/card"), paths);
        assertEquals(2, errors.size());
        assertEquals(schema.validate(input, InputFormat.JSON).size(), errors.size());
        assertTrue(errors.stream().anyMatch(e -> "dependencies".equals(e.getKeyword())));
        assertTrue(errors.stream().anyMatch(e -> "required".equals(e.getKeyword())));
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_4", "DRAFT_6", "DRAFT_7"})
    void walkWithoutValidationVisitsAllSchemaDependencies(SpecificationVersion draft) {
        List<String> paths = new ArrayList<>();
        Schema schema = schema(draft);
        assertTrue(schema.walk("{\"payment\":{}}", InputFormat.JSON, false,
                context -> context.setWalkConfig(config(paths))).getErrors().isEmpty());
        assertEquals(Arrays.asList("/properties/payment/dependencies/card",
                "/properties/payment/dependencies/transfer"), paths.stream().sorted().collect(Collectors.toList()));
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_4", "DRAFT_6", "DRAFT_7"})
    void missingOptionalPropertyWalksSchemasWithoutAsserting(SpecificationVersion draft) {
        List<String> paths = new ArrayList<>();
        Schema schema = schema(draft);
        assertTrue(schema.walk("{}", InputFormat.JSON, true,
                context -> context.setWalkConfig(config(paths))).getErrors().isEmpty());
        assertEquals(Arrays.asList("/properties/payment/dependencies/card",
                "/properties/payment/dependencies/transfer"), paths.stream().sorted().collect(Collectors.toList()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dependencies", "dependentSchemas", "propertyDependencies"})
    void defaultsDoNotInterruptRemainingDependencies(String keyword) throws Exception {
        SchemaRegistry registry = "dependencies".equals(keyword)
                ? SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7)
                : SchemaRegistry.withDialect(Dialect.builder(Dialects.getDraft202012())
                        .keyword(KeywordType.PROPERTY_DEPENDENCIES).build());
        String dependency =
                "{\"properties\":{\"added\":{\"default\":1}}}";
        String remaining =
                "{\"required\":[\"missing\"]}";
        if ("propertyDependencies".equals(keyword)) {
            dependency = "{\"yes\":" + dependency + "}";
            remaining = "{\"yes\":" + remaining + "}";
        }
        Schema schema = registry.getSchema(String.format(
                "{\"%s\":{\"first\":%s,\"second\":%s}}", keyword, dependency, remaining));
        JsonNode input = JsonMapperFactory.getInstance().readTree(
                "{\"first\":\"yes\",\"second\":\"yes\"}");
        List<Error> errors = schema.walk(input, true, context -> context.setWalkConfig(DEFAULTS)).getErrors();
        assertEquals(1, input.get("added").intValue());
        assertEquals(1, errors.size());
        assertEquals("required", errors.get(0).getKeyword());
    }

    @Test
    void withoutValidationAppliesDefaultsEvenWhenTriggerIsAbsent() throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(
                "{\"dependencies\":{\"absent\":{\"properties\":{\"added\":{\"default\":1}}}}}");
        JsonNode input = JsonMapperFactory.getInstance().readTree("{}");
        schema.walk(input, false, context -> context.setWalkConfig(DEFAULTS));
        assertEquals(1, input.get("added").intValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"dependencies", "dependentSchemas"})
    void nonValidatingWalkStopsMutualReferencesAtTheSameLocation(String keyword) {
        SpecificationVersion draft = "dependencies".equals(keyword) ? SpecificationVersion.DRAFT_7 : SpecificationVersion.DRAFT_2020_12;
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(String.format(
                "{\"%1$s\":{\"a\":{\"$ref\":\"#/definitions/other\"},\"c\":{\"$ref\":\"#/definitions/other\"}},"
                + "\"definitions\":{\"other\":{\"required\":[\"missing\"],\"%1$s\":{\"b\":{\"$ref\":\"#\"}}}}}", keyword));
        List<String> paths = new ArrayList<>();
        Result result = schema.walk("{}", InputFormat.JSON, false, context -> {
            context.executionConfig(builder -> builder.maxEvaluationDepth(16));
            context.setWalkConfig(config(paths));
        });
        assertTrue(result.getErrors().isEmpty());
        assertEquals(Arrays.asList("/" + keyword + "/a/$ref", "/" + keyword + "/c/$ref"),
                paths.stream().sorted().collect(Collectors.toList()));
    }

    @Test
    void nonValidatingWalkRevisitsTheSameSchemaAtChildLocations() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(
                "{\"required\":[\"missing\"],\"properties\":{\"child\":{\"$ref\":\"#\"}}}");
        List<String> paths = new ArrayList<>();
        schema.walk(
                "{\"child\":{\"child\":{}}}", InputFormat.JSON, false, context -> context.setWalkConfig(config(paths)));
        assertEquals(Arrays.asList("", "/properties/child/$ref", "/properties/child/$ref/properties/child/$ref"),
                paths.stream().sorted().collect(Collectors.toList()));
    }

    private static WalkConfig config(List<String> paths) {
        WalkListener listener = new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                paths.add(event.getEvaluationPath().toString());
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
            }
        };
        return WalkConfig.builder().keywordWalkHandler(KeywordWalkHandler.builder()
                .keywordWalkListener("required", listener).build()).build();
    }
}
