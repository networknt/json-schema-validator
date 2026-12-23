/*
 * Copyright (c) 2023 the original author or authors.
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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.networknt.schema.annotation.Annotations;
import com.networknt.schema.keyword.DiscriminatorState;
import com.networknt.schema.path.NodePath;
//import com.networknt.schema.result.InstanceResults;
import com.networknt.schema.walk.WalkConfig;

/**
 * Stores the execution context for the validation run.
 */
public class ExecutionContext {
    // Contexts are confined to one execution at a time. Cached schemas own no accounting.
    private EvaluationState evaluationState;
    private ValidationLimitExceededException evaluationAbort;

    private static final class EvaluationState {
        private final long maxSteps;
        private final int maxDepth;
        private final int maxErrors;
        private long admittedSteps;
        private long activeDepth;

        private EvaluationState(ExecutionConfig config) {
            this.maxSteps = config.getMaxEvaluationSteps();
            this.maxDepth = config.getMaxEvaluationDepth();
            this.maxErrors = config.getMaxErrors();
        }
    }

    void enterEvaluation(SchemaLocation schemaLocation, NodePath instanceLocation, NodePath rootPath) {
        checkEvaluationAborted();
        if (evaluationState == null) {
            if (!evaluationSchema.isEmpty()) {
                // An execution that started unlimited stays unlimited, even if a
                // callback changes configuration. No per-execution state is allocated.
                return;
            }
            if (getExecutionConfig().getMaxEvaluationSteps() == 0
                    && getExecutionConfig().getMaxEvaluationDepth() == 0
                    && getExecutionConfig().getMaxErrors() == 0) {
                evaluationPath = rootPath;
                return;
            }
            evaluationState = new EvaluationState(getExecutionConfig());
        }
        EvaluationState state = evaluationState;
        NodePath path = state.activeDepth == 0 || evaluationPath == null ? rootPath : evaluationPath;
        if (state.maxDepth != 0 && state.activeDepth >= state.maxDepth) {
            abortEvaluation(ValidationLimitExceededException.LimitKind.EVALUATION_DEPTH, state.maxDepth,
                    schemaLocation, instanceLocation, path);
        }
        admitStep(schemaLocation, instanceLocation, path, null);
        state.activeDepth++;
        // Only the outermost admitted entry initializes the path. Reentrant convenience
        // calls must retain the active path and budget.
        evaluationPath = path;
    }

    void admitKeyword(SchemaLocation schemaLocation, NodePath instanceLocation, String keyword) {
        checkEvaluationAborted();
        admitStep(schemaLocation, instanceLocation, evaluationPath, keyword);
    }

    boolean isEvaluationLimited() {
        return evaluationState != null;
    }

    private void admitStep(SchemaLocation schemaLocation, NodePath instanceLocation, NodePath path, String keyword) {
        EvaluationState state = evaluationState;
        if (state.maxSteps != 0 && state.admittedSteps >= state.maxSteps) {
            abortEvaluation(ValidationLimitExceededException.LimitKind.EVALUATION_STEPS, state.maxSteps,
                    schemaLocation, instanceLocation, keyword == null ? path : path.append(keyword));
        }
        if (state.admittedSteps != Long.MAX_VALUE) {
            state.admittedSteps++;
        }
    }

    private void abortEvaluation(ValidationLimitExceededException.LimitKind kind, long limit,
            SchemaLocation schemaLocation, NodePath instanceLocation, NodePath path) {
        evaluationAbort = new ValidationLimitExceededException(kind, limit, evaluationState.admittedSteps,
                evaluationState.activeDepth, schemaLocation, instanceLocation, path);
        throw evaluationAbort;
    }

    void exitEvaluation() {
        if (evaluationState == null) {
            return;
        }
        if (--evaluationState.activeDepth == 0) {
            evaluationState = null;
        }
        // Also catches extensions that swallowed exhaustion on the last dispatch.
        checkEvaluationAborted();
    }

