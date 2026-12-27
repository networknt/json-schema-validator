package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RequiredPropertyPolicyTest {
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);

    @ParameterizedTest
    @ValueSource(strings = { "readOnly", "writeOnly" })
    void requiredAcrossReferencesAndAllOf(String policy) {
        String property = "{\"properties\":{\"id\":{\"" + policy + "\":true}}}";
        String required = "{\"required\":[\"id\"]}";
        checkPolicy(REGISTRY.getSchema("{\"required\":[\"id\"],\"properties\":{\"id\":{\"$ref\":\"#/$defs/Id\"}},"
                + "\"$defs\":{\"Id\":{\"" + policy + "\":true}}}"), policy);
        checkPolicy(REGISTRY.getSchema("{\"properties\":{\"id\":{\"" + policy + "\":true}},"
                + "\"allOf\":[" + required + "]}"), policy);
        checkPolicy(REGISTRY.getSchema("{\"allOf\":[" + required + "," + property + "]}"), policy);
        checkPolicy(REGISTRY.getSchema("{\"required\":[\"id\"],\"$ref\":\"#/$defs/Object\","
                + "\"$defs\":{\"Object\":" + property + "}}"), policy);
        checkPolicy(REGISTRY.getSchema("{\"properties\":{\"id\":{\"allOf\":[{\"" + policy + "\":true}]}},"
                + "\"$ref\":\"#/$defs/Required\",\"$defs\":{\"Required\":" + required + "}}"), policy);
    }

    @ParameterizedTest
    @ValueSource(strings = { "readOnly", "writeOnly" })
    void dependenciesRespectPolicy(String policy) {
        SchemaRegistry draft7 = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7);
        String properties = "{\"properties\":{\"id\":{\"" + policy + "\":true}},";
        checkPolicy(REGISTRY.getSchema(properties + "\"dependentRequired\":{\"a\":[\"id\"]}}"), policy);
        checkPolicy(draft7.getSchema(properties + "\"dependencies\":{\"a\":[\"id\"]}}"), policy);
        checkPolicy(REGISTRY.getSchema("{\"allOf\":[{\"dependentRequired\":{\"a\":[\"id\"]}},"
                + "{\"properties\":{\"id\":{\"$ref\":\"#/$defs/Id\"}}}],\"$defs\":{\"Id\":{\""
                + policy + "\":true}}}"), policy);
    }

    private static void checkPolicy(Schema schema, String policy) {
        boolean read = "readOnly".equals(policy);
        String missing = "{\"a\":1}";
        assertEquals(1, schema.validate(missing, InputFormat.JSON).size());
        assertEquals(1, validate(schema, missing, !read, read).size());
        assertTrue(validate(schema, missing, read, !read).isEmpty(), schema::toString);
        List<Error> errors = validate(schema, "{\"a\":1,\"id\":2}", read, !read);
        assertEquals(1, errors.size());
        assertEquals(policy, errors.get(0).getKeyword());
    }

    @Test
    void bothPoliciesStillRequireOrdinaryFields() {
        Schema schema = REGISTRY.getSchema("{\"properties\":{\"id\":{\"readOnly\":true},"
                + "\"secret\":{\"writeOnly\":true},\"name\":{\"readOnly\":false}},"
                + "\"required\":[\"id\",\"secret\",\"name\"]}");
        List<Error> errors = validate(schema, "{}", true, true);
        assertEquals(1, errors.size());
        assertEquals("name", errors.get(0).getProperty());
        assertTrue(validate(schema, "{\"name\":\"Ada\"}", true, true).isEmpty());
    }

    @Test
    void parentAndAlternativePoliciesDoNotExemptNestedFields() {
        Schema schema = REGISTRY.getSchema("{\"properties\":{\"id\":{\"readOnly\":true},\"child\":{"
                + "\"required\":[\"id\"],\"anyOf\":[{}, {\"properties\":{\"id\":{\"readOnly\":true}}}]}}}");
        List<Error> errors = validate(schema, "{\"child\":{}}", true, false);
        assertEquals(1, errors.size());
        assertEquals("required", errors.get(0).getKeyword());
    }

    @Test
    void sharedRequiredSchemaUsesTheCurrentObject() {
        Schema schema = REGISTRY.getSchema("{\"$defs\":{\"Required\":{\"required\":[\"id\"]}},\"properties\":{"
                + "\"first\":{\"$ref\":\"#/$defs/Required\",\"properties\":{\"id\":{\"readOnly\":true}}},"
                + "\"second\":{\"$ref\":\"#/$defs/Required\"}}}");
        List<Error> errors = validate(schema, "{\"first\":{},\"second\":{}}", true, false);
        assertEquals(1, errors.size());
        assertEquals("/second", errors.get(0).getInstanceLocation().toString());
    }

    @Test
    void draft7IgnoresPolicyNextToReference() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(
                "{\"definitions\":{\"Id\":{}},\"properties\":{\"id\":{\"$ref\":\"#/definitions/Id\","
                + "\"readOnly\":true}},\"dependencies\":{\"a\":[\"id\"]}}");
        assertEquals(1, validate(schema, "{\"a\":1}", true, false).size());
        assertTrue(validate(schema, "{\"a\":1,\"id\":2}", true, false).isEmpty());
    }

    @Test
    void mixedDependenciesStillReportOrdinaryMissingFields() {
        Schema schema = REGISTRY.getSchema("{\"properties\":{\"id\":{\"writeOnly\":true},"
                + "\"name\":{\"writeOnly\":false}},\"dependentRequired\":{\"a\":[\"id\",\"name\"]}}");
        List<Error> errors = validate(schema, "{\"a\":1}", false, true);
        assertEquals(1, errors.size());
        assertEquals("dependentRequired", errors.get(0).getKeyword());
        assertTrue(validate(schema, "{\"a\":1,\"name\":2}", false, true).isEmpty());
        assertTrue(validate(schema, "{}", false, true).isEmpty());
    }

    @Test
    void recursivePropertyLookupTerminates() {
        Schema schema = REGISTRY.getSchema("{\"required\":[\"id\"],\"properties\":{\"id\":{\"$ref\":\"#\"}}}");
        assertEquals(1, validate(schema, "{}", true, false).size());
    }

    private static List<Error> validate(Schema schema, String data, boolean read, boolean write) {
        return schema.validate(data, InputFormat.JSON, context -> context
                .executionConfig(config -> config.readOnly(read).writeOnly(write)));
    }
}
