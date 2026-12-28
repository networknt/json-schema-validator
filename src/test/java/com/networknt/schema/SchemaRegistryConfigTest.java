/*
 * Copyright (c) 2016 Network New Technologies Inc.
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class SchemaRegistryConfigTest {
    @Test
    void copiedBuilderPreservesSettingsWithoutChangingOriginal() {
        SchemaRegistryConfig original = SchemaRegistryConfig.builder().strict("format", false).build();
        SchemaRegistryConfig copy = SchemaRegistryConfig.builder(original).strict("duration", false).build();

        assertTrue(original.isStrict("duration", true));
        assertFalse(copy.isStrict("duration", true));
        assertFalse(copy.isStrict("format", true));
    }

    @Test
    void reusingBuilderDoesNotChangeEarlierConfig() {
        SchemaRegistryConfig.Builder builder = SchemaRegistryConfig.builder().strict("duration", true);
        SchemaRegistryConfig first = builder.build();
        SchemaRegistryConfig second = builder.strict("duration", false).build();

        assertTrue(first.isStrict("duration", false));
        assertFalse(second.isStrict("duration", true));
    }

    @Test
    void strictCopiesSettingsWhenSupplied() {
        Map<String, Boolean> settings = new HashMap<>();
        settings.put("duration", false);
        SchemaRegistryConfig.Builder builder = SchemaRegistryConfig.builder().strict(settings);
        settings.clear();
        SchemaRegistryConfig config = builder.build();
        settings.put("duration", true);

        assertFalse(config.isStrict("duration", true));
    }

    @Test
    void builderCanOverrideSettingsFromAnImmutableMap() {
        SchemaRegistryConfig config = SchemaRegistryConfig.builder()
                .strict(Collections.singletonMap("duration", true))
                .strict("duration", false)
                .build();

        assertFalse(config.isStrict("duration", true));
    }
}
