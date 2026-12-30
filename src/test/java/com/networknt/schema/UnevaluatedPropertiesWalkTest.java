package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map.Entry;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.keyword.AbstractKeyword;
import com.networknt.schema.keyword.AbstractKeywordValidator;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;
import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.ApplyDefaultsStrategy;
import com.networknt.schema.walk.KeywordWalkHandler;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

class UnevaluatedPropertiesWalkTest {
    private static final String DEFAULT_SCHEMA = "{\"properties\":{\"known\":true},"
                + "\"patternProperties\":{\"^matched\":true},"
                + "\"allOf\":[{\"properties\":{\"viaAllOf\":true}}],"
                + "\"unevaluatedProperties\":{"
                + "\"type\":\"object\","
                + "\"properties\":{\"added\":{\"type\":\"integer\",\"default\":1}},"
                + "\"required\":[\"added\"]}}";

    private static Object evaluatedProperties(Result result, NodePath location) {
        return result.getExecutionContext().getAnnotations().asMap().get(location).stream()
                .filter(annotation -> "unevaluatedProperties".equals(annotation.getKeyword()))
                .findFirst().orElseThrow(AssertionError::new).getValue();
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_2019_09", "DRAFT_2020_12"})
    void walkAppliesDefaultsOnlyToUnevaluatedProperties(SpecificationVersion version) throws IOException {
        Schema schema = SchemaRegistry.withDefaultDialect(version).getSchema(DEFAULT_SCHEMA);
        JsonNode input = JsonMapperFactory.getInstance().readTree("{\"known\":{},\"matched1\":{},\"viaAllOf\":{},\"extra\":{},\"another\":{}}");
        assertEquals(2, schema.validate(input).size());

        Result result = schema.walk(input, true, context -> context.walkConfig(config -> config.applyDefaultsStrategy(
                ApplyDefaultsStrategy.builder().applyPropertyDefaults(true).build())));
        assertTrue(result.getErrors().isEmpty(), result.getErrors().toString());
        assertEquals(JsonMapperFactory.getInstance().readTree("{\"known\":{},\"matched1\":{},\"viaAllOf\":{},\"extra\":{\"added\":1},\"another\":{\"added\":1}}"), input);
        assertEquals(new HashSet<>(Arrays.asList("extra", "another")), evaluatedProperties(result,
                new NodePath(PathType.JSON_POINTER)));
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_2019_09", "DRAFT_2020_12"})
    void childListenersUseOriginalRootAndCanAddSiblings(SpecificationVersion version) throws IOException {
        Schema schema = SchemaRegistry.withDefaultDialect(version).getSchema("{\"properties\":{\"outer\":{\"properties\":{\"known\":true},"
                + "\"unevaluatedProperties\":{\"type\":\"integer\"}}}}");
        JsonNode input = JsonMapperFactory.getInstance().readTree("{\"outer\":{\"known\":true,\"first\":1,\"last\":2}}");
        List<String> starts = new ArrayList<>();
        List<String> ends = new ArrayList<>();
        WalkListener listener = new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                assertSame(input, event.getRootNode());
                assertEquals("/properties/outer/unevaluatedProperties", event.getEvaluationPath().toString());
                String path = event.getInstanceLocation().toString();
                starts.add(path);
                assertSame(input.at(path), event.getInstanceNode());
                if ("/outer/first".equals(path)) {
                    ((ObjectNode) event.getRootNode().get("outer")).put("added", false);
                }
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                ends.add(event.getInstanceLocation().toString());
                assertTrue(errors.isEmpty());
            }
        };
        Result result = schema.walk(input, true, context -> context.walkConfig(config ->
                config.keywordWalkHandler(KeywordWalkHandler.builder().keywordWalkListener("type", listener).build())));
        assertEquals(Arrays.asList("/outer/first", "/outer/last"), starts);
        assertEquals(starts, ends);
        assertTrue(input.get("outer").has("added"));
        assertTrue(result.getErrors().isEmpty());
        assertEquals(new HashSet<>(Arrays.asList("first", "last")), evaluatedProperties(result,
                new NodePath(PathType.JSON_POINTER).append("outer")));
    }

