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
package com.networknt.schema.format;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;

/**
 * Tests for the duration format.
 * <p>
 * RFC 3339 Appendix A: in a strict duration, a year may only be followed by a month, a month by a day, an hour by a
 * minute and a minute by a second, so a component cannot be skipped.
 */
class DurationFormatTest {

    private static boolean valid(String value, boolean strict) {
        return validate(value, strict, Locale.ENGLISH).isEmpty();
    }

    private static List<Error> validate(String value, boolean strict, Locale locale) {
        SchemaRegistryConfig config = SchemaRegistryConfig.builder().strict("duration", strict).build();
        Schema schema = SchemaRegistry
                .withDefaultDialect(SpecificationVersion.DRAFT_2020_12, builder -> builder.schemaRegistryConfig(config))
                .getSchema("{\"type\": \"string\", \"format\": \"duration\"}");
        return schema.validate("\"" + value + "\"", InputFormat.JSON,
                executionContext -> executionContext.executionConfig(c -> c.formatAssertionsEnabled(true).locale(locale)));
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void durationMessageFitsBothModes(boolean strict) {
        String value = strict ? "P1Y2D" : "PT";
        List<Error> errors = validate(value, strict, Locale.ENGLISH);
        assertEquals(1, errors.size());
        assertEquals("format.duration", errors.get(0).getMessageKey());
        assertEquals("must be a valid duration", errors.get(0).getMessage());
        assertEquals("debe ser una duración válida", validate(value, strict, Locale.forLanguageTag("es")).get(0).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = { "P4W", "P1Y", "P1Y2M", "P1Y2M3D", "P2M", "P2M3D", "P3D", "P3DT4H", "P1Y2M3DT4H5M6S",
            "PT4H", "PT4H5M", "PT4H5M6S", "PT5M", "PT5M6S", "PT6S", "P1M", "PT1M", "p1y2m3dt4h5m6s" })
    void strictAccepts(String value) {
        assertEquals(true, valid(value, true), value);
    }

    @ParameterizedTest
    @ValueSource(strings = { "P", "PT", "P1Y2D", "P1Y2DT1H", "PT1H2S", "P1DT1H2S", "P1D2M", "PT1S2M", "P1Y2W",
            "PT1D", "P1H", "P1YT",
            "p", "pt", "p1dt", "P1Yt", "P1WT1H", "P1W1D", "P1DT1H1W" })
    void strictRejects(String value) {
        assertEquals(false, valid(value, true), value);
    }

    @ParameterizedTest
    @ValueSource(strings = { "P1Y2D", "PT1H2S" })
    void laxStillAcceptsSkippedComponents(String value) {
        assertEquals(true, valid(value, false), value);
    }

    @ParameterizedTest
    @ValueSource(strings = { "P1WT1H", "P1W1D", "-P1Y", "+p1y", "PT1.5S" })
    void laxAcceptsIso8601Forms(String value) {
        assertEquals(true, valid(value, false), value);
    }

    @ParameterizedTest
    @ValueSource(strings = { "P", "PT", "P1YT", "-P", "p", "pt", "p1dt", "P1Yt", "+p", "-p", "-pt" })
    void laxRejectsEmptyDurationOrTimePart(String value) {
        assertEquals(false, valid(value, false), value);
    }
}
