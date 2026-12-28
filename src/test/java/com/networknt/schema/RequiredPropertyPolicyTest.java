package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.dialect.Dialects;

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

    @ParameterizedTest
    @ValueSource(strings = { "readOnly", "writeOnly" })
    void requiredPreservesDirectExemptionsInOlderDialects(String policy) {
        boolean read = "readOnly".equals(policy);
        String direct = "{\"required\":[\"id\"],\"properties\":{\"id\":{\"" + policy + "\":true}}}";
        for (SpecificationVersion version : new SpecificationVersion[] {
                SpecificationVersion.DRAFT_4, SpecificationVersion.DRAFT_6 }) {
            Schema schema = SchemaRegistry.withDefaultDialect(version).getSchema(direct);
            assertTrue(validate(schema, "{}", read, !read).isEmpty(), version::toString);
            assertEquals(1, validate(schema, "{}", !read, read).size());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "readOnly", "writeOnly" })
    void requiredPreservesDirectExemptionsNextToReference(String policy) {
        boolean read = "readOnly".equals(policy);
        String data = "{\"definitions\":{\"Id\":{\"type\":\"integer\"}},\"required\":[\"id\"],"
                + "\"properties\":{\"id\":{\"$ref\":\"#/definitions/Id\",\"" + policy + "\":true}}}";
        for (SchemaRegistry registry : new SchemaRegistry[] { SchemaRegistry.withDialect(Dialects.getOpenApi30()),
                SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7) }) {
            Schema schema = registry.getSchema(data);
            assertTrue(validate(schema, "{}", read, !read).isEmpty());
            assertEquals(1, validate(schema, "{}", !read, read).size());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"anyOf\":[{\"required\":[\"id\"]},false]",
            "\"if\":true,\"then\":{\"required\":[\"id\"]}",
            "\"if\":false,\"else\":{\"required\":[\"id\"]}",
            "\"dependentSchemas\":{\"a\":{\"required\":[\"id\"]}}"
    })
    void activeBranchesInheritOuterPolicy(String branch) {
        Schema schema = REGISTRY.getSchema("{\"properties\":{\"id\":{\"readOnly\":true}}," + branch + "}");
        assertFalse(validate(schema, "{\"a\":1}", false, false).isEmpty());
        assertTrue(validate(schema, "{\"a\":1}", true, false).isEmpty());
        assertFalse(validate(schema, "{\"a\":1,\"id\":2}", true, false).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "readOnly", "writeOnly" })
    void oneOfCountsBranchesUsingActualPropertyPresence(String policy) {
        boolean read = "readOnly".equals(policy);
        Schema schema = REGISTRY.getSchema("{\"properties\":{\"id\":{\"" + policy + "\":true}},"
                + "\"oneOf\":[{\"required\":[\"id\"]},{\"required\":[\"name\"]}]}");
        assertTrue(validate(schema, "{\"name\":\"x\"}", read, !read).isEmpty());
        assertFalse(validate(schema, "{}", read, !read).isEmpty());
        assertFalse(validate(schema, "{\"id\":1}", read, !read).isEmpty());
    }

    @Test
    void oneOfWithOnlyOneViableBranchStillTestsPresence() {
        Schema schema = REGISTRY.getSchema("{\"properties\":{\"id\":{\"readOnly\":true}},"
                + "\"oneOf\":[false,{\"required\":[\"id\"]}]}");
        assertFalse(validate(schema, "{}", true, false).isEmpty());
    }

    @Test
    void branchRestrictionsStayLocalAndConditionsStillTestPresence() {
        Schema local = REGISTRY.getSchema("{\"anyOf\":[{\"required\":[\"id\"],"
                + "\"properties\":{\"id\":{\"writeOnly\":true}}},false]}");
        assertTrue(validate(local, "{}", false, true).isEmpty());
        Schema sibling = REGISTRY.getSchema("{\"anyOf\":[{\"required\":[\"id\"]},"
                + "{\"properties\":{\"id\":{\"readOnly\":true}},\"required\":[\"other\"]}]}");
        assertFalse(validate(sibling, "{}", true, false).isEmpty());
        Schema condition = REGISTRY.getSchema("{\"properties\":{\"id\":{\"readOnly\":true}},"
                + "\"if\":{\"required\":[\"id\"]},\"then\":false,\"not\":{\"required\":[\"id\"]}}");
        assertTrue(validate(condition, "{}", true, false).isEmpty());
    }

    @Test
    void unavailableLazyReferenceDoesNotExemptOrAbortMissingProperty() {
        SchemaRegistry lazy = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().preloadSchema(false).build()));
        Schema schema = lazy.getSchema("{\"properties\":{\"id\":{\"$ref\":\"classpath:/missing-1439.json\"}},"
                + "\"required\":[\"id\"]}");
        List<Error> errors = validate(schema, "{}", true, false);
        assertEquals(1, errors.size());
        assertEquals("required", errors.get(0).getKeyword());
        assertThrows(SchemaException.class, () -> validate(schema, "{\"id\":1}", true, false));
    }

    @Test
    void draft7SchemaDependencyInheritsOuterPolicy() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(
                "{\"properties\":{\"id\":{\"writeOnly\":true}},\"dependencies\":{\"a\":{\"required\":[\"id\"]}}}");
        checkPolicy(schema, "writeOnly");
    }

    @Test
    void availableLazyReferenceStillEstablishesAnExemption() {
        SchemaRegistry lazy = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().preloadSchema(false).build())
                        .resourceLoaders(loaders -> loaders.resources(Collections.singletonMap(
                                "https://example.org/Id", "{\"readOnly\":true}"))));
        Schema schema = lazy.getSchema("{\"properties\":{\"id\":{\"$ref\":\"https://example.org/Id\"}},"
                + "\"required\":[\"id\"]}");
        checkPolicy(schema, "readOnly");
    }

    private static List<Error> validate(Schema schema, String data, boolean read, boolean write) {
        return schema.validate(data, InputFormat.JSON, context -> context
                .executionConfig(config -> config.readOnly(read).writeOnly(write)));
    }
}
