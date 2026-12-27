/*
 * Copyright (c) 2016 Network New Technologies Inc.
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

package com.networknt.schema.format;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class EmailSeparatorTest {
    @Test
    @Timeout(5)
    void repeatedSeparatorsWithInvalidDomainShouldFailPromptly() {
        char[] separators = new char[80000];
        Arrays.fill(separators, '@');
        String input = new String(separators) + " ";
        assertFalse(new EmailFormat().matches(null, input));
        assertFalse(new IdnEmailFormat().matches(null, input));
    }

    @Test
    void quotedLocalPartMayContainAtSign() {
        String input = "\"a@b\"@example.com";
        assertTrue(new EmailFormat().matches(null, input));
        assertTrue(new IdnEmailFormat().matches(null, input));
    }
}
