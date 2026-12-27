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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.keyword.AbstractKeyword;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.keyword.RequiredValidator;
import com.networknt.schema.output.OutputUnit;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;

/**
 * readOnly and writeOnly are annotations, with optional execution policies that
 * turn them into assertions.
 * <p>
 * The first cases are the "`readOnly` is an annotation" and "`writeOnly` is an
 * annotation" cases from the JSON Schema annotation test suite, which is vendored
 * at src/test/suite/annotations/tests/meta-data.json. Both are marked compatible
 * with draft 7 and later, where the keywords are annotations by default. The rest
 * of the class covers the readOnly(true)/writeOnly(true) policies, including the
 * exemption from required, so the class is not limited to pure annotation behaviour.
 * <p>
 * The value mapping that is shared with the other annotation keywords is tested
 * in {@link com.networknt.schema.keyword.AnnotationKeywordTest}.
 */
class ReadOnlyWriteOnlyAnnotationTest {

    private static final String READ_ONLY = "readOnly";
    private static final String WRITE_ONLY = "writeOnly";
    private static final String READ_ONLY_MESSAGE = "is a readonly field, it cannot be changed";
    private static final String WRITE_ONLY_MESSAGE = "is a write-only field, it cannot appear in the data";
    private static final NodePath ROOT = new NodePath(PathType.JSON_POINTER);
    private static final NodePath NESTED = ROOT.append("a");

    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordIsCollectedAsAnAnnotation(String keyword) {
        assertRootAnnotation("{\"" + keyword + "\":true}", keyword, Boolean.TRUE);
    }

    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordFalseIsCollectedAsAnAnnotation(String keyword) {
        assertRootAnnotation("{\"" + keyword + "\":false}", keyword, Boolean.FALSE);
    }

    /**
     * The values used by the cases in the annotation test suite. The two keywords
     * are collected alongside the other meta-data keywords of the same schema.
     */
    @Test
    void allMetaDataKeywordValuesAreCollected() {
        ExecutionContext executionContext = collect("42",
                "{\"deprecated\":true,\"default\":false,\"examples\":[1],\"title\":\"t\","
                        + "\"readOnly\":true,\"writeOnly\":false}",
                SpecificationVersion.DRAFT_2020_12);
        assertEquals(Boolean.TRUE, annotationOf(executionContext, "deprecated").getValue());
        assertEquals(Boolean.FALSE, annotationOf(executionContext, "default").getValue());
        assertEquals("t", annotationOf(executionContext, "title").getValue());
        assertInstanceOf(JsonNode.class, annotationOf(executionContext, "examples").getValue());
        assertEquals(Boolean.TRUE, annotationOf(executionContext, READ_ONLY).getValue());
        assertEquals(Boolean.FALSE, annotationOf(executionContext, WRITE_ONLY).getValue());
    }

    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordIsAnAnnotationInDraft7(String keyword) {
        assertRootAnnotation("{\"" + keyword + "\":true}", keyword, Boolean.TRUE, SpecificationVersion.DRAFT_7);
        assertRootAnnotation("{\"" + keyword + "\":false}", keyword, Boolean.FALSE, SpecificationVersion.DRAFT_7);
    }

    /**
     * The annotation is attached to the instance location the keyword applies to,
     * which is the property and not the document root.
     */
    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordIsAnAnnotationOfANestedProperty(String keyword) {
        assertNestedAnnotation(keyword, "{\"properties\":{\"a\":{\"" + keyword + "\":true}}}");
    }

