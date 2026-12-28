package com.networknt.schema.keyword;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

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
            + "        \"creditCard\": { \"required\": [\"billingAddress\"] }\n"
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
}