    void checkEvaluationAborted() {
        if (evaluationAbort != null) {
            throw evaluationAbort;
        }
    }

    /**
     * Indicates that evaluation stopped without a validity verdict. In particular,
     * post-walk listeners must check this before interpreting their error slice.
     *
     * @return true once this context has exhausted a limit
     */
    public boolean isEvaluationAborted() {
        return evaluationAbort != null;
    }

    /**
     * Gets the incomplete-execution outcome, including the denied attempt's locations.
     * This remains available during unwinding and after the context becomes terminal.
     *
     * @return the limit exception, or null if no limit was exhausted
     */
    public ValidationLimitExceededException getEvaluationAbort() {
        return evaluationAbort;
    }

    void preserveEvaluationAbort(Throwable failure) {
        if (evaluationAbort != null) {
            if (failure != evaluationAbort) {
                evaluationAbort.addSuppressed(failure);
            }
            throw evaluationAbort;
        }
    }

    private ExecutionConfig executionConfig;
    private WalkConfig walkConfig = null;
    private CollectorContext collectorContext = null;

    private Annotations annotations = null;
//    private InstanceResults instanceResults = null;
    private List<Error> errors = new ArrayList<>();

    private final DiscriminatorMapping discriminatorMapping;

    NodePath evaluationPath;
    final ArrayDeque<Schema> evaluationSchema = new ArrayDeque<>();
    final ArrayDeque<Object> evaluationSchemaPath = new ArrayDeque<>();
    
    public NodePath getEvaluationPath() {
        return evaluationPath;
    }

    public void evaluationPathAddLast(String token) {
        this.evaluationPath = evaluationPath.append(token);
    }
    
    public void evaluationPathAddLast(int token) {
        this.evaluationPath = evaluationPath.append(token);
    }

    public void evaluationPathRemoveLast() {
        this.evaluationPath = evaluationPath.getParent();
    }


    public ArrayDeque<Schema> getEvaluationSchema() {
        return evaluationSchema;
    }
    
    public ArrayDeque<Object> getEvaluationSchemaPath() {
        return evaluationSchemaPath;
    }

    public Map<NodePath, DiscriminatorState> getDiscriminatorMapping() {
		return discriminatorMapping;
	}

    /**
     * Opens an alternative branch's discriminator scope. Newly inserted descendant
     * states are discarded on close; existing states and states at this location
     * are retained. Use with try-with-resources so exceptional exits also unwind.
     *
     * @param location the alternative's instance location
     * @param enabled whether discriminator isolation is enabled by the validator
     * @return the scope to close after evaluating the branch, or a shared no-op scope
     */
    public DiscriminatorScope openDiscriminatorScope(NodePath location, boolean enabled) {
        return enabled ? new DiscriminatorScope(discriminatorMapping, location) : DiscriminatorScope.NONE;
    }

    /**
     * Lifetime of discriminator state introduced by an alternative branch.
     */
    public static final class DiscriminatorScope implements AutoCloseable {
        private static final DiscriminatorScope NONE = new DiscriminatorScope();

        private final DiscriminatorMapping mapping;
        private final NodePath location;
        private final int start;
        private boolean closed;

        private DiscriminatorScope() {
            this.mapping = null;
            this.location = null;
            this.start = 0;
            this.closed = true;
        }

