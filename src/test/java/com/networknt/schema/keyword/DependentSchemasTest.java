package com.networknt.schema.keyword;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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

/**
 * Test for dependentSchemas.
 */
class DependentSchemasTest {
    private static final String SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"payment\": {\n"
            + "      \"type\": \"object\",\n"
            + "      \"dependentSchemas\": {\n"
            + "        \"creditCard\": { \"required\": [\"billingAddress\"] },\n"
            + "        \"transfer\": { \"required\": [\"account\"] }\n"
            + "      }\n"
            + "    }\n"
            + "  }\n"
            + "}";

    private final Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
            .getSchema(SCHEMA);

    @Test
    void walkWithMissingOptionalProperty() {
        assertTrue(schema.validate("{}", InputFormat.JSON).isEmpty());
        assertTrue(schema.walk("{}", InputFormat.JSON, true).getErrors().isEmpty());
    }

    @Test
    void walkValidatesPresentProperty() {
        String instance = "{ \"payment\": { \"creditCard\": \"1234\" } }";
        List<Error> errors = schema.walk(instance, InputFormat.JSON, true).getErrors();
        assertEquals(1, errors.size());
        assertEquals("required", errors.get(0).getKeyword());
        assertEquals(schema.validate(instance, InputFormat.JSON).size(), errors.size());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void walkMissingPropertyIncludesEachDependencyInListenerPath(boolean validate) {
        List<String> paths = new ArrayList<>();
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
        WalkConfig config = WalkConfig.builder().keywordWalkHandler(KeywordWalkHandler.builder()
                .keywordWalkListener("required", listener).build()).build();

        schema.walk("{}", InputFormat.JSON, validate, context -> context.setWalkConfig(config));

        Collections.sort(paths);
        assertEquals(Arrays.asList("/properties/payment/dependentSchemas/creditCard",
                "/properties/payment/dependentSchemas/transfer"), paths);
    }
}