    @Test
    void walkHonorsChildSkipAndKeepsOtherErrors() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"unevaluatedProperties\":{\"type\":\"integer\"}}");
        WalkListener listener = new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                return "/skip".equals(event.getInstanceLocation().toString()) ? WalkFlow.SKIP : WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
            }
        };
        Result result = schema.walk("{\"skip\":false,\"check\":false}", InputFormat.JSON, true,
                context -> context.walkConfig(config -> config.keywordWalkHandler(
                        KeywordWalkHandler.builder().keywordWalkListener("type", listener).build())));
        assertEquals(1, result.getErrors().size());
        assertEquals("/check", result.getErrors().get(0).getInstanceLocation().toString());
        assertEquals("/unevaluatedProperties/type", result.getErrors().get(0).getEvaluationPath().toString());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void childValidatorReceivesOriginalRoot(boolean walk) throws IOException {
        JsonNode input = JsonMapperFactory.getInstance().readTree("{\"outer\":{\"extra\":1}}");
        List<String> visits = new ArrayList<>();
        Dialect dialect = Dialect.builder(Dialects.getDraft202012()).keyword(new AbstractKeyword("checkRoot") {
            @Override
            public KeywordValidator newValidator(SchemaLocation schemaLocation, JsonNode schemaNode,
                    Schema parentSchema, SchemaContext schemaContext) {
                return new AbstractKeywordValidator(this, schemaNode, schemaLocation) {
                    @Override
                    public void validate(ExecutionContext context, JsonNode node, JsonNode rootNode,
                            NodePath instanceLocation) {
                        assertSame(input, rootNode);
                        assertSame(input.at("/outer/extra"), node);
                        visits.add(instanceLocation.toString());
                    }
                };
            }
        }).build();
        Schema schema = SchemaRegistry.withDialect(dialect).getSchema("{\"properties\":{\"outer\":{\"unevaluatedProperties\":{\"checkRoot\":true}}}}");
        List<Error> errors = walk ? schema.walk(input, true).getErrors() : schema.validate(input);
        assertTrue(errors.isEmpty());
        assertEquals(Arrays.asList("/outer/extra"), visits);
    }

    @Test
    void successfulInnerWalkMarksPropertiesEvaluatedForOuterSchema() throws IOException {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema("{\"allOf\":[{\"properties\":{\"known\":true},"
                + "\"unevaluatedProperties\":{\"properties\":{\"added\":{\"default\":1}},\"required\":[\"added\"]}}],"
                + "\"unevaluatedProperties\":false}");
        JsonNode input = JsonMapperFactory.getInstance().readTree("{\"known\":true,\"extra\":{}}");
        Result result = schema.walk(input, true, context -> context.walkConfig(config -> config.applyDefaultsStrategy(
                ApplyDefaultsStrategy.builder().applyPropertyDefaults(true).build())));
        assertTrue(result.getErrors().isEmpty(), result.getErrors().toString());
        assertEquals(1, input.at("/extra/added").intValue());
    }

    @Test
    void nonValidatingWalkDoesNotApplyUnevaluatedPropertyDefaults() throws IOException {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(DEFAULT_SCHEMA);
        JsonNode input = JsonMapperFactory.getInstance().readTree("{\"extra\":{}}");
        Result result = schema.walk(input, false, context -> context.walkConfig(config -> config.applyDefaultsStrategy(
                ApplyDefaultsStrategy.builder().applyPropertyDefaults(true).build())));
        assertTrue(result.getErrors().isEmpty());
        assertEquals(JsonMapperFactory.getInstance().readTree("{\"extra\":{}}"), input);
    }

    @Test
    void falseSchemaRetainsParentLocationAndPropertyDiagnostic() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"properties\":{\"outer\":{\"unevaluatedProperties\":false}}}");
        String input = "{\"outer\":{\"extra\":1}}";
        List<Error> errors = schema.walk(input, InputFormat.JSON, true).getErrors();
        assertEquals(1, errors.size());
        Error error = errors.get(0);
        assertEquals("unevaluatedProperties", error.getKeyword());
        assertEquals("/outer", error.getInstanceLocation().toString());
        assertEquals("extra", error.getProperty());
    }

    @Test
    void falseSchemaFailFastDoesNotSnapshotAllProperties() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"unevaluatedProperties\":false}");
        AtomicInteger visited = new AtomicInteger();
        ObjectNode instance = new ObjectNode(JsonNodeFactory.instance) {
            @Override
            public Set<Entry<String, JsonNode>> properties() {
                Set<Entry<String, JsonNode>> fields = super.properties();
                return new AbstractSet<Entry<String, JsonNode>>() {
                    @Override
                    public Iterator<Entry<String, JsonNode>> iterator() {
                        Iterator<Entry<String, JsonNode>> iterator = fields.iterator();
                        return new Iterator<Entry<String, JsonNode>>() {
                            @Override
                            public boolean hasNext() {
                                return iterator.hasNext();
                            }

                            @Override
                            public Entry<String, JsonNode> next() {
                                visited.incrementAndGet();
                                return iterator.next();
                            }
                        };
                    }

                    @Override
                    public int size() {
                        return fields.size();
                    }
                };
            }
        };
        instance.put("first", 1);
        instance.put("second", 2);
        instance.put("third", 3);
        Result result = schema.walk(instance, true,
                context -> context.executionConfig(config -> config.failFast(true)));
        assertEquals(1, result.getErrors().size());
        assertEquals("first", result.getErrors().get(0).getProperty());
        assertEquals(1, visited.get());
    }
}
