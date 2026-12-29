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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.NavigableMap;
import java.util.TreeMap;

/** UTS #46 section 4, nontransitional mapping and NFC before IDNA2008 validation. */
final class IdnaMapping {
    // At most 253 DNS characters, each with at most four code points in canonical
    // decomposition. Bound normalization work even for long combining sequences.
    private static final int MAX_MAPPED_CODE_POINTS = 253 * 4;

    private IdnaMapping() {
    }

    static String map(String input) {
        StringBuilder mapped = new StringBuilder(Math.min(input.length(), MAX_MAPPED_CODE_POINTS));
        int count = 0;
        for (int i = 0; i < input.length();) {
            int cp = input.codePointAt(i);
            i += Character.charCount(cp);
            if (cp < 128) {
                mapped.appendCodePoint(cp >= 'A' && cp <= 'Z' ? cp + ('a' - 'A') : cp);
                count++;
            } else {
                // Removing an ignored character must not join two unpaired surrogates.
                if (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE) return null;
                String replacement = Table.RANGES.floorEntry(cp).getValue();
                if (Table.UNCHANGED.equals(replacement)) {
                    mapped.appendCodePoint(cp);
                    count++;
                } else {
                    mapped.append(replacement);
                    count += replacement.codePointCount(0, replacement.length());
                }
            }
            if (count > MAX_MAPPED_CODE_POINTS) return null;
        }
        return Normalizer.normalize(mapped, Normalizer.Form.NFC);
    }

    // Load only for non-ASCII input. Range starts cover all Unicode code points.
    private static final class Table {
        // No UTS #46 replacement contains NUL. The empty string means ignored.
        static final String UNCHANGED = "\u0000";
        static final NavigableMap<Integer, String> RANGES = load();

        private static NavigableMap<Integer, String> load() {
            NavigableMap<Integer, String> ranges = new TreeMap<>();
            InputStream stream = IdnaMapping.class.getResourceAsStream("/ucd/IdnaMapping.txt");
            if (stream == null) throw new IllegalStateException("Missing /ucd/IdnaMapping.txt");
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.US_ASCII))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("#")) continue;
                    int separator = line.indexOf(';');
                    int start = Integer.parseInt(line.substring(0, separator), 16);
                    ranges.put(start, decode(line.substring(separator + 1)));
                }
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read /ucd/IdnaMapping.txt", e);
            }
            return ranges;
        }

        private static String decode(String action) {
            switch (action) {
                // Unicode 16 also marks unassigned characters disallowed. Let RFC5892
                // check them using the running JDK, just as it does for decoded A-labels.
                case "!":
                case "=": return UNCHANGED;
                case "-": return "";
                default:
                    StringBuilder replacement = new StringBuilder();
                    for (String hex : action.split(" ")) {
                        replacement.appendCodePoint(Integer.parseInt(hex, 16));
                    }
                    return replacement.toString();
            }
        }
    }
}
