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

/** Runs the default-limit stack regression in a JVM with an explicit stack size. */
public class ExecutionLimitsStackProbe {
    public static void main(String[] args) throws java.io.IOException {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"anyOf\":[{\"type\":\"integer\"},{\"items\":{\"$ref\":\"#\"}}]}");
        int depth = Integer.parseInt(args[0]);
        StringBuilder input = new StringBuilder(2 * depth + 1);
        for (int i = 0; i < depth; i++) input.append('[');
        input.append('0');
        for (int i = 0; i < depth; i++) input.append(']');
        if (!schema.validate(JsonMapperFactory.getInstance().readTree(input.toString())).isEmpty()) {
            throw new AssertionError("Recursive array should validate");
        }
    }
}
