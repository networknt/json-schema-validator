package com.networknt.schema.format;

import com.networknt.schema.ExecutionContext;
import com.networknt.schema.utils.RFC5892;

/**
 * Format for idn-hostname.
 */
public class IdnHostnameFormat implements Format {
    @Override
    public boolean matches(ExecutionContext executionContext, String value) {
        if (null == value) return true;
        String mapped = IdnaMapping.map(value);
        return mapped != null && RFC5892.isValid(mapped);
    }

    @Override
    public String getName() {
        return "idn-hostname";
    }

    @Override
    public String getMessageKey() {
        return "format.idn-hostname";
    }
}
