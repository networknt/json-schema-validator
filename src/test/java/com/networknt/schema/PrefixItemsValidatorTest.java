package com.networknt.schema;

import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.keyword.PrefixItemsValidator;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.ApplyDefaultsStrategy;
import com.networknt.schema.walk.ItemWalkHandler;
import com.networknt.schema.walk.WalkListener;
import com.networknt.schema.walk.WalkConfig;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * This class handles exception case for {@link PrefixItemsValidator}
 */
class PrefixItemsValidatorTest extends AbstractJsonSchemaTestSuite {

    /**
     * this method create test cases from JSON and run those test cases with assertion
     */
    @Test
    void testEmptyPrefixItemsException() {
        Stream<DynamicNode> dynamicNodeStream = createTests(SpecificationVersion.DRAFT_7, "src/test/resources/prefixItemsException");
        dynamicNodeStream.forEach(
                dynamicNode -> {
                    assertThrows(SchemaException.class, () -> {
                        ((DynamicContainer) dynamicNode).getChildren().forEach(dynamicNode1 -> {
                        });
                    });
                }
        );
    }

    /**
     * Tests that the message contains the correct values when there are invalid
     * items.
     */
    @Test
    void messageInvalid() {
        String schemaData = "{\r\n"
                + "  \"$id\": \"https://www.example.org/schema\",\r\n"
                + "  \"prefixItems\": [{\"type\": \"string\"},{\"type\": \"integer\"}]"
                + "}";
        SchemaRegistryConfig config = SchemaRegistryConfig.builder().build();
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12, builder -> builder.schemaRegistryConfig(config));
        Schema schema = factory.getSchema(schemaData);
        String inputData = "[1, \"x\"]";
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertFalse(messages.isEmpty());
        Error message = messages.iterator().next();
        assertEquals("/prefixItems/0/type", message.getEvaluationPath().toString());
        assertEquals("https://www.example.org/schema#/prefixItems/0/type", message.getSchemaLocation().toString());
        assertEquals("/0", message.getInstanceLocation().toString());
        assertEquals("\"string\"", message.getSchemaNode().toString());
        assertEquals("1", message.getInstanceNode().toString());
        assertEquals("/0: integer found, string expected", message.toString());
        assertNull(message.getProperty());
    }

    /**
     * Tests that the message contains the correct values when there are invalid
     * items.
     */
    @Test
    void messageValid() {
        String schemaData = "{\r\n"
                + "  \"$id\": \"https://www.example.org/schema\",\r\n"
                + "  \"prefixItems\": [{\"type\": \"string\"},{\"type\": \"integer\"}]"
                + "}";
        SchemaRegistryConfig config = SchemaRegistryConfig.builder().build();
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12, builder -> builder.schemaRegistryConfig(config));
        Schema schema = factory.getSchema(schemaData);
        String inputData = "[\"x\", 1, 1]";
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertTrue(messages.isEmpty());
    }

    /**
     * Tests that the message contains the correct values when there are invalid
     * items.
     */
    @Test
    void messageInvalidAdditionalItems() {
        String schemaData = "{\r\n"
                + "  \"$id\": \"https://www.example.org/schema\",\r\n"
                + "  \"prefixItems\": [{\"type\": \"string\"},{\"type\": \"integer\"}],\r\n"
                + "  \"items\": false"
                + "}";
        SchemaRegistryConfig config = SchemaRegistryConfig.builder().build();
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12, builder -> builder.schemaRegistryConfig(config));
        Schema schema = factory.getSchema(schemaData);
        String inputData = "[\"x\", 1, 1, 2]";
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertFalse(messages.isEmpty());
        Error message = messages.iterator().next();
        assertEquals("/items", message.getEvaluationPath().toString());
        assertEquals("https://www.example.org/schema#/items", message.getSchemaLocation().toString());
        assertEquals("", message.getInstanceLocation().toString());
        assertEquals("false", message.getSchemaNode().toString());
        assertEquals("[\"x\",1,1,2]", message.getInstanceNode().toString());
        assertEquals(": index '2' is not defined in the schema and the schema does not allow additional items", message.toString());
        assertNull(message.getProperty());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void itemListenersSeeIndexForPresentAndMissingItems(boolean validate) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"prefixItems\":[{\"type\":\"string\"},{\"type\":\"string\"}]}");
        List<String> startPaths = new ArrayList<>();
        List<String> endPaths = new ArrayList<>();
        ItemWalkHandler handler = ItemWalkHandler.builder().itemWalkListener(new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                startPaths.add(event.getEvaluationPath().toString());
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                endPaths.add(event.getEvaluationPath().toString());
            }
        }).build();
        WalkConfig config = WalkConfig.builder().itemWalkHandler(handler).build();

        Result result = schema.walk("[\"a\"]", InputFormat.JSON, validate, context -> context.setWalkConfig(config));

        assertTrue(result.getErrors().isEmpty());
        List<String> expected = Arrays.asList("/prefixItems/0", "/prefixItems/1");
        assertEquals(expected, startPaths);
        assertEquals(expected, endPaths);
    }

    @Test
    void walkNull() {
        String schemaData = "{\n"
                + "  \"prefixItems\": [\n"
                + "    {\n"
                + "      \"type\": \"integer\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"type\": \"string\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"type\": \"integer\"\n"
                + "    }\n"
                + "  ]\n"
                + "}";
        ItemWalkHandler itemWalkHandler = ItemWalkHandler.builder().itemWalkListener(new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent walkEvent) {
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent walkEvent, List<Error> errors) {
                @SuppressWarnings("unchecked")
                List<WalkEvent> items = (List<WalkEvent>) walkEvent.getExecutionContext()
                        .getCollectorContext()
                        .getData()
                        .computeIfAbsent("items", key -> new ArrayList<NodePath>());
                items.add(walkEvent);
            }
        }).build();
        WalkConfig walkConfig = WalkConfig.builder().itemWalkHandler(itemWalkHandler).build();

        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        Result result = schema.walk(null, true, 
                executionContext -> executionContext.setWalkConfig(walkConfig));
        assertTrue(result.getErrors().isEmpty());
        
        @SuppressWarnings("unchecked")
        List<WalkEvent> items = (List<WalkEvent>) result.getExecutionContext().getCollectorContext().get("items");
        assertEquals(3, items.size());
        assertEquals("/0", items.get(0).getInstanceLocation().toString());
        assertEquals("prefixItems", items.get(0).getKeyword());
        assertEquals("#/prefixItems/0", items.get(0).getSchema().getSchemaLocation().toString());
        assertEquals("/1", items.get(1).getInstanceLocation().toString());
        assertEquals("prefixItems", items.get(1).getKeyword());
        assertEquals("#/prefixItems/1", items.get(1).getSchema().getSchemaLocation().toString());
        assertEquals("/2", items.get(2).getInstanceLocation().toString());
        assertEquals("prefixItems", items.get(2).getKeyword());
        assertEquals("#/prefixItems/2", items.get(2).getSchema().getSchemaLocation().toString());
    }

    @Test
    void walkDefaults() throws JsonProcessingException {
        String schemaData = "{\n"
                + "  \"prefixItems\": [\n"
                + "    {\n"
                + "      \"type\": \"integer\",\n"
                + "      \"default\": 1\n"
                + "    },\n"
                + "    {\n"
                + "      \"type\": \"string\",\n"
                + "      \"default\": \"2\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"type\": \"integer\",\n"
                + "      \"default\": 3\n"
                + "    }\n"
                + "  ]\n"
                + "}";
        
        ItemWalkHandler itemWalkHandler = ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent walkEvent) {
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent walkEvent, List<Error> errors) {
                        @SuppressWarnings("unchecked")
                        List<WalkEvent> items = (List<WalkEvent>) walkEvent.getExecutionContext().getCollectorContext()
                                .getData().computeIfAbsent("items", key -> new ArrayList<NodePath>());
                        items.add(walkEvent);
                    }
                }).build();
        WalkConfig walkConfig = WalkConfig.builder().applyDefaultsStrategy(new ApplyDefaultsStrategy(true, true, true))
                .itemWalkHandler(itemWalkHandler).build();

        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        JsonNode input = JsonMapperFactory.getInstance().readTree("[null, null]");
        Result result = schema.walk(input, true,
                executionContext -> executionContext.setWalkConfig(walkConfig));
        assertTrue(result.getErrors().isEmpty());
        
        @SuppressWarnings("unchecked")
        List<WalkEvent> items = (List<WalkEvent>) result.getExecutionContext().getCollectorContext().get("items");
        assertEquals(3, items.size());
        assertEquals("/0", items.get(0).getInstanceLocation().toString());
        assertEquals("prefixItems", items.get(0).getKeyword());
        assertEquals("#/prefixItems/0", items.get(0).getSchema().getSchemaLocation().toString());
        assertEquals("/1", items.get(1).getInstanceLocation().toString());
        assertEquals("prefixItems", items.get(1).getKeyword());
        assertEquals("#/prefixItems/1", items.get(1).getSchema().getSchemaLocation().toString());
        assertEquals("/2", items.get(2).getInstanceLocation().toString());
        assertEquals("prefixItems", items.get(2).getKeyword());
        assertEquals("#/prefixItems/2", items.get(2).getSchema().getSchemaLocation().toString());
    }
}