    /**
     * Walking with validation collects annotations too, and the walk must drop the
     * annotations of a schema that adds errors, as validate does. Otherwise a
     * property that fails the policy is reported as valid next to its own error in
     * List and Hierarchical output.
     */
    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void walkReportsAFailingPolicyPropertyAsInvalid(String keyword) {
        Schema schema = schema(SpecificationVersion.DRAFT_2020_12,
                "{\"properties\":{\"a\":{\"" + keyword + "\":true}}}");
        for (OutputFormat<OutputUnit> format : List.of(OutputFormat.LIST, OutputFormat.HIERARCHICAL)) {
            ExecutionContext executionContext = schema.createExecutionContext();
            executionContext.executionConfig(builder -> {
                AnnotationCapture.collectEverything(builder);
                if (READ_ONLY.equals(keyword)) {
                    builder.readOnly(true);
                } else {
                    builder.writeOnly(true);
                }
            });
            OutputUnit output = schema.walk(executionContext, "{\"a\":1}", InputFormat.JSON, format, true);
            OutputUnit unit = unitAt(output, "/properties/a", "/a");
            assertFalse(unit.isValid(), keyword);
            assertTrue(unit.getErrors().containsKey(keyword));
            assertEquals(Boolean.TRUE, unit.getDroppedAnnotations().get(keyword));
            assertTrue(unit.getAnnotations() == null || !unit.getAnnotations().containsKey(keyword));
        }
    }

    /**
     * A fail-fast error must leave the property unit invalid and its annotation
     * dropped in both list and hierarchical output.
     */
    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void failFastReportsAFailingPropertyAsInvalid(String keyword) {
        Schema schema = schema(SpecificationVersion.DRAFT_2020_12,
                "{\"properties\":{\"a\":{\"" + keyword + "\":true,\"minLength\":5}}}");
        for (OutputFormat<OutputUnit> format : List.of(OutputFormat.LIST, OutputFormat.HIERARCHICAL)) {
            OutputUnit output = schema.validate("{\"a\":\"x\"}", InputFormat.JSON, format, executionContext ->
                    executionContext.executionConfig(builder -> {
                        AnnotationCapture.collectEverything(builder);
                        builder.failFast(true);
                    }));
            OutputUnit unit = unitAt(output, "/properties/a", "/a");
            assertFalse(unit.isValid(), keyword + " " + format);
            assertTrue(unit.getErrors().containsKey("minLength"));
            assertEquals(Boolean.TRUE, unit.getDroppedAnnotations().get(keyword));
            assertTrue(unit.getAnnotations() == null || !unit.getAnnotations().containsKey(keyword));
        }
    }

    @Test
    void failFastDropsEnclosingAnnotations() {
        Schema schema = schema(SpecificationVersion.DRAFT_2020_12,
                "{\"readOnly\":true,\"allOf\":[{\"minLength\":5}]}");
        for (OutputFormat<OutputUnit> format : List.of(OutputFormat.HIERARCHICAL, OutputFormat.LIST)) {
            OutputUnit output = schema.validate("\"x\"", InputFormat.JSON, format, context ->
                    context.executionConfig(builder -> {
                        AnnotationCapture.collectEverything(builder);
                        builder.failFast(true);
                    }));
            assertFalse(output.isValid(), format.toString());
            OutputUnit root = unitAt(output, "", "");
            assertFalse(root.isValid());
            assertEquals(Boolean.TRUE, root.getDroppedAnnotations().get(READ_ONLY));
            assertTrue(unitAt(output, "/allOf/0", "").getErrors().containsKey("minLength"));
        }
    }

    @Test
    void failFastWalkDropsEnclosingAnnotationsAndReturnsFirstError() {
        Schema schema = schema(SpecificationVersion.DRAFT_2020_12,
                "{\"writeOnly\":true,\"allOf\":[{\"minLength\":5}]}");
        ExecutionContext context = schema.createExecutionContext();
        context.executionConfig(builder -> {
            AnnotationCapture.collectEverything(builder);
            builder.failFast(true);
        });
        OutputUnit output = schema.walk(context, "\"x\"", InputFormat.JSON, OutputFormat.LIST, true);
        assertFalse(output.isValid());
        assertTrue(unitAt(output, "/allOf/0", "").getErrors().containsKey("minLength"));
        assertEquals(Boolean.TRUE, unitAt(output, "", "").getDroppedAnnotations().get(WRITE_ONLY));
        Annotation annotation = context.getAnnotations().asMap().get(ROOT).get(0);
        assertEquals(WRITE_ONLY, annotation.getKeyword());
        assertFalse(annotation.isValid());
    }

    /**
     * Annotation collection is opt-in, so nothing is reported unless it is
     * enabled, even when the filter would collect everything.
     */
    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordIsNotCollectedWhenCollectionIsDisabled(String keyword) {
        assertTrue(rootAnnotations("{\"" + keyword + "\":true}", false,
                SpecificationVersion.DRAFT_2020_12).isEmpty());
    }

