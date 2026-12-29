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
package com.networknt.schema.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdnHostnameFormatTest {
    private final IdnHostnameFormat format = new IdnHostnameFormat();

    @ParameterizedTest
    @ValueSource(strings = {"EXAMPLE.com", "Bücher.example", "１２３", "a\u200Bb", "cafe\u0301.com",
            "EXAMPLE。COM", "XN--BCHER-KVA.example", "ﬃ.example", "\uD835\uDC00.example"})
    void mapsBeforeValidating(String name) {
        assertTrue(format.matches(null, name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u200B", "a.\u200B.b", "a\u200Db", "a\u200Cb", "a\uFE52b", "xn--u-ccb.com",
            "a\uD800b", "\uD840\u200B\uDC00", "Ａ＿Ｂ", "a\uFF0E"})
    void rejectsInvalidMappedNamesAndInvalidDecodedLabels(String name) {
        assertFalse(format.matches(null, name));
    }

    @Test
    void delegatesLettersNewerThanTheMappingTableToTheJdk() {
        // Telugu archaic shrii was unassigned in Unicode 16 and added in Unicode 17.
        String name = "\u0C5C.example";
        assertEquals(Character.isLetter('\u0C5C'), format.matches(null, "xn--0qc.example"));
        assertEquals(format.matches(null, "xn--0qc.example"), format.matches(null, name));
        assertEquals(name, IdnaMapping.map(name));
    }

    @Test
    void boundsMappedCodePointsBeforeNormalization() {
        String label = new String(new char[50]).replace("\0", "e\u0301");
        String name = String.join(".", label, label, label, label);
        assertEquals(403, name.length());
        assertTrue(format.matches(null, name));

        // Each ligature maps to three ASCII letters. Test the mapping limit independently of DNS limits.
        String atLimit = new String(new char[337]).replace('\0', 'ﬃ') + "a";
        assertEquals(1012, IdnaMapping.map(atLimit).length());
        assertNull(IdnaMapping.map(atLimit + "b"));
    }

    @Test
    void appliesLengthLimitsAfterMapping() {
        String ignored = new String(new char[1024]).replace('\0', '\u200B');
        assertTrue(format.matches(null, "a" + ignored + "b"));
        String expanded = new String(new char[22]).replace('\0', 'ﬃ');
        assertFalse(format.matches(null, expanded));
    }
}
