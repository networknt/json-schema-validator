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

package com.networknt.schema.keyword;

import java.util.List;

import com.networknt.schema.Error;
import com.networknt.schema.ExecutionContext;

/** Suspend fail-fast while a keyword decides whether child errors count. */
final class FailFastScope implements AutoCloseable {
    private final ExecutionContext context;
    private final boolean failFast;
    private final List<Error> previousErrors;

    FailFastScope(ExecutionContext context) {
        this(context, null);
    }

    FailFastScope(ExecutionContext context, List<Error> childErrors) {
        this.context = context;
        this.failFast = context.isFailFast();
        this.previousErrors = childErrors == null ? null : context.getErrors();
        if (childErrors != null) {
            context.setErrors(childErrors);
        }
        context.setFailFast(false);
    }

    boolean wasFailFast() {
        return failFast;
    }

    @Override
    public void close() {
        context.setFailFast(failFast);
        if (previousErrors != null) {
            context.setErrors(previousErrors);
        }
    }
}
