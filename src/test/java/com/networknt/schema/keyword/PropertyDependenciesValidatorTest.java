package com.networknt.schema.keyword;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;

/**
 * Test for propertyDependencies.
 */
public class PropertyDependenciesValidatorTest {
    @Test
    void evaluationPath() {
        Dialect dialect = Dialect.builder(Dialects.getDraft202012()).keyword(KeywordType.PROPERTY_DEPENDENCIES).build();
        SchemaRegistry schemaRegistry = SchemaRegistry.withDialect(dialect);
        String schemaData = "{\r\n"
                + "  \"propertyDependencies\": {\r\n"
                + "    \"foo\": {\r\n"
                + "      \"aaa\": {\r\n"
                + "        \"$ref\": \"#/$defs/foo-aaa\"\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  },\r\n"
                + "  \"$defs\": {\r\n"
                + "    \"foo-aaa\": {\r\n"
                + "      \"type\": \"object\",\r\n"
                + "      \"properties\": {\r\n"
                + "        \"foo\": {\r\n"
                + "          \"type\": \"string\"\r\n"
                + "        },\r\n"
                + "        \"bar\": {\r\n"
                + "          \"type\": \"string\"\r\n"
                + "        }\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  }\r\n"
                + "}";
        String instanceData = "{\r\n"
                + "  \"foo\": \"aaa\",\r\n"
                + "  \"bar\": 1\r\n"
                + "}";
        Schema schema = schemaRegistry.getSchema(schemaData, InputFormat.JSON);
        List<Error> errors = schema.validate(instanceData, InputFormat.JSON);
        assertEquals(1, errors.size());
        assertEquals("/propertyDependencies/foo/aaa/$ref/properties/bar/type", errors.get(0).getEvaluationPath().toString());
        assertEquals("#/$defs/foo-aaa/properties/bar/type", errors.get(0).getSchemaLocation().toString());
        assertEquals("type", errors.get(0).getKeyword());
    }

    @Test
    void walkWithMissingOptionalProperty() {
        Dialect dialect = Dialect.builder(Dialects.getDraft202012()).keyword(KeywordType.PROPERTY_DEPENDENCIES).build();
        SchemaRegistry schemaRegistry = SchemaRegistry.withDialect(dialect);
        String schemaData = "{\r\n"
                + "  \"type\": \"object\",\r\n"
                + "  \"properties\": {\r\n"
                + "    \"payment\": {\r\n"
                + "      \"type\": \"object\",\r\n"
                + "      \"propertyDependencies\": {\r\n"
                + "        \"method\": {\r\n"
                + "          \"card\": { \"required\": [\"number\"] }\r\n"
                + "        }\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  }\r\n"
                + "}";
        Schema schema = schemaRegistry.getSchema(schemaData, InputFormat.JSON);
        assertTrue(schema.validate("{}", InputFormat.JSON).isEmpty());
        assertTrue(schema.walk("{}", InputFormat.JSON, true).getErrors().isEmpty());
        List<Error> errors = schema.walk("{ \"payment\": { \"method\": \"card\" } }", InputFormat.JSON, true)
                .getErrors();
        assertEquals(1, errors.size());
        assertEquals("required", errors.get(0).getKeyword());
    }

    @ParameterizedTest
    @CsvSource(value = {
            "2|true", "true|true", "false|true", "null|true",
            "[]|true", "{}|true", "1.5|true",
            "\"2\"|false", "\"true\"|false", "\"false\"|false", "\"null\"|false",
            "\"1.5\"|false", "\"\"|false", "\"unmatched\"|true"
    }, delimiter = '|')
    void matchesOnlyStringPropertyValues(String value, boolean expected) {
        Dialect dialect = Dialect.builder(Dialects.getDraft202012()).keyword(KeywordType.PROPERTY_DEPENDENCIES).build();
        Schema schema = SchemaRegistry.withDialect(dialect).getSchema(
                "{\"propertyDependencies\":{\"foo\":{\"2\":false,\"true\":false,\"false\":false,"
                        + "\"null\":false,\"1.5\":false,\"\":false}}}");
        String input = "{\"foo\":" + value + "}";
        assertEquals(expected, schema.validate(input, InputFormat.JSON).isEmpty());
        assertEquals(expected, schema.walk(input, InputFormat.JSON, true).getErrors().isEmpty());
        assertTrue(schema.walk(input, InputFormat.JSON, false).getErrors().isEmpty());
    }

}
