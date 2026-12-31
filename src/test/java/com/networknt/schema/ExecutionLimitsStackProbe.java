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
package com.networknt.schema;

import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.ItemWalkHandler;

import java.util.List;

/** Runs the default-limit stack regression in a JVM with an explicit stack size. */
public class ExecutionLimitsStackProbe {
    public static void main(String[] args) {
        if (args.length > 1) {
            walkLegacyArrays(Integer.parseInt(args[0]), Boolean.parseBoolean(args[1]), Boolean.parseBoolean(args[2]));
            return;
        }
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"anyOf\":[{\"type\":\"integer\"},{\"items\":{\"$ref\":\"#\"}}]}");
        int depth = Integer.parseInt(args[0]);
        String input = "[".repeat(depth) + "0" + "]".repeat(depth);
        if (!schema.validate(JsonMapperFactory.getInstance().readTree(input)).isEmpty()) {
            throw new AssertionError("Recursive array should validate");
        }
    }
    private static void walkLegacyArrays(int depth, boolean validate, boolean inheritedHandler) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7)
                .getSchema("{\"items\":{\"$ref\":\"#\"}}");
        String input = "[".repeat(depth) + "0" + "]".repeat(depth);
        if (!schema.walk(input, InputFormat.JSON, validate, context -> {
            if (inheritedHandler) {
                context.walkConfig(config -> config.itemWalkHandler(new ItemWalkHandler(List.of()) {}));
            }
        }).getErrors().isEmpty()) {
            throw new AssertionError("Recursive legacy array walk should succeed");
        }
    }

}
