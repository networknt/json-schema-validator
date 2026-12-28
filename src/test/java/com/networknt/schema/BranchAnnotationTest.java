package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.output.OutputUnit;

class BranchAnnotationTest {
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void oneOfDropsOnlyTheFailedBranchTitle(boolean walk) {
        Schema schema = REGISTRY.getSchema("{\"oneOf\":["
                + "{\"properties\":{\"kind\":{\"const\":\"a\"},\"x\":{\"title\":\"A\"}}},"
                + "{\"properties\":{\"kind\":{\"const\":\"b\"},\"x\":{\"title\":\"B\"}}}]}");
        OutputUnit result = evaluate(schema, "{\"kind\":\"b\",\"x\":1}", walk);
        assertTrue(result.isValid());
        assertTitle(result, "/oneOf/0/properties/x", "/x", "A", false);
        assertTitle(result, "/oneOf/1/properties/x", "/x", "B", true);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void anyOfRetainsEarlierSuccessWhenLaterBranchFails(boolean walk) {
        Schema schema = REGISTRY.getSchema("{\"anyOf\":["
                + "{\"properties\":{\"x\":{\"title\":\"first\"}}},"
                + "{\"properties\":{\"x\":{\"title\":\"second\"}},\"required\":[\"missing\"]},"
                + "{\"properties\":{\"x\":{\"title\":\"third\"}}}]}");
        OutputUnit result = evaluate(schema, "{\"x\":1}", walk);
        assertTrue(result.isValid());
        assertTitle(result, "/anyOf/0/properties/x", "/x", "first", true);
        assertTitle(result, "/anyOf/1/properties/x", "/x", "second", false);
        assertTitle(result, "/anyOf/2/properties/x", "/x", "third", true);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void failedAncestorDropsSuccessfulDescendantsIncludingArrayItems(boolean walk) {
        Schema schema = REGISTRY.getSchema("{\"title\":\"root\",\"required\":[\"missing\"],"
                + "\"properties\":{\"items\":{\"items\":{\"properties\":{\"x\":{\"title\":\"nested\"}}}}}}");
        OutputUnit result = evaluate(schema, "{\"items\":[{\"x\":1},{\"x\":2}]}", walk);
        assertFalse(result.isValid());
        assertTitle(result, "", "", "root", false);
        assertTitle(result, "/properties/items/items/properties/x", "/items/0/x", "nested", false);
        assertTitle(result, "/properties/items/items/properties/x", "/items/1/x", "nested", false);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void laterFailureDoesNotDropEarlierAnnotationsAtTheSamePaths(boolean walk) {
        Schema schema = REGISTRY.getSchema("{\"title\":\"root\",\"properties\":{\"x\":{\"title\":\"child\"}},"
                + "\"required\":[\"id\"]}");
        ExecutionContext context = schema.createExecutionContext();
        context.executionConfig(config -> config.annotationCollectionEnabled(true).annotationCollectionFilter(k -> true));
        evaluate(schema, context, "{\"id\":1,\"x\":2}", walk);
        evaluate(schema, context, "{\"x\":2}", walk);
        assertEquals(2, context.getAnnotations().asMap().size());
        for (List<Annotation> annotations : context.getAnnotations().asMap().values()) {
            List<Annotation> titles = annotations.stream().filter(a -> "title".equals(a.getKeyword()))
                    .collect(Collectors.toList());
            assertEquals(2, titles.size());
            assertTrue(titles.get(0).isValid());
            assertFalse(titles.get(1).isValid());
        }
    }

    @Test
    void failFastWalkReturnsFirstErrorAndDropsEnclosingAnnotation() {
        Schema schema = REGISTRY.getSchema("{\"title\":\"root\",\"allOf\":[{\"minLength\":5}]}");
        ExecutionContext context = schema.createExecutionContext();
        context.executionConfig(config -> config.annotationCollectionEnabled(true)
                .annotationCollectionFilter(k -> true).failFast(true));
        OutputUnit output = evaluate(schema, context, "\"x\"", true);
        assertFalse(output.isValid());
        assertEquals(1, context.getErrors().size());
        assertEquals("minLength", context.getErrors().get(0).getKeyword());
        assertTitle(output, "", "", "root", false);
    }

    @Test
    void walkRejectsPropertiesEvaluatedOnlyByAFailedBranch() {
        Schema schema = REGISTRY.getSchema("{\"anyOf\":[{\"properties\":{\"a\":{}},\"required\":[\"z\"]},"
                + "{\"properties\":{\"b\":{}}}],\"unevaluatedProperties\":false}");
        assertWalkMatchesValidation(schema, "{\"a\":1,\"b\":2}", "unevaluatedProperties");
    }

    @Test
    void walkRejectsItemsEvaluatedOnlyByAFailedBranch() {
        Schema schema = REGISTRY.getSchema("{\"anyOf\":[{\"items\":true,\"minItems\":3},{\"prefixItems\":[true]}],"
                + "\"unevaluatedItems\":false}");
        assertWalkMatchesValidation(schema, "[1,2]", "unevaluatedItems");
    }

    private static void assertWalkMatchesValidation(Schema schema, String input, String keyword) {
        List<Error> validated = schema.validate(input, InputFormat.JSON);
        List<Error> walked = schema.walk(input, InputFormat.JSON, true).getErrors();
        assertEquals(1, validated.size());
        assertEquals(keyword, validated.get(0).getKeyword());
        assertEquals(1, walked.size());
        assertEquals(keyword, walked.get(0).getKeyword());
        assertEquals(validated.get(0).getInstanceLocation(), walked.get(0).getInstanceLocation());
        assertEquals(validated.get(0).getMessage(), walked.get(0).getMessage());
    }

    private static OutputUnit evaluate(Schema schema, String input, boolean walk) {
        ExecutionContext context = schema.createExecutionContext();
        context.executionConfig(config -> config.annotationCollectionEnabled(true).annotationCollectionFilter(k -> true));
        return evaluate(schema, context, input, walk);
    }

    private static OutputUnit evaluate(Schema schema, ExecutionContext context, String input, boolean walk) {
        return walk ? schema.walk(context, input, InputFormat.JSON, OutputFormat.LIST, true)
                : schema.validate(context, input, InputFormat.JSON, OutputFormat.LIST);
    }

    private static void assertTitle(OutputUnit result, String path, String location, String title, boolean valid) {
        List<OutputUnit> matches = result.getDetails().stream()
                .filter(unit -> path.equals(unit.getEvaluationPath()) && location.equals(unit.getInstanceLocation()))
                .collect(Collectors.toList());
        assertEquals(1, matches.size(), path);
        OutputUnit unit = matches.get(0);
        assertEquals(valid, unit.isValid(), path);
        assertEquals(title, (valid ? unit.getAnnotations() : unit.getDroppedAnnotations()).get("title"), path);
    }
}