    /**
     * Enabling collection is not enough, the keyword still has to be accepted by
     * the filter. This covers both a root level keyword and a nested one, to show
     * that the filter is what stops it and not the instance location.
     */
    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordIsNotCollectedWhenItIsFilteredOut(String keyword) {
        assertTrue(filteredOutAnnotations("{\"" + keyword + "\":true}", "42", ROOT).isEmpty());
        assertTrue(filteredOutAnnotations("{\"properties\":{\"a\":{\"" + keyword + "\":true}}}", "{\"a\":1}",
                NESTED).isEmpty());
    }

    /**
     * Annotating does not change validation, so a schema using these keywords
     * still accepts everything when the readOnly and writeOnly execution
     * policies are not in force.
     */
    @Test
    void readOnlyAndWriteOnlyStillDoNotAssert() {
        assertTrue(validate("{\"readOnly\":true}", "42", e -> e.annotationCollectionEnabled(true)).isEmpty());
        assertTrue(validate("{\"writeOnly\":true}", "42", e -> e.annotationCollectionEnabled(true)).isEmpty());
        assertTrue(validate("{\"readOnly\":true}", null).isEmpty());
        assertTrue(validate("{\"readOnly\":false}", null).isEmpty());
    }

    /**
     * The execution policies that make readOnly and writeOnly assert still work
     * alongside the annotation, for both keywords.
     */
    @Test
    void readOnlyAndWriteOnlyPoliciesStillReportAnError() {
        assertEquals(1, validate("{\"readOnly\":true}", e -> e.readOnly(true)).size());
        assertEquals(1, validate("{\"writeOnly\":true}", e -> e.writeOnly(true)).size());
        assertTrue(validate("{\"readOnly\":true}", e -> e.readOnly(false)).isEmpty());
    }

    /**
     * A boolean false does not assert under the policy. The annotation that is
     * collected in the same run is not dropped, because nothing failed.
     */
    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordFalseDoesNotAssertUnderItsPolicy(String keyword) {
        assertFalseValueDoesNotAssert(keyword,
                "{\"properties\":{\"a\":{\"" + keyword + "\":false}}}", policy(keyword));
    }

    /**
     * A value that is not a boolean is not a valid readOnly or writeOnly value.
     * It asserted before the annotation was collected, so it still asserts.
     */
    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordNonBooleanValueStillAssertsUnderItsPolicy(String keyword) {
        assertNonBooleanValueAsserts("{\"properties\":{\"a\":{\"" + keyword + "\":\"true\"}}}",
                message(keyword), policy(keyword));
    }

    /**
     * A null value is not a boolean either, so it asserts as well.
     */
    @Test
    void nullKeywordValueStillAssertsUnderThePolicies() {
        assertNonBooleanValueAsserts("{\"properties\":{\"a\":{\"readOnly\":null}}}",
                READ_ONLY_MESSAGE, e -> e.readOnly(true));
        assertNonBooleanValueAsserts("{\"properties\":{\"a\":{\"writeOnly\":null}}}",
                WRITE_ONLY_MESSAGE, e -> e.writeOnly(true));
    }

    /**
     * A value that is not a boolean is still collected. It is reported as whatever
     * JSON value it is, without inventing a boolean for it.
     */
    @Test
    void nonBooleanKeywordValueIsCollectedAsAnAnnotation() {
        ExecutionContext readOnly = collect("{\"a\":1}",
                "{\"properties\":{\"a\":{\"readOnly\":\"yes\"}}}", SpecificationVersion.DRAFT_2020_12);
        assertEquals("yes", annotationOf(readOnly, NESTED, READ_ONLY).getValue());

        ExecutionContext nullValue = collect("{\"a\":1}",
                "{\"properties\":{\"a\":{\"readOnly\":null}}}", SpecificationVersion.DRAFT_2020_12);
        Object value = annotationOf(nullValue, NESTED, READ_ONLY).getValue();
        assertInstanceOf(JsonNode.class, value);
        assertTrue(((JsonNode) value).isNull());

        ExecutionContext arrayValue = collect("{\"a\":1}",
                "{\"properties\":{\"a\":{\"readOnly\":[true]}}}", SpecificationVersion.DRAFT_2020_12);
        assertInstanceOf(JsonNode.class, annotationOf(arrayValue, NESTED, READ_ONLY).getValue());
    }

