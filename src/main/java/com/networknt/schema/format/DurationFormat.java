package com.networknt.schema.format;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.networknt.schema.ExecutionContext;
import com.networknt.schema.SchemaContext;

/**
 * Format for duration.
 */
public class DurationFormat implements Format {
    private static final String DURATION = "duration";

    /**
     * RFC 3339 Appendix A: a year may only be followed by a month, a month by a day, an hour by a minute and a minute
     * by a second, so {@code P1Y2D} and {@code PT1H2S} are not durations.
     */
    private static final String STRICT_TIME = "T(?:\\d+H(?:\\d+M(?:\\d+S)?)?|\\d+M(?:\\d+S)?|\\d+S)";
    private static final Pattern STRICT = Pattern.compile("^P(?:\\d+W|(?:\\d+Y(?:\\d+M(?:\\d+D)?)?|\\d+M(?:\\d+D)?|\\d+D)(?:"
            + STRICT_TIME + ")?|" + STRICT_TIME + ")$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LAX = Pattern.compile("^(?:[-+]?)P(?:[-+]?[0-9]+Y)?(?:[-+]?[0-9]+M)?(?:[-+]?[0-9]+W)?(?:[-+]?[0-9]+D)?(?:T(?:[-+]?[0-9]+H)?(?:[-+]?[0-9]+M)?(?:[-+]?[0-9]+(?:[.,][0-9]{0,9})?S)?)?$", Pattern.CASE_INSENSITIVE);

    @Override
    public boolean matches(ExecutionContext executionContext, SchemaContext schemaContext, String duration) {
        if (null == duration) {
            return true;
        }

        // Every component in LAX is optional, so reject an empty duration or time part here. Both patterns ignore case.
        if (duration.endsWith("P") || duration.endsWith("T") || duration.endsWith("p") || duration.endsWith("t")) {
            return false;
        }

        Pattern pattern = isStrictValidation(schemaContext) ? STRICT : LAX;
        Matcher matcher = pattern.matcher(duration);
        return matcher.matches();
    }

    protected boolean isStrictValidation(SchemaContext schemaContext) {
        return schemaContext.getSchemaRegistryConfig().isStrict(DURATION);
    }

    @Override
    public String getName() {
        return "duration";
    }

    @Override
    public String getMessageKey() {
        return "format.duration";
    }
}
