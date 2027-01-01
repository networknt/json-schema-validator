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
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import tools.jackson.databind.JsonNode;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.annotation.Annotations;
import com.networknt.schema.keyword.DiscriminatorState;
import com.networknt.schema.regex.RegexStepBudget;
import com.networknt.schema.regex.RegularExpression;
import com.networknt.schema.path.NodePath;
//import com.networknt.schema.result.InstanceResults;
import com.networknt.schema.walk.ApplyDefaultsStrategy;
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
        private final long maxRegexSteps;
        private final int maxErrors;
        private final List<Error> resultErrors;
        private long admittedSteps;
        private long activeDepth;
        private long regexSteps;

        private EvaluationState(ExecutionConfig config, List<Error> resultErrors) {
            this.maxSteps = config.getMaxEvaluationSteps();
            this.maxDepth = config.getMaxEvaluationDepth();
            this.maxRegexSteps = config.getMaxRegexSteps();
            this.maxErrors = config.getMaxErrors();
            this.resultErrors = resultErrors;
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
                    && getExecutionConfig().getMaxRegexSteps() == 0
                    && getExecutionConfig().getMaxErrors() == 0) {
                evaluationPath = rootPath;
                return;
            }
            evaluationState = new EvaluationState(getExecutionConfig(), errors);
            // A reused context may already contain errors from an earlier run.
            checkResultSize();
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

    /**
     * Returns the regular-expression step budget for this execution, or null
     * when no regex budget is configured. The budget is shared by every
     * {@code pattern} and {@code patternProperties} match in the execution;
     * exhausting it aborts the execution like the other limits, so a match
     * that runs out of budget is never reported as a pass or a failure.
     *
     * @param schemaLocation schema location of the pattern being matched
     * @param instanceLocation instance location of the value being matched
     * @return the shared budget, or null if regex work is unlimited
     */
    public RegexStepBudget regexStepBudget(SchemaLocation schemaLocation, NodePath instanceLocation) {
        checkEvaluationAborted();
        EvaluationState state = evaluationState;
        if (state == null) {
            if (!evaluationSchema.isEmpty() || getExecutionConfig().getMaxRegexSteps() == 0) {
                // An execution that started unlimited stays unlimited, even if
                // a callback changes configuration.
                return null;
            }
            // No schema entry owns this call (for example a direct
            // KeywordValidator.validate invocation): use a temporary budget
            // for this match only. Storing it on the context would leak the
            // spent steps and the configuration snapshot into later calls,
            // because only exitEvaluation clears the stored state.
            state = new EvaluationState(getExecutionConfig(), errors);
        }
        if (state.maxRegexSteps == 0) {
            return null;
        }
        EvaluationState budgetState = state;
        return () -> {
            if (budgetState.regexSteps >= budgetState.maxRegexSteps) {
                evaluationAbort = new ValidationLimitExceededException(
                        ValidationLimitExceededException.LimitKind.REGEX_STEPS, budgetState.maxRegexSteps,
                        budgetState.admittedSteps, budgetState.activeDepth, schemaLocation, instanceLocation,
                        evaluationPath);
                throw evaluationAbort;
            }
            budgetState.regexSteps++;
        };
    }

    /**
     * Matches a regular expression under this execution's regex step budget.
     * A regex-engine stack overflow gives the same limit abort if a budget is
     * configured, and a {@link SchemaException} otherwise.
     * Shared by {@code pattern}, {@code patternProperties} and the sibling
     * {@code patternProperties} check in {@code additionalProperties}, so
     * every such match is metered and fails the same way.
     *
     * @param pattern the compiled pattern
     * @param regex the regular expression the pattern was compiled from, for
     *              the exception message
     * @param value the value to match
     * @param schemaLocation schema location of the pattern being matched
     * @param instanceLocation instance location of the value being matched
     * @return true if the value matches
     */
    public boolean matchesRegex(RegularExpression pattern, String regex, String value,
            SchemaLocation schemaLocation, NodePath instanceLocation) {
        try {
            return pattern.matches(value, regexStepBudget(schemaLocation, instanceLocation));
        } catch (StackOverflowError e) {
            // Deeply nested repetition recurses once per repetition in
            // java.util.regex; with a regex budget configured this is the
            // same incomplete-execution outcome as exhausting the budget.
            ValidationLimitExceededException abort = regexStackOverflowAbort(schemaLocation, instanceLocation, e);
            if (abort != null) {
                throw abort;
            }
            // Fail closed: false would be read as a real non-match, for
            // example by an enclosing not, if or oneOf.
            throw new SchemaException("Pattern '" + regex + "' could not be evaluated for a value of length "
                    + value.length() + ": stack overflow during regular expression matching");
        }
    }

    /**
     * Converts a {@link StackOverflowError} from a regex engine into the
     * terminal limit outcome, for use when a regex budget is configured.
     * Deeply nested repetition recurses once per repetition in
     * {@code java.util.regex}, so the stack can run out before the step
     * budget does; either way the execution has no validity verdict.
     *
     * @param schemaLocation schema location of the pattern being matched
     * @param instanceLocation instance location of the value being matched
     * @param failure the stack overflow raised by the regex engine
     * @return the limit exception to throw, or null if no regex budget is
     *         configured and the caller should rethrow {@code failure}
     */
    public ValidationLimitExceededException regexStackOverflowAbort(SchemaLocation schemaLocation,
            NodePath instanceLocation, StackOverflowError failure) {
        // A direct keyword-validator call has no stored state; its temporary
        // budget comes from the live configuration, as in regexStepBudget.
        long maxRegexSteps = evaluationState != null ? evaluationState.maxRegexSteps
                : evaluationSchema.isEmpty() ? getExecutionConfig().getMaxRegexSteps() : 0;
        if (maxRegexSteps == 0) {
            return null;
        }
        evaluationAbort = new ValidationLimitExceededException(
                ValidationLimitExceededException.LimitKind.REGEX_STEPS, maxRegexSteps,
                evaluationState == null ? 0 : evaluationState.admittedSteps,
                evaluationState == null ? 0 : evaluationState.activeDepth, schemaLocation, instanceLocation,
                evaluationPath);
        evaluationAbort.addSuppressed(failure);
        return evaluationAbort;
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
            try {
                // Also catch direct mutations of the result list or a listener's subList.
                if (evaluationAbort == null) {
                    checkResultSize();
                }
            } finally {
                evaluationState = null;
            }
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
            if (failure != evaluationAbort && !referencesAbort(failure)) {
                evaluationAbort.addSuppressed(failure);
            }
            throw evaluationAbort;
        }
    }

    // A reference back to the abort would leave its serialization proxy in the
    // throwable graph during deserialization. Other failures may be cyclic too.
    private boolean referencesAbort(Throwable failure) {
        IdentityHashMap<Throwable, Boolean> seen = new IdentityHashMap<>();
        ArrayDeque<Throwable> pending = new ArrayDeque<>();
        pending.push(failure);
        while (!pending.isEmpty()) {
            Throwable current = pending.pop();
            if (current == evaluationAbort) {
                return true;
            }
            if (seen.put(current, Boolean.TRUE) == null) {
                Throwable cause = current.getCause();
                if (cause != null) {
                    pending.push(cause);
                }
                for (Throwable suppressed : current.getSuppressed()) {
                    pending.push(suppressed);
                }
            }
        }
        return false;
    }

    private ExecutionConfig executionConfig;
    private WalkConfig walkConfig = null;
    private CollectorContext collectorContext = null;

    private EvaluationAnnotations annotations = null;