    /**
     * The policy of both keywords applies to the OpenAPI dialects as well, where
     * those keywords are part of the vocabulary rather than the meta-data ones: 3.0
     * registers them itself, and 3.1 registers the same keywords through its own
     * dialect.
     */
    @ParameterizedTest
    @MethodSource("openApiDialects")
    void readOnlyPolicyAppliesToTheOpenApiDialects(Dialect dialect) {
        assertOpenApiPolicy(dialect, READ_ONLY, "{\"readOnly\":true}", 1);
        assertOpenApiPolicy(dialect, READ_ONLY, "{\"readOnly\":false}", 0);
        assertOpenApiPolicy(dialect, WRITE_ONLY, "{\"writeOnly\":true}", 1);
        assertOpenApiPolicy(dialect, WRITE_ONLY, "{\"writeOnly\":false}", 0);
    }

    static Stream<Dialect> openApiDialects() {
        return Stream.of(Dialects.getOpenApi30(), Dialects.getOpenApi31());
    }

    /**
     * The interaction with required, which is where the readOnly and writeOnly
     * policies were introduced for: a property the policy would assert for is not
     * reported as missing, and a false value stays required because the policy does
     * not assert for it.
     */
    @Test
    void requiredInteractsWithTheReadOnlyPolicy() {
        // required follows the policy: a true value exempts the property, a false
        // value does not.
        assertEquals(0, validateRequired("{\"readOnly\":true}", e -> e.readOnly(true)).size());
        assertEquals(1, validateRequired("{\"readOnly\":false}", e -> e.readOnly(true)).size());
        assertEquals(0, validateRequired("{\"writeOnly\":true}", e -> e.writeOnly(true)).size());
        assertEquals(1, validateRequired("{\"writeOnly\":false}", e -> e.writeOnly(true)).size());

        // Without the policy both are required, whatever the keyword value is.
        assertEquals(1, validateRequired("{\"readOnly\":true}", null).size());
        assertEquals(1, validateRequired("{\"readOnly\":false}", null).size());

        // A value that is not the boolean false makes the property read only, the same
        // way the policy asserts for it, so the property is not required. It must be
        // exempted rather than passed to booleanValue(), which throws for these values.
        assertEquals(0, validateRequired("{\"readOnly\":\"true\"}", e -> e.readOnly(true)).size());
        assertEquals(0, validateRequired("{\"writeOnly\":\"true\"}", e -> e.writeOnly(true)).size());
        assertEquals(0, validateRequired("{\"readOnly\":null}", e -> e.readOnly(true)).size());
        assertEquals(0, validateRequired("{\"readOnly\":[true]}", e -> e.readOnly(true)).size());
        assertEquals(0, validateRequired("{\"readOnly\":1}", e -> e.readOnly(true)).size());
    }

    /**
     * The present instance of a non-boolean keyword value is asserted by the policy
     * rather than reported as a missing property. The absent instance is covered by
     * {@link #requiredInteractsWithTheReadOnlyPolicy()}.
     */
    @Test
    void requiredAndThePolicyAgreeOnANonBooleanValue() {
        List<Error> present = validateRequiredWithInstance("{\"readOnly\":\"true\"}", "{\"a\":1}",
                e -> e.readOnly(true));
        assertEquals(1, present.size(), present.toString());
        assertTrue(present.get(0).getMessage().contains("readonly"), present.toString());
    }

    /**
     * Both policies are honoured when both are enabled, so a writeOnly property is
     * exempt from required even though the readOnly policy is on as well.
     */
    @Test
    void requiredHonoursBothPoliciesWhenBothAreEnabled() {
        Consumer<ExecutionConfig.Builder> both = e -> e.readOnly(true).writeOnly(true);
        assertEquals(0, validateRequired("{\"readOnly\":true}", both).size());
        assertEquals(0, validateRequired("{\"writeOnly\":true}", both).size());
        assertEquals(1, validateRequired("{\"readOnly\":false}", both).size());
        assertEquals(1, validateRequired("{\"writeOnly\":false}", both).size());
    }

