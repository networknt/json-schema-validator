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

import java.net.IDN;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.networknt.org.apache.commons.validator.routines.EmailValidator;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.utils.RFC5892;
import com.networknt.schema.utils.Strings;

/**
 * Format for idn-email.
 */
public class IdnEmailFormat implements Format {
    // Bound Unicode processing while allowing decomposed input to shrink before
    // the DNS length checks on the encoded domain and labels.
    private static final int MAX_RAW_DOMAIN_LENGTH = 4096;
    private static final int MAX_RAW_LABEL_LENGTH = 512;
    private static final Pattern LABEL_SEPARATOR = Pattern.compile("[.\u3002\uff0e\uff61]");

    // A plain ASCII label may contain "--" without having the ACE prefix.
    private static final Pattern INTERNATIONAL_DOMAIN = Pattern.compile("[^\\x00-\\x7f]|(?:^|\\.)xn--", Pattern.CASE_INSENSITIVE);

    private static final class IdnEmailValidator extends IPv6AwareEmailValidator {
        private static final long serialVersionUID = 1L;
        private static final Pattern CHEROKEE = Pattern.compile("\\p{IsCherokee}+");

        private IdnEmailValidator() {
            super(true, true);
        }

        @Override
        protected boolean isValidDomain(String domain) {
            if (domain.startsWith("[") || isPlainAscii(domain)) {
                return super.isValidDomain(domain);
            }
            // Accept decomposed input without compatibility-mapping look-alikes into dots.
            String normalized = Normalizer.normalize(mapCase(domain), Normalizer.Form.NFC);
            String ascii = RFC5892.toAscii(normalized);
            // Preserve the existing TLD, local domain and IPv4 policy.
            return ascii != null && super.isValidDomain(ascii);
        }

        // Cherokee case folding favors capitals. Preserve the original Cherokee code
        // points so RFC5892 applies the same rules to Unicode and Punycode labels.
        private static String mapCase(String domain) {
            Matcher cherokee = CHEROKEE.matcher(domain);
            if (!cherokee.find()) {
                return domain.toLowerCase(Locale.ROOT);
            }
            StringBuilder mapped = new StringBuilder(domain.length());
            int start = 0;
            do {
                mapped.append(domain.substring(start, cherokee.start()).toLowerCase(Locale.ROOT));
                mapped.append(domain, cherokee.start(), cherokee.end());
                start = cherokee.end();
            } while (cherokee.find());
            return mapped.append(domain.substring(start).toLowerCase(Locale.ROOT)).toString();
        }
    }

    private static boolean isPlainAscii(String domain) {
        return !INTERNATIONAL_DOMAIN.matcher(domain).find();
    }

    private static boolean exceedsRawDomainLimits(String value, int start) {
        int length = value.length() - start;
        if (length > MAX_RAW_DOMAIN_LENGTH) {
            return true;
        }
        if (length <= MAX_RAW_LABEL_LENGTH) {
            return false;
        }
        Matcher separators = LABEL_SEPARATOR.matcher(value).region(start, value.length());
        while (separators.find()) {
            if (separators.start() - start > MAX_RAW_LABEL_LENGTH) {
                return true;
            }
            start = separators.end();
        }
        return value.length() - start > MAX_RAW_LABEL_LENGTH;
    }

    private final EmailValidator emailValidator;

    public IdnEmailFormat() {
        this(new IdnEmailValidator());
    }

    public IdnEmailFormat(EmailValidator emailValidator) {
        this.emailValidator = emailValidator;
    }

    @Override
    public boolean matches(ExecutionContext executionContext, String value) {
        if (value == null) {
            return false;
        }
        int domainStart = value.lastIndexOf('@') + 1;
        if (exceedsRawDomainLimits(value, domainStart) || Strings.containsNonAsciiWhitespace(value)
                || !this.emailValidator.isValid(value)) {
            return false;
        }
        if (emailValidator instanceof IdnEmailValidator) {
            return true;
        }
        // Custom validators retain their own domain policy and the existing leading-mark check.
        String domain = value.substring(domainStart);
        if (isPlainAscii(domain)) {
            return true;
        }
        for (String label : LABEL_SEPARATOR.split(domain)) {
            if (RFC5892.startsWithCombiningMark(label)) {
                return false;
            }
            if (label.chars().anyMatch(ch -> ch > 0x7f)) {
                // Name preparation can remove a leading soft hyphen and expose a mark.
                // Decode the resulting A-label independently of the JDK's IDNA version.
                String ascii;
                try {
                    ascii = IDN.toASCII(label);
                } catch (IllegalArgumentException unsupportedLabel) {
                    // The configured validator may support labels outside the JDK's repertoire.
                    continue;
                } catch (RuntimeException conversionFailure) {
                    // Name preparation can expand even a short label beyond the JDK's input limit.
                    return false;
                }
                if (RFC5892.startsWithCombiningMark(ascii)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public String getName() {
        return "idn-email";
    }

    @Override
    public String getMessageKey() {
        return "format.idn-email";
    }
}
