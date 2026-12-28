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
import java.util.regex.Pattern;

import com.networknt.org.apache.commons.validator.routines.EmailValidator;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.utils.Strings;

/**
 * Format for idn-email.
 */
public class IdnEmailFormat implements Format {
    // RFC 5891 section 4.2.3.2 prohibits leading combining marks in domain labels.
    private static final Pattern LEADING_COMBINING_MARK = Pattern.compile("(?:^|[.\u3002\uff0e\uff61])\\p{M}");

    private final EmailValidator emailValidator;

    public IdnEmailFormat() {
        this(new IPv6AwareEmailValidator(true, true));
    }

    public IdnEmailFormat(EmailValidator emailValidator) {
        this.emailValidator = emailValidator;
    }

    @Override
    public boolean matches(ExecutionContext executionContext, String value) {
        if (Strings.containsNonAsciiWhitespace(value) || !this.emailValidator.isValid(value)) {
            return false;
        }
        String domain = value.substring(value.lastIndexOf('@') + 1);
        if (!domain.contains("--") && domain.chars().allMatch(ch -> ch <= 0x7f)) {
            return true;
        }
        // Check the original labels as well as the decoded ones. IDN conversion can
        // remove a leading character (e.g. a soft hyphen) or decode an xn-- label.
        if (LEADING_COMBINING_MARK.matcher(domain).find()) {
            return false;
        }
        try {
            String decoded = IDN.toUnicode(IDN.toASCII(domain));
            return !LEADING_COMBINING_MARK.matcher(decoded).find();
        } catch (IllegalArgumentException invalidDomain) {
            return false;
        }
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