        private DiscriminatorScope(DiscriminatorMapping mapping, NodePath location) {
            this.mapping = mapping;
            this.location = location;
            this.start = mapping.begin();
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                mapping.end(location, start);
            }
        }
    }

	/**
     * This is used during the execution to determine if the validator should fail fast.
     * <p>
     * This valid is determined by the previous validator.
     */
    private Boolean failFast = null;

    /**
     * Creates an execution context.
     */
    public ExecutionContext() {
        this(ExecutionConfig.getInstance(), null);
    }

    /**
     * Creates an execution context.
     * 
     * @param collectorContext the collector context
     */
    public ExecutionContext(CollectorContext collectorContext) {
        this(ExecutionConfig.getInstance(), collectorContext);
    }

    /**
     * Creates an execution context.
     * 
     * @param executionConfig the execution configuration
     */
    public ExecutionContext(ExecutionConfig executionConfig) {
        this(executionConfig, null);
    }

    /**
     * Creates an execution context.
     * 
     * @param executionConfig  the execution configuration
     * @param collectorContext the collector context
     */
    public ExecutionContext(ExecutionConfig executionConfig, CollectorContext collectorContext) {
        this.collectorContext = collectorContext;
        this.executionConfig = executionConfig;
        this.discriminatorMapping = new DiscriminatorMapping(new HashMap<>());
    }

    /**
     * Sets the walk configuration.
     * 
     * @param walkConfig the walk configuration
     */
    public void setWalkConfig(WalkConfig walkConfig) {
        this.walkConfig = walkConfig;
    }

    /**
     * Gets the walk configuration.
     * 
     * @return the walk configuration
     */
    public WalkConfig getWalkConfig() {
        if (this.walkConfig == null) {
            this.walkConfig = WalkConfig.getInstance();
        }
        return this.walkConfig;
    }

    /**
     * Gets the collector context.
     * 
     * @return the collector context
     */
    public CollectorContext getCollectorContext() {
        if (this.collectorContext == null) {
            this.collectorContext = new CollectorContext();
        }
        return this.collectorContext;
    }

    /**
     * Sets the collector context.
     * 
     * @param collectorContext the collector context
     */
    public void setCollectorContext(CollectorContext collectorContext) {
        this.collectorContext = collectorContext;
    }

    /**
     * Gets the execution configuration.
     * 
     * @return the execution configuration
     */
    public ExecutionConfig getExecutionConfig() {
        return executionConfig;
    }

    /**
     * Sets the execution configuration.
     * 
     * @param executionConfig the execution configuration
     */
    public void setExecutionConfig(ExecutionConfig executionConfig) {
        this.executionConfig = executionConfig;
    }

    public Annotations getAnnotations() {
        checkEvaluationAborted();
        if (this.annotations == null) {
            this.annotations = new Annotations();
        }
        return annotations;
    }

