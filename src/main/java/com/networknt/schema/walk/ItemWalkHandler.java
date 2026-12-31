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

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A {@link WalkHandler} for walking items.
 */
public class ItemWalkHandler extends AbstractWalkHandler {

    private final List<WalkListener> itemWalkListeners;
    private final boolean defaultLifecycle;
    private final boolean defaultEventFactory;

    public ItemWalkHandler(List<WalkListener> itemWalkListeners) {
        this.itemWalkListeners = itemWalkListeners;
        this.defaultLifecycle = inheritsDefaultLifecycle(getClass());
        this.defaultEventFactory = inheritsDefaultEventFactory(getClass());
    }

    // Determine this once per handler, including anonymous subclasses which simply
    // inherit the callbacks. An override of any lifecycle hook must still be invoked.
    private static boolean inheritsDefaultLifecycle(Class<?> handlerClass) {
        for (Class<?> type = handlerClass; type != ItemWalkHandler.class; type = type.getSuperclass()) {
            if (declares(type, "preWalk", ExecutionContext.class, String.class, JsonNode.class,
                    JsonNode.class, NodePath.class, Schema.class, KeywordValidator.class)
                    || declares(type, "postWalk", ExecutionContext.class, String.class, JsonNode.class,
                            JsonNode.class, NodePath.class, Schema.class, KeywordValidator.class, List.class)
                    || declares(type, "runPreWalkListeners", List.class, WalkEvent.class)
                    || declares(type, "runPostWalkListeners", List.class, WalkEvent.class, List.class)) {
                return false;
            }
        }
        return true;
    }

    private static boolean inheritsDefaultEventFactory(Class<?> handlerClass) {
        for (Class<?> type = handlerClass; type != ItemWalkHandler.class; type = type.getSuperclass()) {
            if (declares(type, "constructWalkEvent", ExecutionContext.class, String.class, JsonNode.class,
                    JsonNode.class, NodePath.class, Schema.class, KeywordValidator.class)) {
                return false;
            }
        }
        return true;
    }

