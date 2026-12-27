package com.networknt.schema.keyword;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.ExecutionConfig;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.SchemaContext;

/**
 * {@link KeywordValidator} for writeOnly.
 */
public class WriteOnlyValidator extends BaseKeywordValidator {
    private static final Logger logger = LoggerFactory.getLogger(WriteOnlyValidator.class);

    public WriteOnlyValidator(SchemaLocation schemaLocation, JsonNode schemaNode, Schema parentSchema, SchemaContext schemaContext) {
        super(KeywordType.WRITE_ONLY, schemaNode, schemaLocation, parentSchema, schemaContext);
        logger.debug("Loaded WriteOnlyValidator for property {} as {}", parentSchema, "write mode");
    }

    boolean isRestricted(ExecutionConfig config) {
        return Boolean.TRUE.equals(config.getWriteOnly())
                && (!getSchemaNode().isBoolean() || getSchemaNode().booleanValue());
    }

    @Override
    public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode, NodePath instanceLocation) {
        
        if (isRestricted(executionContext.getExecutionConfig())) {
            executionContext.addError(error().instanceNode(node).instanceLocation(instanceLocation)
                    .evaluationPath(executionContext.getEvaluationPath()).locale(executionContext.getExecutionConfig().getLocale())
                    .build());
        } 
    }

}