    /**
     * Each policy only looks at its own keyword. With only the readOnly policy on, a
     * property that declares writeOnly is still required, and the other way round. A
     * mistake that let either enabled policy exempt on either keyword would pass every
     * other assertion in this class.
     */
    @Test
    void requiredExemptsOnlyTheKeywordOfTheEnabledPolicy() {
        assertEquals(1, validateRequired("{\"writeOnly\":true}", e -> e.readOnly(true)).size());
        assertEquals(1, validateRequired("{\"readOnly\":true}", e -> e.writeOnly(true)).size());
        assertEquals(0, validateRequired("{\"readOnly\":true}", e -> e.readOnly(true)).size());
        assertEquals(0, validateRequired("{\"writeOnly\":true}", e -> e.writeOnly(true)).size());
    }

    @Test
    void requiredFollowsReadOnlyThroughReferencesAndAllOf() {
        String refSchema = "{\"type\":\"object\",\"required\":[\"a\"],"
                + "\"properties\":{\"a\":{\"$ref\":\"#/$defs/R\"}},"
                + "\"$defs\":{\"R\":{\"readOnly\":true}}}";
        assertEquals(0, validateSchema(refSchema, "{}", e -> e.readOnly(true)).size());

        String allOfSchema = "{\"type\":\"object\",\"required\":[\"a\"],"
                + "\"properties\":{\"a\":{\"allOf\":[{\"readOnly\":true}]}}}";
        assertEquals(0, validateSchema(allOfSchema, "{}", e -> e.readOnly(true)).size());
    }

    /**
     * {@code getFieldKeyword} is called on the first validation, after the parent
     * schema has installed its validators and the subclass is initialized. An
     * override may therefore resolve a reference and read its own state. Calling it
     * from the constructor would recurse through {@code getValidators()} or see an
     * uninitialized field.
     */
    @Test
    void overridingGetFieldKeywordCanResolveRefsAndUseSubclassState() {
        RefResolvingRequiredKeyword keyword = new RefResolvingRequiredKeyword();
        Schema schema = schemaWith(keyword,
                "{\"type\":\"object\",\"required\":[\"a\"],\"properties\":{\"a\":{\"readOnly\":true}}}");
        List<Error> errors = schema.validate("{}", InputFormat.JSON,
                context -> context.executionConfig(config -> config.readOnly(true)));
        assertEquals(0, errors.size(), errors.toString());
    }

    /**
     * The keyword values are resolved only to decide whether a policy exempts a
     * missing property, so while both policies are off the hook keeps its original
     * contract and is not called at all.
     */
    @Test
    void getFieldKeywordIsNotCalledWhileBothPoliciesAreOff() {
        RefResolvingRequiredKeyword keyword = new RefResolvingRequiredKeyword();
        Schema schema = schemaWith(keyword,
                "{\"type\":\"object\",\"required\":[\"a\"],\"properties\":{\"a\":{\"readOnly\":true}}}");

        List<Error> errors = schema.validate("{}", InputFormat.JSON);

        assertEquals(1, errors.size(), errors.toString());
        assertEquals(0, keyword.calls.get(), "getFieldKeyword calls");
    }

    /**
     * Once a policy is in force and a required property is missing, the hook runs
     * on that first validation only. Later validations read the cached result.
     */
    @Test
    void getFieldKeywordIsCalledWhenAPolicyNeedsItAndThenCached() {
        RefResolvingRequiredKeyword keyword = new RefResolvingRequiredKeyword();
        Schema schema = schemaWith(keyword,
                "{\"type\":\"object\",\"required\":[\"a\"],\"properties\":{\"a\":{\"readOnly\":true}}}");
        String instance = "{}";

        List<Error> errors = schema.validate(instance, InputFormat.JSON,
                context -> context.executionConfig(config -> config.readOnly(true)));
        assertEquals(0, errors.size(), errors.toString());
        int calls = keyword.calls.get();
        assertTrue(calls > 0, "getFieldKeyword calls on the first validation");

        schema.validate(instance, InputFormat.JSON,
                context -> context.executionConfig(config -> config.readOnly(true)));
        assertEquals(calls, keyword.calls.get(), "getFieldKeyword calls after the second validation");
    }