    private static boolean declares(Class<?> type, String name, Class<?>... parameters) {
        try {
            type.getDeclaredMethod(name, parameters);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /**
     * Returns whether the handler has no callbacks to invoke.
     * A custom handler is never bypassed, even when its listener list is empty.
     *
     * @param handler configured item handler
     * @return true if the walk can directly evaluate the item
     */
    public static boolean isNoOp(WalkHandler handler) {
        if (handler.getClass() == WalkConfig.NoOpWalkHandler.class) {
            return true;
        }
        ItemWalkHandler item = defaultLifecycleHandler(handler);
        return item != null && item.defaultEventFactory
                && (item.itemWalkListeners == null || item.itemWalkListeners.isEmpty());
    }

    private static ItemWalkHandler defaultLifecycleHandler(WalkHandler handler) {
        if (handler instanceof ItemWalkHandler) {
            ItemWalkHandler item = (ItemWalkHandler) handler;
            if (item.defaultLifecycle) {
                return item;
            }
        }
        return null;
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
     * Walks one item using the configured handler, balancing callbacks on a
     * fail-fast assertion. The state belongs to this visit, not the shared handler.
     *
     * @param context the execution context
     * @param keyword the item keyword
     * @param node the item
     * @param rootNode the original instance root
     * @param location the item instance location
     * @param schema the item schema
     * @param validator the item validator
     * @param action the item evaluation
     */
    public static void walkItem(ExecutionContext context, String keyword, JsonNode node, JsonNode rootNode,
            NodePath location, Schema schema, KeywordValidator validator, Runnable action) {
        WalkHandler handler = context.getWalkConfig().getItemWalkHandler();
        if (isNoOp(handler)) {
            action.run();
            return;
        }
        // Only handlers inheriting the default implementation can use the
        // per-visit tracking directly. Preserve custom callback dispatch.
        ItemWalkHandler standard = defaultLifecycleHandler(handler);
        // Retain the actual listener references for this visit, even if a start
        // or end callback modifies the registered list.
        List<WalkListener> listeners = standard == null || standard.itemWalkListeners == null
                ? List.of() : new ArrayList<>(standard.itemWalkListeners);
        int started = 0;
        int currentErrors = context.getErrors().size();
        FailFastAssertionException failure = null;
        try {
            boolean execute = true;
            if (standard != null) {
                WalkEvent event = standard.constructWalkEvent(context, keyword, node, rootNode, location, schema, validator);
                for (WalkListener listener : listeners) {
                    // Count even the listener whose start callback throws.
                    started++;
                    WalkFlow flow = listener.onWalkStart(event);
                    if (WalkFlow.ABORT.equals(flow)) {
                        execute = false;
                        break;
                    }
                    if (WalkFlow.SKIP.equals(flow)) {
                        execute = false;
                    }
                }
            } else {
                execute = handler.preWalk(context, keyword, node, rootNode, location, schema, validator);
            }
            currentErrors = context.getErrors().size();
            if (execute) {
                action.run();
            }
        } catch (FailFastAssertionException e) {
            failure = e;
        }

        List<Error> backing = context.getErrors();
        int start = Math.min(currentErrors, backing.size());
        ItemErrors errors = new ItemErrors(backing, start);
        if (failure != null && !errors.contains(failure.getError())) {
            // A nested evaluation can restore its own error list before propagating.
            errors.addDetached(failure.getError());
        }
        if (standard != null) {
            WalkEvent event = standard.constructWalkEvent(context, keyword, node, rootNode, location, schema, validator);
            for (int i = 0; i < started; i++) {
                try {
                    listeners.get(i).onWalkEnd(event, errors);
                } catch (FailFastAssertionException e) {
                    if (failure == null) {
                        failure = e;
                        if (errors.isEmpty()) {
                            errors.addDetached(e.getError());
                        }
                    } else if (failure != e) {
                        failure.addSuppressed(e);
                    }
                }
            }
        } else {
            try {
                handler.postWalk(context, keyword, node, rootNode, location, schema, validator, errors);
            } catch (FailFastAssertionException e) {
                if (failure == null) {
                    failure = e;
                } else if (failure != e) {
                    failure.addSuppressed(e);
                }
            }
        }
        if (failure != null) {
            // Cleanup can report further assertions in the same list. Restore the
            // first failure before unwinding, so parent item listeners observe
            // the same diagnostic as the public fail-fast result.
            Error first = failure.getError();
            List<Error> tail = backing.subList(Math.min(start, backing.size()), backing.size());
            boolean reported = tail.stream().anyMatch(error -> error == first);
            tail.clear();
            // Do not introduce a diagnostic into the result list if it was
            // detached or deliberately removed. Parent visits receive it from
            // the propagated exception in that case.
            if (reported) {
                backing.add(first);
            }
            context.setErrors(backing);
            throw failure;
        }
    }

    /**
     * A stable item-local range. Nested validation may append to the execution
     * context's list without changing the diagnostics passed to item listeners.
     * Edits through this list are reflected in the backing range while it still
     * contains the same diagnostic objects, even after unrelated errors are appended.
     */
    private static final class ItemErrors extends AbstractList<Error> {
        private final List<Error> backing;
        private final int start;
        private final List<Error> snapshot;
        private boolean attached = true;

        ItemErrors(List<Error> backing, int start) {
            this.backing = backing;
            this.start = start;
            this.snapshot = new ArrayList<>(backing.subList(start, backing.size()));
        }

        private boolean attached() {
            if (attached) {
                if (backing.size() < start + snapshot.size()) {
                    attached = false;
                } else {
                    for (int i = 0; i < snapshot.size(); i++) {
                        if (backing.get(start + i) != snapshot.get(i)) {
                            attached = false;
                            break;
                        }
                    }
                }
            }
            return attached;
        }

        void addDetached(Error error) {
            attached = false;
            snapshot.add(error);
            modCount++;
        }

        @Override
        public Error get(int index) {
            return snapshot.get(index);
        }

        @Override
        public int size() {
            return snapshot.size();
        }

        @Override
        public Error set(int index, Error error) {
            snapshot.get(index); // bounds check before modifying the backing list
            if (attached()) {
                backing.set(start + index, error);
            }
            return snapshot.set(index, error);
        }

        @Override
        public void add(int index, Error error) {
            if (index < 0 || index > snapshot.size()) {
                throw new IndexOutOfBoundsException(index);
            }
            if (attached()) {
                backing.add(start + index, error);
            }
            snapshot.add(index, error);
            modCount++;
        }

        @Override
        public Error remove(int index) {
            snapshot.get(index);
            if (attached()) {
                backing.remove(start + index);
            }
            modCount++;
            return snapshot.remove(index);
        }

        @Override
        public boolean removeIf(Predicate<? super Error> filter) {
            Objects.requireNonNull(filter);
            int expectedModCount = modCount;
            List<Error> retained = new ArrayList<>(snapshot.size());
            for (Error error : snapshot) {
                if (!filter.test(error)) {
                    retained.add(error);
                }
            }
            if (modCount != expectedModCount) {
                throw new ConcurrentModificationException();
            }
            if (retained.size() == snapshot.size()) {
                return false;
            }
            // Predicate evaluation can itself append errors. Check attachment
            // once after that evaluation and compact only the item-local range.
            if (attached()) {
                for (int i = 0; i < retained.size(); i++) {
                    backing.set(start + i, retained.get(i));
                }
                backing.subList(start + retained.size(), start + snapshot.size()).clear();
            }
            snapshot.clear();
            snapshot.addAll(retained);
            modCount++;
            return true;
        }

        @Override
        public boolean removeAll(Collection<?> values) {
            Objects.requireNonNull(values);
            return removeIf(values::contains);
        }

        @Override
        public boolean retainAll(Collection<?> values) {
            Objects.requireNonNull(values);
            return removeIf(error -> !values.contains(error));
        }

        @Override
        protected void removeRange(int fromIndex, int toIndex) {
            List<Error> range = snapshot.subList(fromIndex, toIndex);
            if (attached()) {
                backing.subList(start + fromIndex, start + toIndex).clear();
            }
            range.clear();
            modCount++;
        }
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