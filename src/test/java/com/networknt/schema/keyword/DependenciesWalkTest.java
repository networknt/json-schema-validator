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
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.walk.KeywordWalkHandler;
import com.networknt.schema.walk.WalkConfig;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

class DependenciesWalkTest {
    private static Schema schema(SpecificationVersion draft) {
        return SchemaRegistry.withDefaultDialect(draft).getSchema("""
                {"properties":{"payment":{"dependencies":{
                    "card":{"required":["number"]},
                    "transfer":{"required":["account"]},
                    "cash":["currency"]
                }}}}
                """);
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_4", "DRAFT_6", "DRAFT_7"})
    void validatingWalkVisitsOnlyActiveSchemaDependencies(SpecificationVersion draft) {
        Schema schema = schema(draft);
        List<String> paths = new ArrayList<>();
        String input = "{\"payment\":{\"card\":true,\"cash\":true}}";
        List<Error> errors = schema.walk(input, InputFormat.JSON, true,
                context -> context.setWalkConfig(config(paths))).getErrors();
        assertEquals(List.of("/properties/payment/dependencies/card"), paths);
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
        assertEquals(List.of("/properties/payment/dependencies/card",
                "/properties/payment/dependencies/transfer"), paths.stream().sorted().toList());
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_4", "DRAFT_6", "DRAFT_7"})
    void missingOptionalPropertyWalksSchemasWithoutAsserting(SpecificationVersion draft) {
        List<String> paths = new ArrayList<>();
        Schema schema = schema(draft);
        assertTrue(schema.walk("{}", InputFormat.JSON, true,
                context -> context.setWalkConfig(config(paths))).getErrors().isEmpty());
        assertEquals(List.of("/properties/payment/dependencies/card",
                "/properties/payment/dependencies/transfer"), paths.stream().sorted().toList());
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