    private Schema schemaWith(RefResolvingRequiredKeyword keyword, String schemaText) {
        Dialect dialect = Dialect.builder(Dialects.getDraft202012()).keyword(keyword).build();
        return SchemaRegistry.withDialect(dialect).getSchema(schemaText, InputFormat.JSON);
    }

    /**
     * The dialect is not consulted: Draft 4 and 6 do not define readOnly or
     * writeOnly, so no validator for either is registered there, yet a property that
     * declares one is still exempt from required. This pins the narrowed behaviour
     * the CHANGELOG describes instead of leaving it implicit.
     */
    @Test
    void requiredExemptsAKeywordThatTheDialectDoesNotDefine() {
        for (SpecificationVersion version : new SpecificationVersion[] {
                SpecificationVersion.DRAFT_4, SpecificationVersion.DRAFT_6 }) {
            Schema schema = SchemaRegistry.withDefaultDialect(version).getSchema(
                    "{\"type\":\"object\",\"required\":[\"a\"],\"properties\":{\"a\":{\"readOnly\":true}}}",
                    InputFormat.JSON);
            List<Error> errors = schema.validate("{}", InputFormat.JSON, context -> context
                    .executionConfig(config -> config.readOnly(true)));
            assertEquals(0, errors.size(), version + ": " + errors);
        }
    }

    private List<Error> validateRequired(String propertySchema, Consumer<ExecutionConfig.Builder> config) {
        return validateRequiredWithInstance(propertySchema, "{}", config);
    }

