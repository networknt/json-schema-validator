/*
 * Copyright (c) 2025 the original author or authors.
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

package com.networknt.schema.walk;

import tools.jackson.databind.JsonNode;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.FailFastAssertionException;
import com.networknt.schema.Schema;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.Error;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.function.Consumer;

/**
 * A {@link WalkHandler} for walking items.
 */
public class ItemWalkHandler extends AbstractWalkHandler {

    private final List<WalkListener> itemWalkListeners;

    public ItemWalkHandler(List<WalkListener> itemWalkListeners) {
        this.itemWalkListeners = itemWalkListeners;
    }

    @Override
    public boolean preWalk(ExecutionContext executionContext, String keyword, JsonNode instanceNode,
            JsonNode rootNode, NodePath instanceLocation, Schema schema, KeywordValidator validator) {
        WalkEvent walkEvent = constructWalkEvent(executionContext, keyword, instanceNode, rootNode, instanceLocation,
                schema, validator);
        return runPreWalkListeners(itemWalkListeners, walkEvent);
    }

    @Override
    public void postWalk(ExecutionContext executionContext, String keyword, JsonNode instanceNode,
            JsonNode rootNode, NodePath instanceLocation, Schema schema, KeywordValidator validator, List<Error> errors) {
        WalkEvent walkEvent = constructWalkEvent(executionContext, keyword, instanceNode, rootNode, instanceLocation,
                schema, validator);
        runPostWalkListeners(itemWalkListeners, walkEvent, errors);
    }
    
    /**
     * Creates state local to one item visit. The standard handler is shared across
     * executions, so the number of started listeners must not be stored on it.
     * Custom handlers (including subclasses) retain their own pre/post contract.
     *
     * @param handler configured item walk handler
     * @return handler for the current visit
     */
    public static WalkHandler forItem(WalkHandler handler) {
        if (handler.getClass() != ItemWalkHandler.class) {
            return handler;
        }
        ItemWalkHandler standard = (ItemWalkHandler) handler;
        if (standard.itemWalkListeners == null || standard.itemWalkListeners.isEmpty()) {
            return handler;
        }
        return new WalkHandler() {
            private int started;

            @Override
            public boolean preWalk(ExecutionContext executionContext, String keyword, JsonNode instanceNode,
                    JsonNode rootNode, NodePath instanceLocation, Schema schema, KeywordValidator validator) {
                WalkEvent event = standard.constructWalkEvent(executionContext, keyword, instanceNode,
                        rootNode, instanceLocation, schema, validator);
                boolean execute = true;
                for (WalkListener listener : standard.itemWalkListeners) {
                    // Count even the listener whose start callback throws.
                    started++;
                    WalkFlow flow = listener.onWalkStart(event);
                    if (WalkFlow.ABORT.equals(flow)) {
                        return false;
                    }
                    if (WalkFlow.SKIP.equals(flow)) {
                        execute = false;
                    }
                }
                return execute;
            }

            @Override
            public void postWalk(ExecutionContext executionContext, String keyword, JsonNode instanceNode,
                    JsonNode rootNode, NodePath instanceLocation, Schema schema, KeywordValidator validator,
                    List<Error> errors) {
                WalkEvent event = standard.constructWalkEvent(executionContext, keyword, instanceNode,
                        rootNode, instanceLocation, schema, validator);
                FailFastAssertionException failure = null;
                for (int i = 0; i < started; i++) {
                    // A nested assertion may append to the backing error list and
                    // invalidate its subList. Retain the item diagnostics for later listeners.
                    List<Error> before = i + 1 < started ? new ArrayList<>(errors) : null;
                    try {
                        standard.itemWalkListeners.get(i).onWalkEnd(event, errors);
                        if (before != null) {
                            // A listener may also add diagnostics without failing fast.
                            // Retain edits through a still-valid live slice, but do not
                            // pass an invalidated subList to the next listener.
                            try {
                                errors.size();
                            } catch (ConcurrentModificationException invalidated) {
                                errors = before;
                            }
                        }
                    } catch (FailFastAssertionException e) {
                        if (failure == null) {
                            failure = e;
                        } else if (failure != e) {
                            failure.addSuppressed(e);
                        }
                        errors = before != null && !before.isEmpty() ? before : new ArrayList<>(failure.getErrors());
                    }
                }
                if (failure != null) {
                    throw failure;
                }
            }
        };
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private List<WalkListener> itemWalkListeners = new ArrayList<>();

        public Builder itemWalkListener(WalkListener itemWalkListener) {
            this.itemWalkListeners.add(itemWalkListener);
            return this;
        }

        public Builder itemWalkListeners(Consumer<List<WalkListener>> itemWalkListeners) {
            itemWalkListeners.accept(this.itemWalkListeners);
            return this;
        }

        public ItemWalkHandler build() {
            return new ItemWalkHandler(itemWalkListeners);
        }
    }

}