//    private InstanceResults instanceResults = null;
    private List<Error> errors = new ArrayList<>();
    // The active schema's list, even while a keyword installs a temporary one.
    List<Error> evaluationErrors;

    private DiscriminatorMapping discriminatorMapping;

    NodePath evaluationPath;
    final ArrayDeque<Schema> evaluationSchema = new ArrayDeque<>();
    final ArrayDeque<Object> evaluationSchemaPath = new ArrayDeque<>();

    private SingletonFrame singletonFrame;

    private static final class SingletonFrame {
        private final Schema schema;
        private final JsonNode node;
        private final JsonNode rootNode;
        private final NodePath instanceLocation;
        private final NodePath itemLocation;
        private final SingletonFrame parent;

        SingletonFrame(Schema schema, JsonNode node, JsonNode rootNode, NodePath instanceLocation,
                SingletonFrame parent) {
            this.schema = schema;
            this.node = node;
            this.rootNode = rootNode;
            this.instanceLocation = instanceLocation;
            this.itemLocation = instanceLocation.append(0);
            this.parent = parent;
        }

        boolean containsItem(NodePath location) {
            return location.startsWith(itemLocation);
        }
    }

    /**
     * Enters a loose singleton array unless the same schema is already treating
     * the same instance as a singleton on the active descent.
     * Unlike real array items, singleton descent does not consume an instance.
     * A successful entry must be paired with {@link #exitSingletonArray()} in a finally block.
     *
     * @param schema schema owning the array keyword
     * @param node the original non-array instance
     * @param rootNode the root of the instance being evaluated
     * @param instanceLocation the original instance location before singleton descent
     * @return true if the singleton evaluation was entered
     */
    public boolean enterSingletonArray(Schema schema, JsonNode node, JsonNode rootNode, NodePath instanceLocation) {
        for (SingletonFrame frame = singletonFrame; frame != null; frame = frame.parent) {
            // Jackson can share the same scalar node between distinct instance locations.
            if (frame.node == node && frame.rootNode == rootNode
                    && (frame.instanceLocation.equals(instanceLocation) || frame.containsItem(instanceLocation))
                    && sameSingletonSchema(frame.schema, schema)) {
                return false;
            }
        }
        singletonFrame = new SingletonFrame(schema, node, rootNode, instanceLocation, singletonFrame);
        return true;
    }

    /**
     * Exits a successfully entered singleton evaluation.
     */
    public void exitSingletonArray() {
        singletonFrame = singletonFrame.parent;
    }

    private static boolean sameSingletonSchema(Schema first, Schema second) {
        if (first == second) {
            return true;
        }
        SchemaLocation location = first.getSchemaLocation();
        SchemaContext a = first.getSchemaContext();
        SchemaContext b = second.getSchemaContext();
        if (!location.equals(second.getSchemaLocation())
                || a.getSchemaRegistry() != b.getSchemaRegistry()
                || !Objects.equals(a.getDialect().getId(), b.getDialect().getId())
                || a.getDialect().getSpecificationVersion() != b.getDialect().getSpecificationVersion()) {
            return false;
        }
        // Copies within one document can share their schema node. Separate anonymous
        // documents must not compare equal merely because they have the same location.
        if (a.getSchemaResources() == b.getSchemaResources() && first.getSchemaNode() == second.getSchemaNode()) {
            return true;
        }
        // Without registry caching, a reference may reload the same identified resource.
        // Compare its content as well as its location, since callers can load different
        // schemas at the same location. An empty IRI is not a resource identifier.
        AbsoluteIri iri = location.getAbsoluteIri();
        return iri != null && !iri.toString().isEmpty()
                && first.getSchemaNode().equals(second.getSchemaNode())
                && first.findSchemaResourceRoot().getSchemaNode().equals(second.findSchemaResourceRoot().getSchemaNode());
    }

    // Only active, non-validating walks participate. A sibling reference is free
    // to revisit the same schema once the previous branch returns.
    WalkFrame walkFrame;

    static final class WalkFrame {
        private final Schema schema;
        private final JsonNode node;
        private final NodePath instance;
        private final WalkFrame parent;

        WalkFrame(Schema schema, JsonNode node, NodePath instance, WalkFrame parent) {
            this.schema = schema;
            this.node = node;
            this.instance = instance;
            this.parent = parent;
        }

        boolean contains(Schema target, JsonNode input, NodePath location) {
            // Anonymous schemas can share a location, and a keyword can walk
            // decoded content at the original input's location.
            for (WalkFrame frame = this; frame != null && frame.instance.equals(location); frame = frame.parent) {
                if (frame.node == input && frame.schema.getSchemaNode() == target.getSchemaNode()
                        && frame.schema.getSchemaLocation().equals(target.getSchemaLocation())) {
                    return true;
                }
            }
            return false;
        }
    }
    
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

    NestedEvaluation nestedEvaluation(OutputFormat<?> format) {
        checkEvaluationAborted();
        return evaluationSchema.isEmpty() ? null : new NestedEvaluation(format);
    }

    // A formatted call from a keyword or listener shares the active budget.
    // Restore both the configuration and the possibly unset fail-fast override.
    final class NestedEvaluation implements AutoCloseable {
        private final ExecutionConfig callerConfig = executionConfig;
        private final Boolean callerFailFast = failFast;
        private final NodePath callerPath = evaluationPath;
        private final List<Error> callerErrors = errors;
        private final WalkConfig callerWalkConfig = walkConfig;
        private final WalkFrame callerWalkFrame = walkFrame;
        private final SingletonFrame callerSingletonFrame = singletonFrame;
        private EvaluationAnnotations callerAnnotations = annotations;
        private final DiscriminatorMapping callerMapping = discriminatorMapping;
        private final boolean predicate;
        private final boolean structuredOutput;

        private NestedEvaluation(OutputFormat<?> format) {
            predicate = format instanceof OutputFormat.Boolean || format instanceof OutputFormat.Flag;
            structuredOutput = format instanceof OutputFormat.List || format instanceof OutputFormat.Hierarchical;
            // Formatted calls evaluate independent nodes at the same root instance location.
            walkFrame = null;
            singletonFrame = null;
            discriminatorMapping = new DiscriminatorMapping(new HashMap<>());
            errors = new ArrayList<>();
            failFast = null;
            if (predicate || structuredOutput) {
                annotations = null;
            }
        }

        // Format only this call's errors. Publish them only after successful formatting.
        void complete() {
            checkEvaluationAborted();
            // Structured output formats must see only this call's annotations. After
            // formatting, publish them to the parent for unevaluated keywords and rollback.
            if (structuredOutput && annotations != null) {
                if (callerAnnotations == null) {
                    callerAnnotations = annotations;
                } else {
                    callerAnnotations.merge(annotations);
                }
            }
            if (errors.isEmpty()) {
                return;
            }
            // A keyword may explicitly install a private list to inspect a probe's diagnostics.
            if (callerErrors != evaluationErrors) {
                mergeErrors(callerErrors, errors);
            } else if (!predicate) {
                if (callerFailFast != null ? callerFailFast : callerConfig.isFailFast()) {
                    Error first = errors.get(0);
                    appendError(callerErrors, first);
                    throw new FailFastAssertionException(first);
                }
                mergeErrors(callerErrors, errors);
            }
        }

        @Override
        public void close() {
            walkConfig = callerWalkConfig;
            walkFrame = callerWalkFrame;
            singletonFrame = callerSingletonFrame;
            discriminatorMapping = callerMapping;
            if (predicate || structuredOutput) {
                annotations = callerAnnotations;
            }
            executionConfig = callerConfig;
            failFast = callerFailFast;
            evaluationPath = callerPath;
            errors = callerErrors;
        }
    }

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
     * Gets the effective defaults strategy for the current instance location.
     * A synthesized singleton must not cause defaults to mutate the original
     * instance. Suppression is limited to its item subtree; independent
     * formatted evaluations, sibling walks and separate roots retain defaults.
     *
     * @param rootNode the root of the instance being walked
     * @param instanceLocation the location being walked
     * @return the effective defaults strategy
     */
    public ApplyDefaultsStrategy getApplyDefaultsStrategy(JsonNode rootNode, NodePath instanceLocation) {
        for (SingletonFrame frame = singletonFrame; frame != null; frame = frame.parent) {
            if (frame.rootNode == rootNode && frame.containsItem(instanceLocation)) {
                return ApplyDefaultsStrategy.EMPTY_APPLY_DEFAULTS_STRATEGY;
            }
        }
        return getWalkConfig().getApplyDefaultsStrategy();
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

    // Keep insertion order across instance locations without changing the output map.
    // Successful children remain pending until their enclosing schemas have succeeded.
    private static final class EvaluationAnnotations extends Annotations {
        private final List<Annotation> pending = new ArrayList<>();

        void merge(EvaluationAnnotations child) {
            for (List<Annotation> group : child.asMap().values()) {
                for (Annotation annotation : group) {
                    super.put(annotation);
                }
            }
            // Failed branches already invalidated and removed their pending entries.
            pending.addAll(child.pending);
        }

        @Override
        public void put(Annotation annotation) {
            super.put(annotation);
            pending.add(annotation);
        }
    }

    int annotationMark() {
        return annotations == null ? 0 : annotations.pending.size();
    }

    void finishAnnotations(int mark, boolean valid) {
        if (annotations == null) {
            return;
        }
        List<Annotation> pending = annotations.pending;
        if (!valid) {
            // A failed child is removed here, so a failed ancestor never revisits it.
            while (pending.size() > mark) {
                pending.remove(pending.size() - 1).setValid(false);
            }
        }
        if (evaluationSchema.isEmpty()) {
            pending.clear();
        }
    }

    /**
     * Runs an evaluation with its own annotation store and discards its annotations
     * on return or failure. Configuration and error handling remain unchanged.
     * Use this for synthetic instances such as property names whose annotations
     * must stay separate from the value at the same instance location.
     *
     * @param evaluation the evaluation to run synchronously
     */
    public void withIsolatedAnnotations(Runnable evaluation) {
        checkEvaluationAborted();
        EvaluationAnnotations callerAnnotations = annotations;
        annotations = null;
        try {
            evaluation.run();
        } finally {
            annotations = callerAnnotations;
        }
    }

    public Annotations getAnnotations() {
        checkEvaluationAborted();
        if (this.annotations == null) {
            this.annotations = new EvaluationAnnotations();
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
        if (evaluationState != null && errors == evaluationState.resultErrors) {
            checkResultSize();
        }
        return this.errors;
    }

    /**
     * Returns the walk listener slice, allowing for a listener that cleared errors.
     *
     * @param start error count at the start of the walk
     * @return the remaining errors since that offset
     */
    public List<Error> getErrorsSince(int start) {
        List<Error> current = getErrors();
        return current.subList(Math.min(start, current.size()), current.size());
    }

    private void checkResultSize() {
        int limit = evaluationState.maxErrors;
        if (limit > 0 && errors.size() > limit) {
            abortErrorLimit(errors.get(limit));
        }
    }

    private void abortErrorLimit(Error error) {
        abortEvaluation(ValidationLimitExceededException.LimitKind.ERRORS, evaluationState.maxErrors,
                error.getSchemaLocation(), error.getInstanceLocation(), error.getEvaluationPath());
    }

    // Temporary lists keep at most one extra diagnostic to identify the first
    // overflow if a branch is eventually reported. Never charge discarded errors.
    private boolean appendError(List<Error> target, Error error) {
        checkEvaluationAborted();
        EvaluationState state = evaluationState;
        if (state != null && state.maxErrors > 0 && target.size() >= state.maxErrors) {
            if (target == state.resultErrors) {
                abortErrorLimit(target.size() > state.maxErrors ? target.get(state.maxErrors) : error);
            }
            if (target.size() > state.maxErrors) {
                return false;
            }
        }
        target.add(error);
        return true;
    }

    /**
     * Merges diagnostics already reported by child validators without invoking
     * {@link #addError(Error)} a second time. Checks capacity before copying.
     *
     * @param target the result list or a temporary branch accumulator
     * @param source diagnostics in evaluation order
     */
    public void mergeErrors(List<Error> target, List<Error> source) {
        if (evaluationState == null || evaluationState.maxErrors == 0) {
            target.addAll(source);
            return;
        }
        for (Error error : source) {
            if (!appendError(target, error)) {
                break;
            }
        }
    }

    public void addError(Error error) {
        appendError(errors, error);
        if (this.isFailFast()) {
            throw new FailFastAssertionException(error);
        }
    }

    public void setErrors(List<Error> errors) {
        this.errors = errors;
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