    private List<Error> validateSchema(String schemaText, String instance, Consumer<ExecutionConfig.Builder> config) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(schemaText, InputFormat.JSON);
        return schema.validate(instance, InputFormat.JSON, context -> {
            if (config != null) {
                context.executionConfig(config);
            }
        });
    }

    private List<Error> validateRequiredWithInstance(String propertySchema, String instance,
            Consumer<ExecutionConfig.Builder> config) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(
                "{\"type\":\"object\",\"required\":[\"a\"],\"properties\":{\"a\":" + propertySchema + "}}",
                InputFormat.JSON);
        return schema.validate(instance, InputFormat.JSON, context -> {
            if (config != null) {
                context.executionConfig(config);
            }
        });
    }

    private void assertOpenApiPolicy(Dialect dialect, String keyword, String schemaText, int expectedErrors) {
        Schema schema = SchemaRegistry.withDialect(dialect).getSchema(schemaText, InputFormat.JSON);
        List<Error> errors = schema.validate("42", InputFormat.JSON, context -> context
                .executionConfig(config -> config.readOnly(true).writeOnly(true)));
        assertEquals(expectedErrors, errors.size(), keyword + " " + dialect + " " + errors);
    }

    /**
     * The policy error and the annotation are reported by the same run. The
     * annotation is collected first and then marked as dropped, because the schema
     * that reported it failed.
     */
    @ParameterizedTest
    @ValueSource(strings = { READ_ONLY, WRITE_ONLY })
    void keywordPolicyErrorAndAnnotationAreBothReportedInTheSameRun(String keyword) {
        assertPolicyErrorDropsAnnotation(keyword, "{\"properties\":{\"a\":{\"" + keyword + "\":true}}}",
                message(keyword), policy(keyword));
    }

    private static Consumer<ExecutionConfig.Builder> policy(String keyword) {
        return READ_ONLY.equals(keyword) ? e -> e.readOnly(true) : e -> e.writeOnly(true);
    }

    private static String message(String keyword) {
        return READ_ONLY.equals(keyword) ? READ_ONLY_MESSAGE : WRITE_ONLY_MESSAGE;
    }

    private void assertFalseValueDoesNotAssert(String keyword, String schemaText,
            Consumer<ExecutionConfig.Builder> policy) {
        ExecutionContext[] holder = new ExecutionContext[1];
        List<Error> errors = validate(schema(SpecificationVersion.DRAFT_2020_12, schemaText), "{\"a\":1}",
                e -> {
                    policy.accept(e);
                    AnnotationCapture.collectEverything(e);
                }, holder);
        assertTrue(errors.isEmpty(), errors.toString());

        Annotation annotation = annotationOf(holder[0], NESTED, keyword);
        assertEquals(Boolean.FALSE, annotation.getValue());
        assertEquals(NESTED, annotation.getInstanceLocation());
        assertEquals("#/properties/a/" + keyword, annotation.getSchemaLocation().toString());
        assertTrue(annotation.isValid());
    }

    private void assertNonBooleanValueAsserts(String schemaText, String expectedMessage,
            Consumer<ExecutionConfig.Builder> policy) {
        List<Error> errors = validate(schemaText, "{\"a\":1}", policy);
        assertEquals(1, errors.size(), errors.toString());
        assertEquals(expectedMessage, errors.get(0).getMessage());
        assertEquals(NESTED, errors.get(0).getInstanceLocation());
    }

    private void assertPolicyErrorDropsAnnotation(String keyword, String schemaText, String expectedMessage,
            Consumer<ExecutionConfig.Builder> policy) {
        ExecutionContext[] holder = new ExecutionContext[1];
        List<Error> errors = validate(schema(SpecificationVersion.DRAFT_2020_12, schemaText), "{\"a\":1}",
                e -> {
                    policy.accept(e);
                    AnnotationCapture.collectEverything(e);
                }, holder);

        // The policy error is reported.
        assertEquals(1, errors.size(), errors.toString());
        assertEquals(expectedMessage, errors.get(0).getMessage());
        assertEquals(NESTED, errors.get(0).getInstanceLocation());

        // The annotation of the failed schema is collected as a dropped annotation.
        Annotation annotation = annotationOf(holder[0], NESTED, keyword);
        assertEquals(Boolean.TRUE, annotation.getValue());
        assertEquals(NESTED, annotation.getInstanceLocation());
        assertEquals("#/properties/a/" + keyword, annotation.getSchemaLocation().toString());
        assertFalse(annotation.isValid());
    }

    private void assertNestedAnnotation(String keyword, String schemaText) {
        Annotation annotation = annotationOf(
                collect("{\"a\":1}", schemaText, SpecificationVersion.DRAFT_2020_12), NESTED, keyword);
        assertEquals(keyword, annotation.getKeyword());
        assertEquals(Boolean.TRUE, annotation.getValue());
        assertEquals("#/properties/a/" + keyword, annotation.getSchemaLocation().toString());
        assertEquals(NESTED, annotation.getInstanceLocation());
        assertTrue(annotation.isValid());
    }

    private void assertRootAnnotation(String schemaText, String keyword, Boolean expected) {
        assertRootAnnotation(schemaText, keyword, expected, SpecificationVersion.DRAFT_2020_12);
    }

    private void assertRootAnnotation(String schemaText, String keyword, Boolean expected,
            SpecificationVersion specificationVersion) {
        Annotation annotation = annotationOf(
                collect("42", schemaText, specificationVersion), ROOT, keyword);
        assertEquals(keyword, annotation.getKeyword());
        assertEquals(expected, annotation.getValue());
        assertEquals("#/" + keyword, annotation.getSchemaLocation().toString());
        assertEquals(ROOT, annotation.getInstanceLocation());
        assertTrue(annotation.isValid());
    }

    /**
     * Validates the instance and returns the annotations collected at the instance
     * location, with collection enabled but the filter rejecting every keyword.
     */
    private List<Annotation> filteredOutAnnotations(String schemaText, String instanceText,
            NodePath instanceLocation) {
        ExecutionContext executionContext = collect(instanceText, schemaText, SpecificationVersion.DRAFT_2020_12,
                e -> e.annotationCollectionFilter(keyword -> false));
        return AnnotationCapture.at(executionContext, instanceLocation);
    }

    /**
     * Validates the instance and returns the annotations collected at the root, with
     * the filter accepting every keyword and collection controlled by the argument.
     */
    private List<Annotation> rootAnnotations(String schemaText, boolean annotationCollectionEnabled,
            SpecificationVersion specificationVersion) {
        ExecutionContext executionContext = collect("42", schemaText, specificationVersion,
                e -> e.annotationCollectionEnabled(annotationCollectionEnabled));
        return AnnotationCapture.at(executionContext, ROOT);
    }

    /**
     * Validates the instance and returns the execution context, with annotation
     * collection enabled for every keyword and the given configuration applied on
     * top of that.
     */
    private ExecutionContext collect(String instanceText, String schemaText,
            SpecificationVersion specificationVersion) {
        return collect(instanceText, schemaText, specificationVersion, null);
    }

    private ExecutionContext collect(String instanceText, String schemaText,
            SpecificationVersion specificationVersion, Consumer<ExecutionConfig.Builder> config) {
        return AnnotationCapture.validate(schema(specificationVersion, schemaText), instanceText, config);
    }

    private Annotation annotationOf(ExecutionContext executionContext, String keyword) {
        return annotationOf(executionContext, ROOT, keyword);
    }

    private Annotation annotationOf(ExecutionContext executionContext, NodePath instanceLocation, String keyword) {
        return AnnotationCapture.of(executionContext, instanceLocation, keyword);
    }

    private List<Error> validate(String schemaText, Consumer<ExecutionConfig.Builder> config) {
        return validate(schemaText, "42", config);
    }

    private List<Error> validate(String schemaText, String instanceText, Consumer<ExecutionConfig.Builder> config) {
        return validate(schema(SpecificationVersion.DRAFT_2020_12, schemaText), instanceText, config,
                new ExecutionContext[1]);
    }

    private List<Error> validate(Schema schema, String instanceText, Consumer<ExecutionConfig.Builder> config) {
        return validate(schema, instanceText, config, new ExecutionContext[1]);
    }

    private List<Error> validate(Schema schema, String instanceText, Consumer<ExecutionConfig.Builder> config,
            ExecutionContext[] holder) {
        return schema.validate(instanceText, InputFormat.JSON, context -> {
            if (config != null) {
                context.executionConfig(config);
            }
            holder[0] = context;
        });
    }

    private Schema schema(SpecificationVersion specificationVersion, String schemaText) {
        return SchemaRegistry.withDefaultDialect(specificationVersion).getSchema(schemaText, InputFormat.JSON);
    }

    private static OutputUnit unitAt(OutputUnit unit, String evaluationPath, String instanceLocation) {
        OutputUnit found = findUnit(unit, evaluationPath, instanceLocation);
        if (found == null) {
            throw new AssertionError("No unit at " + evaluationPath + " " + instanceLocation + ": " + unit);
        }
        return found;
    }

    private static OutputUnit findUnit(OutputUnit unit, String evaluationPath, String instanceLocation) {
        if (evaluationPath.equals(unit.getEvaluationPath())
                && instanceLocation.equals(unit.getInstanceLocation())) {
            return unit;
        }
        if (unit.getDetails() != null) {
            for (OutputUnit detail : unit.getDetails()) {
                OutputUnit found = findUnit(detail, evaluationPath, instanceLocation);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static final class RefResolvingRequiredKeyword extends AbstractKeyword {
        private final AtomicInteger calls = new AtomicInteger();

        private RefResolvingRequiredKeyword() {
            super("required");
        }

        @Override
        public KeywordValidator newValidator(SchemaLocation schemaLocation, JsonNode schemaNode,
                Schema parentSchema, SchemaContext schemaContext) {
            return new RefResolvingRequiredValidator(schemaLocation, schemaNode, parentSchema, schemaContext,
                    this.calls);
        }
    }

    private static final class RefResolvingRequiredValidator extends RequiredValidator {
        private final AtomicInteger calls;
        private boolean initialized;

        private RefResolvingRequiredValidator(SchemaLocation schemaLocation, JsonNode schemaNode,
                Schema parentSchema, SchemaContext schemaContext, AtomicInteger calls) {
            super(schemaLocation, schemaNode, parentSchema, schemaContext);
            this.calls = calls;
            this.initialized = true;
        }

        @Override
        protected JsonNode getFieldKeyword(String fieldName, String keyword) {
            this.calls.incrementAndGet();
            // Resolving a reference needs the parent's validators; during the
            // constructor this call would recurse into the RequiredValidator that is
            // being constructed.
            getParentSchema().getValidators();
            if (!this.initialized) {
                throw new IllegalStateException("getFieldKeyword called from the constructor");
            }
            return super.getFieldKeyword(fieldName, keyword);
        }
    }
}