//    public InstanceResults getInstanceResults() {
//        if (this.instanceResults == null) {
//            this.instanceResults = new InstanceResults();
//        }
//        return instanceResults;
//    }

    /**
     * Determines if the validator should immediately throw a fail fast exception if
     * an error has occurred.
     * <p>
     * This defaults to the execution config fail fast at the start of the execution.
     * 
     * @return true if fail fast
     */
    public boolean isFailFast() {
        if (this.failFast == null) {
            this.failFast = getExecutionConfig().isFailFast();
        }
        return failFast;
    }

    /**
     * Sets if the validator should immediately throw a fail fast exception if an
     * error has occurred.
     * 
     * @param failFast true to fail fast
     */
    public void setFailFast(boolean failFast) {
        this.failFast = failFast;
    }

    /**
     * Gets the current assertion diagnostics. Exhausted contexts have no result.
     * Previously obtained references must be discarded if evaluation aborts.
     *
     * @return the assertion diagnostics
     * @throws ValidationLimitExceededException if evaluation was aborted
     */
    public List<Error> getErrors() {
        checkEvaluationAborted();
        return this.errors;
    }

    /**
     * The error cap for the active execution. Like steps and depth it is
     * snapshotted when the execution starts, so a callback cannot change,
     * disable or enable it partway through; an execution that started
     * unlimited (no state, but a schema frame is active) stays unlimited.
     * Outside an execution the live configuration applies.
     */
    private int activeMaxErrors() {
        if (evaluationState != null) {
            return evaluationState.maxErrors;
        }
        return evaluationSchema.isEmpty() ? getExecutionConfig().getMaxErrors() : 0;
    }

    /**
     * Appends to a list other than the current error list (for example the
     * outer list a branch validator is collecting into), enforcing the cap on
     * each append instead of only when the list is restored.
     */
    public void addError(List<Error> target, Error error) {
        checkEvaluationAborted();
        int maxErrors = activeMaxErrors();
        if (maxErrors != 0 && target.size() >= maxErrors) {
            abortErrorLimit(maxErrors, error.getSchemaLocation(), error.getInstanceLocation(),
                    error.getEvaluationPath());
        }
        target.add(error);
    }

    /**
     * Checks errors accumulated outside the current error list (for example
     * anyOf/oneOf branch errors) as they are merged, so the accumulated list
     * cannot grow without bound before it is restored to the outer list.
     *
     * @param accumulated the accumulated errors
     * @param baseSize errors already present in the outer list
     */
    public void checkCollectedErrors(List<Error> accumulated, int baseSize) {
        checkEvaluationAborted();
        int maxErrors = activeMaxErrors();
        if (maxErrors != 0 && baseSize + accumulated.size() > maxErrors) {
            Error overCap = accumulated.get(Math.max(0, maxErrors - baseSize));
            abortErrorLimit(maxErrors, overCap.getSchemaLocation(), overCap.getInstanceLocation(),
                    overCap.getEvaluationPath());
        }
    }

    public void addError(Error error) {
        checkEvaluationAborted();
        int maxErrors = activeMaxErrors();
        if (maxErrors != 0 && this.errors.size() >= maxErrors) {
            abortErrorLimit(maxErrors, error.getSchemaLocation(), error.getInstanceLocation(),
                    error.getEvaluationPath());
        }
        this.errors.add(error);
        if (this.isFailFast()) {
            throw new FailFastAssertionException(error);
        }
    }

    public void setErrors(List<Error> errors) {
        int maxErrors = activeMaxErrors();
        if (maxErrors != 0 && errors.size() > maxErrors && evaluationAbort == null) {
            // Branch validators merge collected branch errors into the outer
            // list with addAll and restore it here, bypassing addError. Take
            // the locations from the first error over the cap.
            this.errors = errors;
            Error overCap = errors.get(maxErrors);
            abortErrorLimit(maxErrors, overCap.getSchemaLocation(), overCap.getInstanceLocation(),
                    overCap.getEvaluationPath());
        }
        this.errors = errors;
    }

    private void abortErrorLimit(int maxErrors, SchemaLocation schemaLocation, NodePath instanceLocation,
            NodePath evaluationPath) {
        evaluationAbort = new ValidationLimitExceededException(
                ValidationLimitExceededException.LimitKind.ERRORS, maxErrors,
                evaluationState == null ? 0 : evaluationState.admittedSteps,
                evaluationState == null ? 0 : evaluationState.activeDepth,
                schemaLocation, instanceLocation, evaluationPath);
        throw evaluationAbort;
    }

    /**
     * Customize the execution configuration.
     *
     * @param customizer the customizer
     */
    public void executionConfig(Consumer<ExecutionConfig.Builder> customizer) {
    	ExecutionConfig.Builder builder = ExecutionConfig.builder(this.getExecutionConfig());
    	customizer.accept(builder);
    	this.executionConfig = builder.build();
    }

    /**
     * Customize the walk configuration.
     * 
     * @param customizer the customizer
     */
    public void walkConfig(Consumer<WalkConfig.Builder> customizer) {
    	WalkConfig.Builder builder = WalkConfig.builder(this.getWalkConfig());
    	customizer.accept(builder);
    	this.walkConfig = builder.build();
    }
    
    boolean unevaluatedPropertiesPresent = false;
    
    boolean unevaluatedItemsPresent = false;
    
    public boolean isUnevaluatedPropertiesPresent() {
        return this.unevaluatedPropertiesPresent;
    }
    
    public boolean isUnevaluatedItemsPresent() {
        return this.unevaluatedItemsPresent;
    }
    
    public void setUnevaluatedPropertiesPresent(boolean set) {
        this.unevaluatedPropertiesPresent = set;
    }
    
    public void setUnevaluatedItemsPresent(boolean set) {
        this.unevaluatedItemsPresent = set;
    }
}
