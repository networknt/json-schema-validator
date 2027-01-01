# Change Log
All notable changes to this project will be documented in this file.

This format is based on [Keep a Changelog](http://keepachangelog.com/).

This project does not adhere to [Semantic Versioning](https://semver.org/) and minor version changes can have incompatible API changes. These incompatible API changes will largely affect those who have custom validator or walker implementations. Those who just use the library to validate using the standard JSON Schema Draft specifications may not need changes.
## [Unreleased]

### Added

- `ExecutionContext.withIsolatedAnnotations(Runnable)` lets validators evaluate a synthetic instance with a temporary annotation store. The caller's annotations are restored even if the evaluation throws.

### Fixed

- A custom error message with braces that are not valid `MessageFormat` arguments, such as `Use the form {name}`, is now reported as written. Reading it used to throw `IllegalArgumentException`.
- Reusing a `SchemaLoader.Builder` no longer modifies previously built loaders or adds duplicate automatic remote resource loaders.
- Hierarchical validation output attaches details from repeated evaluations of the same subschema to the correct instance parent.
- The `uri`, `uri-reference`, `iri` and `iri-reference` formats now accept a host that is an RFC 3986 IPvFuture literal, such as `http://[v1.fe80::a+en1]/`, which `java.net.URI` cannot parse. A subclass of these formats sees no userinfo or port in `validate(URI)` for such a host, so it rejects one with a userinfo or a port unless it overrides the new `validateIpFuture` method.
- With Draft 7, `contentMediaType: application/json` now rejects a string with no JSON value, such as an empty or blank one.
- The `date` format now rejects signed or extended year representations such as `+02024-02-29`, even when their numeric year is within 0000-9999, as required by RFC 3339.
- Validating walks now traverse unevaluated property subschemas so nested defaults and child listeners work. Preserve the original instance root and allow child listeners to add properties without interrupting traversal.
- Decode URI fragments before splitting JSON Pointer reference tokens, including percent-encoded leading slashes. Invalid UTF-8 and invalid tilde escapes in JSON Pointer references now raise an unresolved-reference error instead of potentially selecting another subschema. Schema location and legacy identifier parsing remain lenient. Percent escapes in bare pointers require two ASCII hex digits on every JDK. `Schema.getRefSchemaNode` returns `null` for unrelated documents. Use `~1` to reference a key containing a literal slash.
- Keep external JSON Pointer references to different documents separate in the cache when a relative path repeats a directory name. This prevents `$ref` and `$dynamicRef` from validating against the wrong schema.
- Match implicit OpenAPI discriminator names against the decoded final JSON Pointer token. Explicit mappings still compare the original reference.
- To reference a definition named `Pick%3CA%3E`, use `#/$defs/Pick%253CA%253E` (encode each literal `%` as `%25`). The old reference `#/$defs/Pick%3CA%3E` now selects `Pick<A>` and throws `InvalidSchemaRefException` if that name is absent. [#1531](https://github.com/networknt/json-schema-validator/issues/1531)
- `$ref` now distinguishes percent escapes from literal text and control characters from backslash sequences in `$defs` and `definitions`. A malformed reference such as `#/$defs/100%` now throws `InvalidSchemaRefException` even when a definition named `100%` exists. [#1531](https://github.com/networknt/json-schema-validator/issues/1531)
- Malformed percent escapes in JSON Pointer references now raise `InvalidSchemaRefException` during `$ref` validation and `Schema.getRefSchemaNode` lookup. The exception includes the original reference and retains the decoder error as its cause. [#1532](https://github.com/networknt/json-schema-validator/issues/1532)
- `$ref` now resolves numeric anchors such as Draft 4 `id: "#123"` and JSON Pointers with percent-encoded digits or tildes. Both `$ref` and `Schema.getRefSchemaNode` preserve literal `+` characters even alongside percent escapes.
- A `$ref` whose JSON Pointer contains a number with a leading zero (`#/properties/01`), a number too large for an `int`, or an empty token after a number now resolves to that key instead of another one. Array indexes with leading zeros (such as `#/allOf/01`) no longer resolve, as required by RFC 6901.
- `idn-hostname` now applies nontransitional UTS #46 mapping (Unicode 16.0) and NFC normalization before IDNA2008 checks. This accepts names such as `EXAMPLE.com` and `Bücher.example`. `hostname` and `idn-email` are unchanged. [#1526](https://github.com/networknt/json-schema-validator/issues/1526)
- Walking with property or array defaults now inserts a copy of the `default` value. Changing an object or array in the walked document no longer changes the schema or the defaults applied to later documents.
- With `typeLoose` enabled, the built-in `multipleOf` validator now checks numeric strings with exponents outside the `BigDecimal` range exactly instead of throwing `NumberFormatException`. Subclasses retain the previous exception behavior. [#1517](https://github.com/networknt/json-schema-validator/issues/1517)
- Walk each matching `patternProperties` schema so child keyword listeners run and configured defaults apply to matching values, with or without validation.
- Allow child listeners to add properties during `additionalProperties` walks without interrupting traversal of the original properties.
- With an integer bound and `"type": "integer"`, or a `type` array that lists `integer`, `maximum`, `minimum`, `exclusiveMaximum` and `exclusiveMinimum` now compare a fractional number exactly instead of truncating it. With `["integer", "number"]`, `5.5` no longer passes `"maximum": 5`; with `"type": "integer"` it now reports `maximum` in addition to `type`. A floating-point value outside the `long` range, such as `1e20`, gets a normal result instead of throwing `JsonNodeException`.
- With `typeLoose` enabled, `maximum`, `minimum`, `exclusiveMaximum` and `exclusiveMinimum` now compare numeric strings such as `"1e99999999999"` without throwing `NumberFormatException` or rounding tiny values to zero.
- Walk schema-valued legacy `dependencies` with the dependency name in listener evaluation paths, including when validation is disabled or an optional property is missing. With property defaults enabled, these walks now apply defaults to the input object. A non-validating walk applies them even when the triggering property is absent.
- Prevent dependency walks from failing when defaults add properties during traversal. Non-validating walks now stop reference cycles at the same instance location while still visiting recursive child properties.
- Preserve parent-relative schema paths when `../` follows leading `./` segments or climbs above the starting directory, as in `file:a/../../schemas/main.json`.
- Apply `propertyDependencies` only to string-valued properties, avoiding coercion and exceptions for other JSON types.
- Do not collect property-name annotations at the corresponding property value location.
- With `JoniRegularExpressionFactory`, `.` no longer matches a carriage return, a line separator (U+2028) or a paragraph separator (U+2029), as in ECMA-262. In a group with the multiline flag, such as `(?m:^a$)`, `$` now also matches before a line terminator and `^` now also matches at the end of the input after one. A `.*` that follows an assertion, as in `\b.*b`, no longer misses a match that starts in the middle of a line, such as the one in `"a\n b"`. [#1543](https://github.com/networknt/json-schema-validator/issues/1543)
- With `JoniRegularExpressionFactory`, comment groups `(?#...)` and groups that only set flags for the rest of the pattern, such as `(?i)`, are now invalid. A schema that uses one in `pattern` or `patternProperties` now fails to load with a `SchemaException`, and `format: regex` reports one as an error when format assertions are enabled. A group that sets flags for its own contents, such as `(?i:...)`, is still accepted. [#1543](https://github.com/networknt/json-schema-validator/issues/1543)

## 3.1.0- 2026-12-28

### Breaking changes

- `email` and `idn-email` reject ASCII controls in quoted local parts and allow only printable ASCII after a backslash. The 64-octet local-part limit now counts UTF-8 bytes, including quotes and escapes. [#1472](https://github.com/networknt/json-schema-validator/issues/1472)
- The default `idn-email` validator checks internationalized domains with the same IDNA rules as `idn-hostname` after NFC normalization and case handling that preserves Cherokee capitals. It now rejects fullwidth letters (ｅxample.com) and symbols (☃.com) previously accepted through IDNA2003 mapping. It also rejects invalid `xn--` labels, trailing label separators and dot look-alikes such as U+FE52. Custom email validators retain their domain policy. [#1472](https://github.com/networknt/json-schema-validator/issues/1472)

- `email` and `idn-email` reject backslash escapes in unquoted local parts and require an unescaped closing quote in quoted local parts. `idn-email` also rejects Unicode domain labels that start with a combining mark, including after IDN conversion. [#1431](https://github.com/networknt/json-schema-validator/issues/1431)

- Nested formatted `validate` and `walk` calls now return only their own diagnostics, even when execution limits are disabled. Nested calls isolate discriminator mappings, and `LIST` and `HIERARCHICAL` output excludes earlier annotations. Use `BOOLEAN` or `FLAG` for independent checks. Ignoring their verdict no longer fails the enclosing schema or marks its properties as evaluated. Other formats, including `RESULT`, contribute their errors to the caller and respect its fail-fast setting. See [Validation execution limits](doc/validation-execution-limits.md#nested-calls). [#1467](https://github.com/networknt/json-schema-validator/issues/1467)

- Relative `$ref` and `$id` values now resolve against the base directory even for single-segment bases. For example, `/main.json` plus `child.json` gives `/child.json` instead of `/main.json/child.json`. A root-relative reference such as `/child.json` also stays at the root when the base is `dir/main.json`. A query-only reference keeps the base path, so `?v=2` against `https://b.com/d/x.json?v=1` gives `https://b.com/d/x.json?v=2` instead of `https://b.com/d/?v=2`. Slashes and dot segments in queries and fragments no longer affect the path. Sibling references preserve the base directory as written. Only a `..` that reaches a dot segment in the base directory resolves it. A final `.` or `..` keeps the trailing slash. Update resource map keys and ID mappings that relied on the previous results. [#1463](https://github.com/networknt/json-schema-validator/issues/1463)
- With fail-fast enabled, a validating `walk` now returns the first validation error instead of throwing `FailFastAssertionException`. If you relied on catching that exception, check `result.getErrors().isEmpty()` before accepting the input. A nonempty list means validation failed. [#1388](https://github.com/networknt/json-schema-validator/pull/1388)
- `email` now rejects non-ASCII characters in local parts and domains, including quoted pairs, following the JSON Schema Test Suite. Use `idn-email` for internationalized addresses.
- `JSON_PATH` instance and evaluation locations now escape literal backslashes and control characters in quoted names. For example, a key containing a backslash followed by b now appears as `$['a\\b']` instead of `$['a\b']`. Regenerate stored paths where possible because an old backslash sequence can be interpreted as an escape, and raw control characters are rejected. Unpaired surrogates appear as Unicode escapes in diagnostics and remain invalid for conversion. Converting a JSONPath now uses the same visible control escapes as `JSON_POINTER` and rejects selectors that cannot identify one location. See [#1406](https://github.com/networknt/json-schema-validator/issues/1406).
- `duration` follows the RFC 3339 Appendix A grammar in strict mode, the default: a year may only be followed by a month, a month by a day, an hour by a minute and a minute by a second. `P1Y2D`, `PT1H2S` and `P1DT1H2S` are now invalid; 3.0.9 and earlier accepted them. With `strict("duration", false)` they stay valid, as before. In both modes, a duration or time part that ends in a lower-case `p` or `t`, such as `p`, `pt`, `p1dt` and `P1Yt`, is now invalid too, like the upper-case forms; 3.0.9 and earlier accepted them. [#1400](https://github.com/networknt/json-schema-validator/pull/1400)
- `idn-hostname` rejects a trailing label separator, such as `example.`, `example。` or `a..`. Released versions up to 3.0.9 accepted any number of them, so a fully-qualified name written with the root dot, such as `example.`, now fails; strip the trailing dot before validating such input. This follows the JSON-Schema-Test-Suite and matches `hostname`, which already rejects a trailing dot.
- `uri`, `uri-reference`, `iri` and `iri-reference` check the authority against RFC 3986 section 3.2 (RFC 3987 for the IRI formats). A port must be digits only, the userinfo cannot contain another `@`, and an IPv6 literal must not have leading zeros in an embedded IPv4 address. `http://example.com:abc/path`, `http://a@b@example.com/` and `http://[::ffff:01.2.3.4]` are now rejected in all four formats (and the same authorities in a network-path reference such as `//a@b@example.com/` in `uri-reference` and `iri-reference`), and an IPv6 address without brackets, such as `http://2001:db8::1`, in `uri` and `uri-reference`; 3.0.9 and earlier accepted them, because `java.net.URI` treats an authority it cannot parse as registry-based (`iri` and `iri-reference` already rejected an IPv6 address without brackets). An IPv6 zone id, such as `http://[fe80::1%25en1]/`, is now rejected in all four formats, since RFC 3986 has none; 3.0.9 accepted it. In `iri` and `iri-reference`, the userinfo and the host may contain RFC 3987 `ucschar`, and bidirectional formatting characters are rejected anywhere in the value: U+200E, U+200F and U+202A to U+202E, which RFC 3987 section 4.1 forbids, and U+061C and U+2066 to U+2069, which Unicode added later and which can reorder the displayed text the same way. 3.0.9 accepted them, for example in a path such as `http://example.com/a\u202Eb`. A percent-encoded colon in a reg-name, such as `http://1%3A%3A2/`, is now valid in `iri` and `iri-reference`, as it already was in `uri`. Registry-based names such as `a_b.example` and inputs such as `http://` and `about:` remain valid. The vendored `uri`, `uri-reference`, `iri` and `iri-reference` suite files gain the matching JSON-Schema-Test-Suite cases.
- `uri` and `iri` reject `//`, which has no scheme (RFC 3986 section 3 requires one); it stays valid in `uri-reference` and `iri-reference`. In all four formats, a scheme must start with a letter and contain only letters, digits, `+`, `-` and `.` (section 3.1), also in a value that `java.net.URI` cannot parse, such as an empty authority: `1http://`, `bar,baz://` and `,:` are now invalid as `uri` and `iri`, `1http:` as `uri-reference` and `iri-reference`, and `://` in all four. 3.0.9 and earlier accepted all of these. `http://` and `about:` remain valid, and a scheme followed by only a fragment, such as `about:#frag`, is now valid, as RFC 3986 allows. `UriFormatTest` and `IriFormatTest` now expect `//` to fail.
- `AbstractRFC3986Format.handleException` passes a value that `java.net.URI` cannot parse, but that RFC 3986 allows, to `validate(URI)` as if its empty path were `/`, for example `http:///` for `http://`. A subclass that requires an absolute URI or a certain scheme therefore rejects `//`, or `http://` for another scheme; before, these values skipped `validate(URI)`.
- `uri`, `uri-reference`, `iri` and `iri-reference` accept `[` and `]` only around an IP-literal in the authority, as RFC 3986 requires. `http://x/#a[b`, `#a]b` and `urn:a[b` are now invalid; 3.0.9 and earlier rejected them only in the query. `AbstractRFC3986Format` does this check, so a subclass gets it too, and the four formats no longer check the query themselves. A subclass that accepts brackets, for example in a query such as `?tags[]=a`, can override the new `protected` `containsMisplacedBracket(URI)` to return `false`.
- `iri` and `iri-reference` reject non-ASCII characters that RFC 3987 does not allow anywhere in the value: private-use characters outside the query, noncharacters such as U+FDD0 and U+FFFE, lone surrogates, U+FFF0 to U+FFFD and U+E0000 to U+E0FFF. The last two ranges include the replacement character U+FFFD, the tag characters of emoji tag sequences such as the England flag, and the variation selectors U+E0100 to U+E01EF used in CJK names, so `http://x/a\uFFFDb` is now invalid; other emoji, such as U+1F600, stay valid. `http://x/\uE000`, `http://x/\uFDD0` and `#\uFFFE` are now invalid too; `http://x/?q=\uE000` stays valid. 3.0.9 and earlier accepted them outside the authority.
- `AbstractRFC3986Format` checks the authority in its final `matches` method, so a subclass outside this library gets the check too. A subclass for an IRI-like format should extend the new `AbstractRFC3987Format`, which `IriFormat` and `IriReferenceFormat` now extend: it allows the non-ASCII characters RFC 3987 allows, rejects bidirectional formatting characters anywhere in the value, and calls the subclass's `validateIri(URI)` for the rest. A subclass that extends `AbstractRFC3986Format` directly rejects non-ASCII characters in the userinfo and the host unless it overrides the new `isInternationalized()` to return `true`, which also turns on the RFC 3987 check for the rest of the value, and percent-encodes non-ASCII space characters before parsing, so `validate(URI)` receives the path `/a%C2%A0b` for `http://x/a\u00A0b`. Such a subclass should also reject values for which the new `protected static` `containsBidiFormatting(String)` returns `true`.
- `uri-template` limits literals to the characters RFC 6570 section 2.1 allows. A space or a backslash (`a b`, `a\b`), C1 control characters, lone surrogates, noncharacters, U+FFF0 to U+FFFD and U+E0000 to U+E0FFF are now rejected in a literal; 3.0.9 and earlier accepted any character other than ASCII controls and ``" < > ^ ` { | }``. The apostrophe is still accepted, as in the JSON-Schema-Test-Suite. The vendored `uri-template.json` suite files are updated to the current JSON-Schema-Test-Suite.
- With the default JDK regular expression engine, `\p{Alpha}` now matches every alphabetic character, as ECMA-262 defines it, also inside a character class and negated as `\P{Alpha}`. Before, it was the JDK's POSIX class, which matches only `[a-zA-Z]`, so a pattern such as `^\p{Alpha}+$` now also accepts `é` and Cyrillic letters that look like Latin ones. Use `[a-zA-Z]` to restrict a value to ASCII letters.
- With the default JDK regular expression engine, `\p{Lower}` and `\p{Upper}` now match every lowercase and uppercase character, as ECMA-262 defines them, also inside a character class and negated. Before, they were the JDK's POSIX classes, which match only `[a-z]` and `[A-Z]`, so `^\p{Upper}+$` now also accepts `É`, and `^\P{Lower}+$` no longer accepts `é`. Use `[a-z]` and `[A-Z]` for ASCII letters only. [#1441](https://github.com/networknt/json-schema-validator/issues/1441)
- The value of an annotation is now the value the keyword holds, for every JSON value type. Boolean, array and null values used to be dropped, so a keyword whose value was a boolean, an array or `null` did not appear in the collected annotations at all. This applies to every annotation keyword, including the ones created for `readOnly` and `writeOnly`, for keywords that are not in the dialect, such as unknown keywords and root level fields, and for `deprecated`, `default`, `examples`, `example`, `xml` and `contentSchema`. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)
- The generic return type of `Annotation.getValue()` now has a wider set of values. Existing code such as `String s = annotation.getValue()` still compiles but now throws `ClassCastException` where the value is not a string; read the value as the type the keyword holds. The no-argument `getValue()` returns an object, an array or a null as a fresh copy of the schema node, so mutating it does not change the cached schema. `getValue(IdentityHashMap)` shares one copy of each distinct schema node through the given map; the output formatters use it, so the value in an output unit is shared by every unit that reports the same schema node and must be treated as read-only. A null value is reported as a `NullNode` rather than as the Java null that means there is no value. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)
- `email` and `idn-email` now require the `IPv6:` tag exactly once at the start of an IPv6 address literal. This rejects `a@[::1]`, `a@[IPv6:IPv6:::1]` and `a@[IPv6:2001:db8::IPv6:1]`. The tag must precede an [RFC 5321 IPv6-addr](https://www.rfc-editor.org/rfc/rfc5321#section-4.1.3). Tagged IPv4 addresses such as `a@[IPv6:1.2.3.4]`, zone IDs, prefix lengths, signed or non-ASCII groups and `::` replacing only one group are now rejected. Use `a@[1.2.3.4]` for IPv4. [#1401](https://github.com/networknt/json-schema-validator/pull/1401)

### Added

- Add the optional `maxErrors` execution limit. Reporting more errors than the limit aborts validation with `ValidationLimitExceededException` (`LimitKind.ERRORS`). Discarded branch errors do not count. The default is unlimited. [#1418](https://github.com/networknt/json-schema-validator/issues/1418)

- `readOnly` and `writeOnly` are reported as annotations at the instance location they apply to when annotation collection is enabled. This is the keyword value in the schema; it has nothing to do with the `readOnly` and `writeOnly` execution config options. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)
- `Annotation.isSchemaNodeAnnotation()` and `Annotation.Builder.schemaNodeAnnotation(boolean)` report whether an annotation is the raw value of its schema node rather than an applicator result. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)

### Changed

- With fail-fast enabled, `validate` and validating walks now stop at the first applicable error for the following keywords.
  - `unevaluatedProperties` stops at the first failing property. Previously it could report several errors or lose the first error when a later keyword failed.
  - A failing `anyOf` returns only the first branch error. If a discriminator selects a failing branch, it returns that branch's first error.
  - A failing `oneOf` returns its own error without additional branch errors. An unmapped discriminator value stops `oneOf` or `anyOf` at the discriminator error.
  - `propertyNames` returns its own error at the object's location for the first invalid name. Previously it returned the inner error, such as `maxLength`, at the property's location.
- Custom `ExecutionContext.addError` implementations now receive the errors generated by `oneOf`, `propertyNames` and the discriminator checks in `oneOf` and `anyOf`.

- The `readOnly` and `writeOnly` execution policies no longer report an error when the keyword value is the boolean `false`, because the error contradicts the annotation reported for that value. This applies whether annotation collection is enabled or not. Every other value still reports the error, including `true` and a value that is not a boolean, so nothing that was accepted before is now rejected. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)
- `hostname` rejects names longer than 253 characters.
- `hostname` checks a label that starts with `xn--`, in any case, as an A-label. It must be at most 63 characters of Punycode that encodes back to itself, and its U-label must pass the IDNA2008 rules listed below. `xn--X`, `xn--hello-txk` and `xn--1-0hc` (U-label `1א`, which breaks the RFC 5893 Bidi Rule) are now rejected; before, any LDH label passed. The Bidi Rule applies within each A-label only: the other labels stay RFC 1123 LDH labels, so `3com.xn--mgbaam7a8h` remains valid.
- `idn-hostname` decodes A-labels with an RFC 3492 Punycode decoder instead of `java.net.IDN` (IDNA2003). A-labels with characters IDNA2008 allows in context, such as U+00DF, U+03C2, U+200C and U+200D, are accepted when the RFC 5892 rules allow them. A-labels are case-insensitive.
- `idn-hostname` measures the 63-character label limit in A-label form for U-labels too, and limits names to 253 characters in A-label form.
- IDNA2008 rules, for both formats:
  - Hyphen positions are counted in code points, and each supplementary code point is tested once rather than as two surrogates.
  - ZWJ and ZWNJ are accepted after any virama (Canonical_Combining_Class 9, as of Unicode 16.0), not only U+094D. The ZWNJ joining-type check steps over supplementary transparent marks.
  - The KATAKANA MIDDLE DOT, GREEK LOWER NUMERAL SIGN and Hebrew GERESH/GERSHAYIM rules use the Unicode script rather than code blocks. KATAKANA MIDDLE DOT accepts a Hiragana, Katakana or Han character anywhere in the label (RFC 5892 A.7).
  - RFC 5893 Bidi Rule: a label with an R, AL or AN character must satisfy the rule, so `0ا` is an invalid `idn-hostname` and `xn--1-0hc` (`1א`) an invalid `hostname` label. In `idn-hostname`, every other label of such a name must satisfy it too, so `1a.אב` and `1a.xn--4dbc` are invalid there.
  - Following RFC 6452, U+0CF1 and U+0CF2 are valid and U+19DA is not, overriding the bundled table.
  - The Unicode tables load safely across threads.
- Code points added after Unicode 5.2: the bundled RFC 5892 Appendix B table predates them, so they are classified with the running JDK's Unicode data, approximating the RFC 5892 derivation. Letters, marks and digits that are stable under NFKC and case folding are accepted, such as Adlam small letters and new Cherokee capitals. Emoji, symbols, upper case, format controls, letters that fold to another letter (U+1C80) and the default-ignorable U+180F are rejected, as are Cherokee small letters.
- Known limits:
  - Verdicts for code points newer than the JDK's Unicode version depend on the JDK. For example, a Unicode 14 letter is rejected on Java 17 (Unicode 13) and accepted on Java 21.
  - The virama list stops at Unicode 16.0.
  - `idn-hostname` does not apply UTS 46 mapping.
- Removed the unused `UnicodeDatabase.isGreek`, `isHebrew` and `isKatakana`, which tested code blocks rather than scripts.
- Updated the vendored `hostname.json` and `idn-hostname.json` suite files to the current JSON-Schema-Test-Suite, including `draft-next`. Cases that need UTS 46 mapping are disabled with a reason.
- `json-pointer` and `relative-json-pointer` accept `#` inside a reference token, as RFC 6901 section 3 allows: `/a#b`, `/#` and `0/a#b` are now valid, where 3.0.9 rejected them. A value that starts with `#` (the URI fragment form), such as `#/a`, remains invalid as `json-pointer`.
- `relative-json-pointer` accepts an index manipulation after the integer in the 2020-12 dialects (Draft 2020-12 and OpenAPI 3.1), as draft-bhutton-relative-json-pointer-00 allows: `0+1/foo` and `1-1#` are now valid there. `+1/foo/bar`, `-1/foo/bar`, `0+0` and `0-01` remain invalid, and the earlier dialects, whose drafts have no index manipulation, are unchanged. `relative-json-pointer` is now implemented by `RelativeJsonPointerFormat` instead of a `PatternFormat`.
### Deprecated

- `RequiredValidator.getFieldKeyword`. It is still called only while the `readOnly` or `writeOnly` execution policy is in force and a required property is missing. On the first such validation the keyword values of every required property are resolved and cached, so an override runs once per validator instead of on every validation. It will be replaced by a lookup that cannot be overridden. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)

### Fixed

- When several errors share a keyword, the `LIST` and `HIERARCHICAL` output formats now keep each custom error mapper result as a separate value in error order. The first result is no longer converted to a string. Lists stay intact, and `null` values keep their positions, even when the first result is `null`.
- The `duration` format error message now asks for a valid duration in both strict and lax modes. It no longer describes every rejected value as invalid ISO 8601. Validation rules and the `format.duration` message key are unchanged. [#1458](https://github.com/networknt/json-schema-validator/issues/1458)
- Schema URLs now preserve valid query escapes, literal plus signs, repeated or trailing equals signs and empty parameters. Spaces are encoded as `%20`. Internationalized hosts are converted to ASCII even when a port is present or the path or query contains a colon. These changes can alter the URL requested by `IriResourceLoader`. [#1495](https://github.com/networknt/json-schema-validator/issues/1495)
- Schema IRI conversion now falls back to the original host when the JDK cannot convert an overlong Unicode label, avoiding an unexpected `RuntimeException` on JDK 25. [#1477](https://github.com/networknt/json-schema-validator/issues/1477)
- Item walk listeners now receive the index in the evaluation path for `prefixItems` in both `onWalkStart` and `onWalkEnd`, including when an item is missing. For example, the first item's path is `/prefixItems/0`. [#1488](https://github.com/networknt/json-schema-validator/issues/1488)
- Walk listeners now receive the dependency name in the evaluation path under `dependentSchemas` when validation is disabled or the instance value is missing. [#1481](https://github.com/networknt/json-schema-validator/issues/1481)
- `SchemaRegistryConfig` now copies keyword strictness settings. Changing a copied configuration, reusing a builder or modifying a map passed to `strict(Map)` no longer changes previously built configurations. [#1482](https://github.com/networknt/json-schema-validator/issues/1482)
- `idn-email` accepts U+0085 in local parts. The default validator also accepts domains containing newer Unicode letters such as Adlam when the running JDK recognizes them, whether written directly or in Punycode. [#1472](https://github.com/networknt/json-schema-validator/issues/1472)

- `email` and `idn-email` accept dotted-decimal IPv4-looking domains without brackets, following the JSON Schema Test Suite. Bracketed address literal validation is unchanged. [#1431](https://github.com/networknt/json-schema-validator/issues/1431)

- Nested `validate` and `walk` calls using the same execution context now preserve the caller's evaluation path even when execution limits and fail-fast are disabled. [#1388](https://github.com/networknt/json-schema-validator/pull/1388)
- Validation and validating walks now mark annotations from failed schemas as dropped at descendant properties and array items. For example, only matching `oneOf` and `anyOf` branches contribute valid child annotations. [#1438](https://github.com/networknt/json-schema-validator/issues/1438)
- With the read-only or write-only policy enabled, `required`, `dependentRequired` and array-valued `dependencies` now allow omission of forbidden properties across `$ref` and `allOf` and in `anyOf`, selected `then` or `else` branches and schema dependencies. `oneOf` branches still test presence without inheriting outer exemptions. Direct `required` exemptions in older dialects are preserved. [#1439](https://github.com/networknt/json-schema-validator/issues/1439)
- `SchemaRegistry.builder(registry)` now preserves the original registry's schema cache setting. When caching is disabled, the copy reloads the schema on each lookup. [#1475](https://github.com/networknt/json-schema-validator/issues/1475)
- The default JDK regex engine now supports `\p{Hex_Digit}` and `\p{Hex}` in `pattern` and `patternProperties`, including fullwidth hexadecimal characters. It also translates Unicode emoji properties and their aliases when the runtime supports them. See the [JDK Unicode property limitations](doc/ecma-262.md#unicode-properties-in-the-jdk-engine) and [#1447](https://github.com/networknt/json-schema-validator/issues/1447).
- `iri` and `iri-reference` accept Unicode space characters, such as U+00A0, U+2028 and U+3000, which are RFC 3987 `ucschar`. `java.net.URI` cannot parse them, so `AbstractRFC3986Format` percent-encodes them first when `isInternationalized()` returns `true`; `validate(URI)` and `validateIri(URI)` see them percent-encoded, as in `http://x/a%C2%A0b`. `http://x/a\u00A0b` and `http://a\u3000b/` are now valid; an ASCII space and C1 controls such as U+0085 stay invalid, and `uri` and `uri-reference` still reject all of them. [#1396](https://github.com/networknt/json-schema-validator/issues/1396)
- `uri`, `uri-reference`, `iri` and `iri-reference` check the value as it is when `java.net.URI` cannot parse it. Since JDK 25, the input of the `URISyntaxException` is trimmed, or empty, depending on the `jdk.includeInExceptions` security property, so `http://` with a leading space was accepted and `about:` could be rejected.
- A `$ref` or `$id` such as `//other.example/path` now inherits only the base scheme, so an HTTPS base resolves it to `https://other.example/path`. Relative references also resolve correctly against an empty authority, so `child.json` against `file:///main.json` gives `file:///child.json`. `AbsoluteIri.getScheme()` now returns an empty string for `dir/a:b.json`, where it previously returned `dir/a`. [#1405](https://github.com/networknt/json-schema-validator/pull/1405)
- `uri-template` no longer throws `StackOverflowError` on long templates, such as a 5,000-character literal or an expression with a 1,000-character variable name. Runs of literal and variable-name characters are matched without recursion.
- With the default JDK regular expression engine, `\p{Cased_Letter}`, and long general category names that are negated (`\P{Letter}`) or used inside a character class (`[\p{Letter}]`), work in `pattern` and `patternProperties`. In 3.0.9, a schema that used them failed to load. [#1410](https://github.com/networknt/json-schema-validator/issues/1410), [#1411](https://github.com/networknt/json-schema-validator/pull/1411)
- `json-pointer` and `relative-json-pointer` no longer throw `StackOverflowError` with format assertions on when a reference token is long; 3.0.9 threw it at about 5,000 characters. Reference tokens are matched possessively, so a token of 100,000 characters is accepted too.
- `email` and `idn-email` now accept any ASCII letter case in the `IPv6:` tag, including `a@[ipv6:::1]` and `a@[IPV6:::1]`. [#1401](https://github.com/networknt/json-schema-validator/pull/1401)
- `patternProperties` and `additionalProperties` throw a `SchemaException` naming the pattern, as `pattern` does, instead of a `StackOverflowError` when a property name overflows the stack during regular expression matching and `maxRegexSteps` is not set. [#1428](https://github.com/networknt/json-schema-validator/issues/1428)
- `patternProperties` no longer throws a `NullPointerException` for a matching property when the subschema has an `$id`.
- Collecting annotations no longer changes the result of `unevaluatedItems` or `unevaluatedProperties` when an annotation keyword shares a name with an applicator the validator consumes. An annotation collected from a schema node now reports that it is not an applicator result, so an unknown keyword, a root field of a document container, a keyword a dialect registers as an `AnnotationKeyword`, or `readOnly`/`writeOnly` cannot mark items or properties as evaluated. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)
- Walking with validation now drops the annotations of a schema that adds errors, as validation does, so `walk` no longer counts properties or items of a failed `anyOf` or `oneOf` branch as evaluated and `unevaluatedProperties` and `unevaluatedItems` report the same result as `validate`. A property that fails a `readOnly` or `writeOnly` policy is reported as invalid next to its error in list and hierarchical output. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)
- When fail-fast validation stops in a subschema, list and hierarchical output now mark the enclosing schemas as invalid and report their annotations as dropped. [#1376](https://github.com/networknt/json-schema-validator/pull/1376)
- `dependentSchemas` and `propertyDependencies` no longer throw a `NullPointerException` in `walk` with validation on when the instance has no value at their location, such as an optional property that is missing. `validate` already accepted these instances. [#1435](https://github.com/networknt/json-schema-validator/issues/1435)
- Prevent descendant discriminator state from leaking between `oneOf` and `anyOf` branches in OpenAPI 3.0 and 3.1. [#1378](https://github.com/networknt/json-schema-validator/issues/1378)
- Draft 2019-09 and Draft 2020-12 content annotations are collected only for string instances. `contentSchema` requires a string-valued sibling `contentMediaType` and preserves boolean schemas. Content is not decoded or validated in these drafts. [#1434](https://github.com/networknt/json-schema-validator/pull/1434)
- With the default JDK regular expression engine, more ECMA-262 Unicode property names work in `pattern` and `patternProperties`; before, a schema that used them failed to load. `\p{Alpha}`, `\p{Lower}` and `\p{Upper}` are listed under Breaking changes. [#1410](https://github.com/networknt/json-schema-validator/issues/1410)
  - The long general category names in the `gc=` and `General_Category=` forms, such as `\p{gc=Letter}`.
  - `Nonspacing_Mark`, `Spacing_Mark`, `Decimal_Number`, `Combining_Mark`, `punct` and `cntrl`.
  - `Alphabetic`, `White_Space`, `WSpace`, `space`, `Assigned` and `Any`.
  - `Lowercase`, `Uppercase`, `Ideographic`, `Ideo`, `Join_Control`, `Join_C`, `Noncharacter_Code_Point`, `NChar`, `ASCII_Hex_Digit` and `AHex`. [#1441](https://github.com/networknt/json-schema-validator/issues/1441)
  - `Non_Spacing_Mark`, `Spacing_Combining_Mark` and `Decimal_Digit_Number` are not ECMA-262 names. They still work on their own but are deprecated: use `Nonspacing_Mark`, `Spacing_Mark` and `Decimal_Number` instead.
- In Draft 2019-09 and earlier, `walk` now collects `items` annotations only for arrays. This also fixes a `NullPointerException` when walking tuple schemas for missing optional properties with annotation collection enabled, including through `unevaluatedItems`. [#1437](https://github.com/networknt/json-schema-validator/pull/1437)

### Security

- `idn-email` limits raw domains to 4,096 UTF-16 units and individual labels to 512 before invoking the default or a custom `EmailValidator`. This bounds Unicode normalization work and prevents JDK conversion errors on oversized labels. [#1472](https://github.com/networknt/json-schema-validator/issues/1472)

- The `SchemaLoader` allow and block predicates apply to each redirect target too. `IriResourceLoader` follows up to 5 redirects itself, and checked only that the target is http or https, so a schema from an allowed host that answers with a redirect could load a schema from a host the predicates refuse, and send it a GET request. `IriResourceLoader` has a new constructor that takes a `Predicate<AbsoluteIri>` redirect filter, which is tested with each redirect target, without its fragment, before it is requested. A `SchemaLoader` with allow or block predicates loads through each `IriResourceLoader`, such as `IriResourceLoader.getInstance()`, with a filter that requires its predicates, and the loader's own filter if it has one, to accept the target, and throws `InvalidSchemaException` with the redirect target as the argument when they refuse it. A subclass of `IriResourceLoader` is used as it is, so it must be given the filter itself. `new SchemaLoader(SchemaLoader)` also keeps the allow and block predicates of the copy; before, it dropped them. The `SecurityException` for a redirect now says whether the `Location` header is missing, the target is not http or https, or there were more than 5 redirects. [GHSA-2pcj-q5wx-6vjg](https://github.com/networknt/json-schema-validator/security/advisories/GHSA-2pcj-q5wx-6vjg)
- `email` and `idn-email` no longer take quadratic time on a value with many `@` characters. With format assertions on, 3.0.9 took about 14 seconds to reject an 80,000-character value of this kind. The domain part can no longer contain `@`, so each possible separator is checked without scanning the rest of the value again.

## 3.0.9- 2026-11-03

### Breaking changes
- With Ethlo present, `date-time` now rejects space-separated values such as `2020-01-01 12:00:00Z` and leap-second strings without an offset such as `2016-12-31T23:59:60`. Ethlo previously accepted these forms. RFC 3339 requires `T`/`t` and an explicit `Z`/`z` or signed `HH:MM` offset; callers relying on those spellings must supply the required separator/offset. The fallback already rejected both forms. (#1316)

### Added

- Pin public JSON/YAML mapper tree-deserializer delegation with regression tests and document the required checks for Jackson upgrades. [#1363](https://github.com/networknt/json-schema-validator/issues/1363)
- Opt-in `ExecutionConfig.maxEvaluationSteps` and `maxEvaluationDepth` limits for validation and schema walking, including walking without assertions. Exhaustion throws `ValidationLimitExceededException` instead of returning a partial validity result. Both limits default to unlimited; they bound admitted evaluation steps and schema frames, not work inside a keyword. (#1276, #1289)

### Changed

- Decode recognized YAML nonfinite float tokens with Jackson 3.1.8 during tree reads, including explicitly tagged case/sign variants and decimal-mode readers. Preserve the configured nonfinite-to-BigDecimal coercion policy. [#1228](https://github.com/networknt/json-schema-validator/issues/1228)
- Render null enum members as `null` in validation errors and avoid listing null twice for nullable schemas. [#1373](https://github.com/networknt/json-schema-validator/issues/1373)
- Avoid duplicate numeric text-buffer reads when classifying JSON/YAML decimals; pin fast-path boundaries, randomized classification, and Jackson 3 name-matcher cache invalidation with regression tests. [#1368](https://github.com/networknt/json-schema-validator/issues/1368)
- Reduce decimal-preserving tree parser overhead by caching per token and avoiding text and decimal allocations for lossless floats. [#1362](https://github.com/networknt/json-schema-validator/issues/1362)
- `JsonMapperFactory.getInstance()` and `YamlMapperFactory.getInstance()` now return `DecimalNode` values for lossy finite floating-point spellings when reading trees, subject to explicit mapper settings and custom node factories. (#1357)
- Preserve lossy finite decimal literals uniformly in built-in JSON/YAML schema and instance readers and public mapper-factory tree reads. Bounds and `multipleOf` now validate decimal spellings such as `9007199254740993.0` exactly. Decimal nodes can surface in literals, defaults, examples, annotations and JSON output; finite numeric equality no longer depends on the field name. Lossless doubles and signed zero retain type/sign/serialization. Existing overflow/nonfinite behavior, count-specific precision, explicit mapper settings, custom node factories and scalar/POJO binding policies are retained. This intentionally changes validation where values previously rounded to the same double. (#1357)
- Reject space separators in the `date-time` format when format assertions are enabled, while retaining uppercase `T` and lowercase `t` separators. (#1316, #1331) Thanks @curforever
- Accept RFC 3339 `date-time` spellings with `-00:00`, offsets through ±23:59 and fractions longer than nine digits when Ethlo is present. Share grammar/range checks while preserving Ethlo's historical leap-second table and the fallback's possible-leap-second policy; inherited historical-table differences remain. (#1316)
- With `typeLoose` enabled, numeric `enum` members now match strings by exact decimal value on both master and 2.x: `enum: [100]` accepts `"100"`, `"100.0"` and `"1E+2"`. Previously master required normalized exponent text while 2.x used plain decimal text. This intentionally broadens accepted numeric spellings. Inputs must follow JSON number syntax; whitespace, leading `+`, leading integer zeros and numeric separators are rejected. Signed zero and equivalent trailing-zero/exponent forms compare equally. Exponents are scanned with bounded arithmetic without expanding zeros or constructing a large exponent integer. Strict mode, literal string members, container handling, non-finite member text and protected enum conversion hooks retain their existing behavior. The comparison uses the enum node's existing decimal value; precision already lost by schema parsing is not recovered. (#1349)
- Share numeric value equality across `const`, `enum` and `uniqueItems`, including numbers nested in arrays and objects. Numeric hashing handles extreme decimal scales without overflowing during trailing-zero normalization; non-finite float and double nodes compare consistently. Preserve `enum` conversion hooks; skip container members during loose string matching and prepare scalar matching values once. (#1307)
- Preserve count and length limits beyond the `int` range for `minItems`, `maxItems`, `minProperties`, `maxProperties`, `minLength`, `maxLength`, `minContains`, and `maxContains`. Count-limit error arguments are ungrouped Strings; plain integer limits keep their full decimal spelling, while exponent-form decimals remain bounded in size. Contains annotations use the parsed node's own numeric value and type without int-range coercion. Accepted YAML numeric separators retain their meaning. (#1334, #1346)
- Store lossy count values in ordinary DecimalNodes so copies and moved/rebuilt schema trees retain precision without a global side table. Contains annotations expose the node's Number value/type. Integral floating/decimal count messages use plain digits through 100 integer digits and bounded scientific form beyond that; integer nodes keep full spelling. Count tokens outside BigDecimal's parsing range retain ordinary Infinity/underflow behavior. The original count-name-only finite precision policy is generalized in #1357. (#1350)
- Without Ethlo on the classpath, the `date-time` format now checks the date with the rules of the `date` format and the time with the rules of the `time` format instead of `OffsetDateTime.parse(..)`. It rejects a time without seconds (`2020-01-01T12:00Z`), an offset without minutes (`+01`) and an empty fraction (`12:00:00.Z`), which Ethlo already rejected, as well as an offset with seconds (`+01:00:00`). It accepts an offset up to `23:59` and a fraction longer than nine digits, which RFC 3339 allows, and a leap second at the end of a June 30 or a December 31 in UTC, which it used to reject. Compared with Ethlo, the fallback provides less accurate leap-second validation because it does not check that a leap second was actually inserted on that date. The subsequent shared grammar changes in #1355 also enable these offset/fraction forms with Ethlo and reject space separators on both paths. (#1316, #1337, #1335, #1338) Thanks @Obrams
- The `time` format now rejects a leap second with an hour or minute out of range (`24:59:60+01:00`, `23:89:60+00:30`, `45:59:60+22:00`), which it used to accept. A time without seconds (`12:00Z`) was already rejected. (#1316, #1337)
- Ignore zero `multipleOf` divisors returned by custom validators, regardless of scale, matching the default conversion. (#1328, #1329) Thanks @PHJ2000
- Display `multipleOf` divisors in error messages using plain notation when it fits within 32 characters or is no longer than `BigDecimal.toString()`, including values returned by custom validators. Check the length before expanding to plain notation to avoid excessive padding for extreme scales. (#1328, #1329) Thanks @PHJ2000
- `MultipleOfValidator.getDivisor` and `getDividend` now preserve exact integral and BigDecimal values. Custom validators, including overrides calling `super`, receive these exact values; validation uses hook results without further rounding. Integral dividend scales can change (for example, `2.0` becomes `2`), which affects scale-sensitive comparisons in overrides. Mixed integral/Double or Float inputs above 2^53 can produce different results. Precision already lost when parsing floating-point values is tracked separately in #1293. (#1286, #1290) Thanks @PHJ2000
- Extend document-root unknown-keyword suppression to external `$ref` JSON Pointer targets. Keep container and direct-schema caches separate so direct registry loads retain normal diagnostics regardless of registry load order, including rejection by `DisallowUnknownKeywordFactory`. Within one schema, a whole-document reference following a JSON Pointer reference can still reuse the container and suppress root diagnostics, including strict-factory rejection. Apply the container annotation fallback after nullable/discriminator special handling and make the container marker volatile. (#1325, #1326)
- Treat unknown document-root fields as annotations when loading a schema by JSON Pointer fragment, while preserving known keyword processing and diagnostics in subschemas. With `DisallowUnknownKeywordFactory`, such fragment loads now succeed instead of throwing on unknown root fields; direct document loads still throw. If the selected schema references the root with `$ref: "#"`, unknown root fields also remain annotations and do not reach the unknown-keyword factory. (#1205, #1323)
- Unlimited validation/walking bypasses execution counters and keeps the original recursion frame structure. During an active limited execution, reentrant convenience calls share the budget and the caller's evaluation path; unlimited calls retain their legacy root-path initialization.
- Exhausted contexts reject public errors/annotation access. Walk listeners can inspect `ExecutionContext.isEvaluationAborted()` and `getEvaluationAbort()` during cleanup; an empty error slice after abort is not a validity verdict. Subclass builders supporting limits must use the protected builder constructor or forward both limits explicitly, since the legacy seven-argument constructor remains unlimited.
- `Error.getMessageKey()` now returns the message key when the schema supplies a custom message, such as `type` or `required`, instead of the custom message text. Unresolved `$ref`, `$dynamicRef` and `$recursiveRef` errors return `internal.unresolvedRef` instead of `Reference {0} cannot be resolved`. Use `getMessage()` for the text and `isCustomMessage()` to detect custom messages. Errors created without a key still use their message pattern as the key. (#1319, #1320)
- Validate fractional seconds and reject trailing text in the `time` format. (#1308, #1314) Thanks @MoChiUaena
- Ignore `minContains` and `maxContains` before Draft 2019-09, and treat `maxContains < minContains` as a validation failure rather than a schema error. (#1303, #1295) Thanks @ItsDeadlyProgrammer
- Correct `uniqueItems` validation for non-array inputs and compare items without copying them. (#1297, #1305) Thanks @PHJ2000 and @ItsDeadlyProgrammer
- Add an error reference document and document recursive applicator costs and invalid `multipleOf` divisors and bounds. (#1317, #1287, #1332, #1358)
- Ensure the Issue792 and space-separator regression tests run. (#1371) Thanks @sharanggupta
- Update Ethlo from 1.14.0 to 1.17.0 for date-time offset validation. (#1313) Thanks @MoChiUaena
- Change Jackson from 3.2.1 to 3.1.8, following intermediate upgrades to 3.2.3 and 3.2.4. (`231c34b`, `377877b`, `558cc18`)
- Upgrade SLF4J from 2.0.19 to 2.0.20, test dependencies Logback from 1.6.3 to 1.6.6 and JUnit from 6.0.1 to 6.1.3, Maven GPG from 3.2.7 to 3.2.8, and Central Publishing from 0.11.0 to 0.12.0. (`95825f3`, `83905ab`, `16f3495`, `f2d22d1`, `5515315`, `276fd58`)


## 3.0.8- 2026-09-30

### Added

### Changed
- Expose `Error.isCustomMessage()` to identify messages supplied by the schema through the configured error message keyword, while preserving the existing `Error` constructor's binary compatibility and JSON serialization format. (`680d7b3`, `f8c7659`)
- Reject leading or interior empty labels and names consisting only of label separators in the `idn-hostname` format (#1274) Thanks @dngr2
- Allow apostrophes in `uri-template` literals (#1275) Thanks @dngr2
- Honor `PathType` when formatting schema locations in `DiscriminatorValidator` exceptions (#1281) Thanks @youdie006
- Resolve the OpenAPI `nullable` keyword through `allOf`/`oneOf`/`anyOf`, `if`/`then`/`else` and `$ref`/`$dynamicRef`/`$recursiveRef` ancestors, to any depth and in any order. `nullable` on a schema composed through these keywords now applies to the value they describe, for both the `type` and `enum` keywords (#1278, #1279, #1283) Thanks @tomakehurst
- `nullable` on a container no longer applies to the values described by its `properties`, `items` and `additionalProperties` subschemas. Previously a `nullable` container made its children accept `null`. Schemas relying on that must declare `nullable` on the child itself. (#1283) Thanks @tomakehurst
- `oneOf` no longer requires exactly one matching branch when the value is `null` and a `nullable` ancestor permits it. Every branch accepts `null` in that case, so `{"nullable": true, "oneOf": [ ... ]}` previously reported that more than one branch matched. Branch errors are still reported when no branch matches. (#1283) Thanks @tomakehurst
- `nullable` no longer applies inside a `not` subschema, so `{"nullable": true, "not": {"type": "string"}}` now accepts `null` where it previously reported a `not` error. (#1283) Thanks @tomakehurst
- With `typeLoose` enabled, the empty string no longer satisfies an `enum` on a `nullable` schema. `null` was previously held in the accepted set and compared as text, where it renders as the empty string, so `{"enum": ["a"], "nullable": true}` accepted `""`. Only an actual `null` is accepted now. (#1283) Thanks @tomakehurst
- A `nullable` declared alongside `$ref` is now ignored at the root of an OpenAPI 3.0 schema as it already was elsewhere, so `{"$ref": "...", "nullable": true}` rejects `null`. Siblings of a Reference Object are ignored in OpenAPI 3.0. (#1283) Thanks @tomakehurst
- Add regression coverage for YAML `.nan`, `.inf` and `-.inf` values producing validation type errors instead of parser exceptions with Jackson 3.2.1 (#1228, #1282) Thanks @patpatpat123
- Upgrade SLF4J from 2.0.17 to 2.0.19 and the test dependency Logback from 1.5.22 to 1.6.3. (`759445b`, `3d9971d`, `2575a02`)
- Upgrade Maven Surefire and Surefire Report from 3.5.4 to 3.6.0, and the Central Publishing Maven plugin from 0.7.0 to 0.11.0. (`f26327c`, `4649209`)
- Upgrade the benchmark workflow to `actions/checkout@v7` and `actions/setup-java@v6`. (`6f5d6c1`)

## 3.0.7- 2026-08-20

### Added

### Changed
- fixes #1277 upgrade jackson to 3.2.1 to resolve a security vulnerability
- ix: uniqueItems compares numbers by value, not by node type (#1273) Thanks @dngr2
- Honor PathType when formatting SchemaException locations (#1272) Thanks @kalayciburak
- Reject non-ASCII whitespace in idn-email and format tests (#1268) Thanks @el-psy-kongroo-d
- Reject non-ASCII whitespace in email format (#1267) Thanks @el-psy-kongroo-d


## 3.0.6- 2026-07-07

### Added

### Changed
- Fall back to the library class loader for classpath resources (#1265) Thanks @joaodinissf
- Add schema tests (#1260) (#1261) Thanks @gjvoosten
- Bump jackson to 3.1.4 to fix CVE-2026-54512 and CVE-2026-54513 (#1263) Thanks @olinoskar
- Reduce per-validation allocation in ExecutionContext (#1259) Thanks @nishantmehta
- test: re-enable and strengthen recursive $ref SelfRefTest (#1258) Thanks @koteshyelamati
- simplify additionalItems validation flow (#1256) Thanks @Oz-er


## 3.0.5- 2026-06-21

### Added

### Changed
- fixes #1252 problem with additionalProperties schema in jsconfig schema (#1253)
- fixes #1174 TextNodes as schema seem to validate any value (#1250)


## 3.0.4- 2026-06-10

### Added

### Changed
- fixes #1248 validating draft4 schemas (#1249)


## 3.0.3- 2026-05-27

### Added

### Changed
- fixes #1246 Coercion bug (#1247)
- Cleanup of IOException leftovers after update to jackson3 (#1244) Thanks @afiluba


## 3.0.2- 2026-04-14

### Added

### Changed
- Upgrade Jackson from 3.1.0 to 3.1.1 to fix CWE-770 (#1236) Thanks @cjun-coveo
- Support handling of non-finite numbers if present (#1241) Thanks @justin-tay

## 3.0.1- 2026-03-10

### Added

### Changed

- Upgrade Jackson from 3.0.3 to 3.1.0 to fix CVE-2026-29062 (#1236) Thanks @AhsanSheraz
- Fix minimum maximum validators with type array (#1227) Thanks @justin-tay
- Add method to SpecificationVersion to determine from schema node (#1221) Thanks @justin-tay
- update contributor list in README.md


## 3.0.0- 2025-12-13

### Added

### Changed

- Upgrade to Jackson 3 and JDK 17 (#1219) Thanks @justin-tay


## 2.0.1- 2025-12-11

### Added

### Changed

- Skip processing of properties keyword if not an object (#1217) Thanks @justin-tay
- Allow for default dialect id not to be specified and throw an exception (#1212) Thanks @justin-tay
- Fix multipleOf error message for fractional digits greater than 3 (#1210) Thanks @justin-tay

## 2.0.0- 2025-10-25

### Added

### Changed

- Fix ref with sibling id from 2019-09 (#1203) Thanks @justin-tay
- Refactor walk and update docs (#1202) Thanks @justin-tay
- Fix matching of $ when there are trailing newlines (#1201) Thanks @justin-tay
- Refactor evaluation context out from validator state (#1199) Thanks @justin-tay
- Main refactor for 2.x (#1198) Thanks @justin-tay
- Refactor set to list in execution context (#1197) Thanks @justin-tay
- Refactor and remove validation message handler (#1196) Thanks @justin-tay
- Add benchmark for performance regression testing (#1195) Thanks @justin-tay

## 1.5.9- 2025-09-13

### Added

### Changed

- Fix idn-hostname format and update json schema test suite (#1191) Thanks @justin-tay
- Fix JoniRegularExpression compatibility issues with ECMA-262 (#1193) Thanks @justin-tay
- Fix time format validation (#1188) Thanks @justin-tay
- Fix eclipse junit issue due to m2e-core (#1189) Thanks @justin-tay
- Support readOnly and writeOnly for required validation (#1186) Thanks @justin-tay
- Spanish translations (#1183) Thanks @MickMonaghanGW
- Upgrade to ITU 1.14.0 (#1184) Thanks @ethlo
- Add mpenet/legba to list of librairies (#1181) Thanks @mpenet

## 1.5.8- 2025-06-27

### Added

### Changed

- upgrade maven-gpg to 3.2.7
- Fix walk with validate when node is null (#1169) Thanks @justin-tay
- add central-publishing-maven-plugin


## 1.5.7- 2025-05-23

### Added

### Changed

- upgrade nexus-staging verison
- Fix OverrideValidatorTest (#1159) Thanks @justin-tay
- update slf4j to 2.0.17
- update jackson to 2.18.3


## 1.5.6- 2025-02-19

### Added

### Changed

- Set requires static for optional and excludable dependencies (#1155) Thanks @justin-tay
- Fix NPE when walking a missing node that will have missing properties (#1152) Thanks @justin-tay
- Fix relative iris with colons (#1147) Thanks @justin-tay
- Fix explicit disabling of format assertions (#1145) Thanks @justin-tay

## 1.5.5 - 2025-01-14

### Added

### Changed

- Fix custom error message for union type (#1138) Thanks @justin-tay
- Update itu 1.10.2 -> 1.10.3 (#1143) Thanks @MelvinFrohike

## 1.5.4 - 2024-11-24

### Added

### Changed

- Fix nullable issue (#1134) Thanks @justin-tay
- fixes #1131 pom.xml scm url URI is invalid (#1132)
- Remove warning for exclusiveMinimum and exclusiveMaximum for Draft 4 (#1127) Thanks @justin-tay
- Clean up code (#1130) Thanks @jkosternl
- Test Code Cleanup (#1128) Thanks @jkosternl

## 1.5.3 - 2024-10-31

### Added

### Changed

- Upgrade many libraries (#1122) Thanks @jkosternl
- Fix hasAdjacentKeywordInEvaluationPath optimisation (#1124) Thanks @justin-tay
- Correct URL to jsonschema-validation-output-machines.md documentation (#1121) Thanks @jkosternl


## 1.5.2 - 2024-09-19

### Added

### Changed

- Fix exclusiveMinimum and exclusiveMaximum for OpenAPI 3.0 (#1115) Thanks @justin-tay
- Bump jackson-databind from 2.17.1 to 2.17.2 (#1111) Thanks @justin-tay
- Bump io.undertow:undertow-core from 2.2.33.Final to 2.2.35.Final (#1110) Thanks @justin-tay
- Fix PatternValidator to not log for fail fast (#1106) Thanks @justin-tay

## 1.5.1 - 2024-07-25

### Added

### Changed

- Fix enum validator messages for object, array and text nodes (#1095) Thanks @justin-tay
- Optimize hasAdjacentKeywordInEvaluationPath (#1092) Thanks @justin-tay

## 1.5.0 - 2024-07-05

### Added

### Changed

- Improve performance and fixes (#1086) Thanks @justin-tay
- Fix activeDialect for custom meta schema (#1084) Thanks @justin-tay
- Remove alternate custom error message mechanism (#1083) Thanks @justin-tay
- Fix evaluationPath and schemaLocation in getSubSchema for number in fragment (#1081) Thanks @justin-tay
- Bump io.undertow:undertow-core from 2.2.31.Final to 2.2.33.Final (#1080) Thanks @justin-tay
- Add security considerations and mitigations (#1079) Thanks @justin-tay
- Fix oneOf when discriminator enabled but no discriminator (#1078) Thanks @justin-tay
- Fix json pointer with number in fragment (#1077) Thanks @justin-tay


## 1.4.3 - 2024-06-25

### Added

### Changed

- Fix schema location with hash in fragment (#1075) Thanks @justin-tay

## 1.4.2 - 2024-06-21

### Added

### Changed

- Resolve javadoc warning messages #1073
- Fix iri, iri-reference, uri and uri-reference (#1071) Thanks @justin-tay
- fixes #1072 Downgrade maven-source-plugin to 3.2.1

## 1.4.1 - 2024-06-20

### Added

### Changed

- Add builder for SchemaValidatorsConfig (#1068) Thanks @justin-tay
- Improve documentation on regular expressions (#1066) Thanks @justin-tay
- Adds JsonNodeReader (#1065) Thanks @justin-tay
- Bump jackson-databind from 2.17.0 to 2.17.1 (#1064) Thanks @justin-tay
- Deprecate validateAndCollect in favor of explicitly calling loadCollectors (#1063) Thanks @justin-tay
- Set initial array list size (#1062) Thanks @justin-tay
- Refactor to make more fields final (#1060) Thanks @justin-tay
- Deprecate config to disable unevaluatedItems and unevaluatedProperties evaluation as no longer needed (#1059) Thanks @justin-tay
- Add GraalJS regular expression and factory implementation (#1058) Thanks @justin-tay
- Allow customization of const message to include input value (#1057) Thanks @justin-tay
- Optimize logging by creating a debug flag (#1054) Thanks @justin-tay
- Release delegate held by cached supplier (#1056) Thanks @justin-tay
- Remove incorrect logic for oneOf, anyOf and properties (#1053) Thanks @justin-tay
- Detect invalid escape for ecmascript (#1049) Thanks @justin-tay
- Fix uri and uri-reference incorrect validation failure (#1052) Thanks @justin-tay
- Fix for incorrect validation failure for %-encoded '[' and ']' characters. (#1051) Thanks @4naesthetic
- Optimize getValueNodeType (#1048) Thanks @justin-tay
- Allow tracking of json node location information (#1046) Thanks @justin-tay
- Update example in javadoc for JsonMetaSchema builder (#1043) Thanks @khouari1
- Validate allOf, oneOf and anyOf contains array (#1039) Thanks @justin-tay
- Update JSON Schema badges (#1041) Thanks @justin-tay
- Fix schema location for escaped json pointer (#1038) Thanks @justin-tay
- Allow customization of assertion for outputunit (#1033) Thanks @justin-tay
- change example.com connection error IOException (#1028)
- Fix broken link in README (#1029) Thanks @danielaparker
- Update dependency versions (#1023) Thanks @justin-tay
- upgrade slf4j to 2.0.13
- upgrade jackson to 2.17.0
- Add options to control caching of schemas (#1018) Thanks @justin-tay
- Update github actions (#1022) Thanks @justin-tay
- Fix code example in README.md (#1020) Thanks @tombentley
- Fix the broken link to if-then-else.json (#1014) Thanks @emmanuel-ferdman
- Changed defs to $defs in compatibility.md (#1013) Thanks @danielaparker
- Add OpenAPI JsonMetaSchema (#1011) Thanks @justin-tay
- Fix walk for if validator with validation (#1010) Thanks @justin-tay
- Fix 2012-12 typo (#1008) Thanks @justin-tay
- Check type validator is of correct class (#1003) Thanks @justin-tay
- Fix root classpath resolve (#1000) Thanks @justin-tay
- upgrade undertow to 2.2.31.Final (#998)
- Walk items schema instead of walking instance data (#993) Thanks @justin-tay


## 1.4.0 - 2024-03-16

### Added

### Changed

- Explicitly handle if the discriminator property value is null (#988) Thanks @justin-tay
- Refactor walk (#986) Thanks @justin-tay
- Fixes uri, uri-reference, iri, iri-reference formats and does iri to uri conversion (#983) Thanks @justin-tay
- Support custom vocabularies and unknown keyword and meta-schema handling (#980) Thanks @justin-tay
- Fix message (#975) Thanks @justin-tay
- Make ethlo excludable (#974) Thanks @justin-tay

## 1.3.3 - 2024-02-19

### Added

- Support GraalVM and refactor (#972) Thanks @justin-tay

### Changed

- Fixes for discriminator (#971) Thanks @justin-tay
- Fix validation messages (#969) Thanks @justin-tay
- Add unevaluatedProperties test (#968) Thanks @justin-tay
- Reduce memory usage and improve performance (#966) Thanks @justin-tay
- Set result at the end of schema processing (#963) Thanks @justin-tay


## 1.3.2 - 2024-02-07

### Added

### Changed


- Update upgrading doc on fail fast (#961) Thanks @justin-tay
- Improve schema retrieval docs (#959) Thanks @justin-tay
- Refactor format validation (#958) Thanks @justin-tay
- Add test for OpenAPI 3.1 schema validation (#956) Thanks @justin-tay
- Fix patternProperties annotation (#955) Thanks @justin-tay
- Add test for type integer (#954) Thanks @justin-tay
- Improve vocabulary support (#953) Thanks @justin-tay
- Fix resolve (#952) Thanks @justin-tay
- Locale.ENGLISH should set. (#951) Thanks @justin-tay
- Fix issues with hierarchy output report (#947) Thanks @justin-tay
- Add test for type loose for array and update doc for behavior (#946) Thanks @justin-tay
- Support type loose for multipleOf validator (#945) Thanks @justin-tay
- Fix for required annotations for evaluation not collected (#944) Thanks @justin-tay


## 1.3.1 - 2024-01-31

### Added

### Changed

- fixes #942 Add annotation support refactor keywords to use annotations implement output formats. Thanks @justin-tay

## 1.3.0 - 2024-01-26

### Added

### Changed

- fixes #934 update javadoc and a test case.
- fixes #931 Support Draft 2020-12 and refactor schema retrieval. Thanks @justin-tay
- fixes #930 Fix getSchema() anchor fragment lookup. Thanks @justin-tay
- fixes #929 Upgrade ITU library to version 1.8. Thanks @ethlo

### Upgrade Guide

With #931 implemented, it breaks the API. Users code might need to change in order to move to this version.

## 1.2.0 - 2024-01-19

### Added

### Changed

- fixes #913 Update docs on CollectorContext. Thanks @justin-tay
- fixes #910 Refactor validation message generation. Thanks @justin-tay
- fixes #923 Basic test on URI create to improve coverage. Thanks @pradoshtnair
- fixes #915 Refactor of paths. Thanks @justin-tay
- fixes #922 Support schema resource. Thanks @justin-tay

### Upgrade Guide

With #915 and #922 implemented, it breaks the API. Users code might need to change in order to move to this version.

## 1.1.0 - 2023-12-15

### Added

### Changed

- fixes #906 Cannot load JSON schemas with URN value in id field. Thanks @martin-sladecek
- upgrade logback to 1.4.14
- fixes #896 Refactor to remove ThreadLocal usage. Thanks @justin-tay
- upgrade slf4j to 2.0.9
- fixes #900 compile configuration is depricated. Thanks @saurvkmr
- fixes #898 Escape single quotes in validation messages. Thanks @sdurrenmatt
- fixes #888 Fix JDK regex support. Thanks @Stephan202
- fixes #891 fix: make JsonSchemaFactory more thread-safe. Thanks @mpayne-coveo
- fixes #876 Adapt collector context documentation. Thanks @holgpar
- fixes #890 Added test cases for not allowed validator, Handled invalid keyword. Thanks @Ketul3012
- fixes #887 Fix pl_PL message translations. Thanks @brempusz
- fixes #886 Fix invalid class passed to getLogger. Thanks @brempusz
- upgrade jackson to 2.15.3
- fixes #883 docs clarify commons-lang3 exclusion only required for 1.0.81. Thanks @JonasGroeger
- fixes #866 Fix identation in example in walkers.md. Thanks @bpaquet

### Upgrade Guide

With #896 implemented, it breaks the API. Users code might need to change in order to move to this version.


## 1.0.87 - 2023-09-08

### Added

- fixes #852 New resource bundle languages added for issue. Thanks @channaveer1

### Changed

- fixes #837 Use correct namespace URI to pass XML validation. Thanks @@jbliznak


## 1.0.86 - 2023-07-05

### Added

- fixes #825 Adds support for $recursiveAnchor and $recursiveRef. Thanks @fdutton

### Changed

- fixes #827 Stops unevaluatedProperties and unevaluatedItems being applied recursively. Thanks @aznan2
- fixes #834 Always normalize uri keys of JsonSchemaFactory.jsonMetaSchemas on both read and write. Thanks @stacywsmith


## 1.0.85 - 2023-06-22

### Added

- fixes #823 Adds support for writeOnly. Thanks @fdutton

### Changed

- fixes #819 Reverts Undertow version to 2.2.25.Final. Thanks @fdutton


## 1.0.84 - 2023-06-09

### Added

- fixes #813 Adds support for walking if-then-else. Thanks @fdutton
- fixes #811 Adds support for walking dependentSchemas. Thanks @fdutton

### Changed

- fixes #816 Ignores fail-fast when evaluating a member of an applicator. Thanks @fdutton
- fixes #815 Corrects Java's failure to match an end anchor when immediately preceded by a quantifier. Thanks @fdutton
- fixes #812 Ensures context is reset after validating regardless of which method is used by the client. Thanks @fdutton
- fixes #809 Ignores siblings of $ref when dialect is Draft 4, 6 or 7. Thanks @fdutton
- fixes #807 Updates Jacoco configuration to ignore the embedded Apache code. Thanks @fdutton
- fixes #790 Simplifies how evaluated properties and array items are tracked. Thanks @fdutton
- fixes #806 Enables unit-tests for refRemote validation. Thanks @fdutton
- fixes #805 Corrects issue with deserializing JSON Schema Test Suite tests. Thanks @fdutton
- fixes #801 Support config param to disable custom messages from schema. Thanks @anjnerajat
- fixes #795 Supports fail-fast when a pattern does not match. Thanks @fdutton
- fixes #793 Updating jackson version to 2.15.2

## 1.0.83 - 2023-05-26

### Added
- fixes #779 Adds support for cross-draft validation. Thanks @fdutton
- fixes #777 Adds support for handling integer overflow. Thanks @fdutton

### Changed

- fixes #788 update JsonSchema to fix the javadoc issues
- fixes #787 Allows to override date-time and duration validators. Thanks @josejulio
- fixes #786 Allow walking of schema for items keyword when non-array node is provided. Thanks @anjnerajat
- fixes #783 Resolves improper anchoring of patternProperties. Thanks @fdutton


## 1.0.82 - 2023-05-20

### Added
- fixes #775 Adds support for validating idn-hostname and idn-email. Thanks @fdutton
- fixes #769 Add minContains / maxContains correct keywords. Thanks @vwuilbea-in
- fixes #768 Adds support for validating an IRI. Thanks @fdutton
- fixes #766 Supports iri-reference format validation. Thanks @fdutton
- fixes #764 Supports uri-reference format. Thanks @fdutton
- fixes #762 Supports relative-json-pointer validation. Thanks @fdutton
- fixes #758 Adds support for validating uri-template formats. Thanks @fdutton

### Changed

- fixes #760 Enables validation of json-pointer formats. Thanks @fdutton
- fixes #752 Bug fix for JSON Pointer parsing. Thanks @costas80
- fixes #754 Resolves incomplete validation of unevaluatedProperties. Thanks @fdutton
- fixes #750 Escape double-quote in produced JSON Path expressions. Thanks @costas80
- fixes #749 Enables unit-tests for the unevaluatedItems keyword. Thanks @fdutton
- fixes #686 Better localisation support. Thanks @costas80
- fixes #741 Updates LICENSE and NOTICE to comply with section 4d of the Apache License. Thanks @fdutton
- fixes #738 Enables unit-tests for ECMA 262 regular expressions. Thanks @fdutton
- fixes #735 Enables unit-tests for 'not' keyword. Thanks @fdutton
- fixes #733 Updates tests from JSON Schema Test Suite. Thanks @fdutton


## 1.0.81 - 2023-04-30

### Added

### Changed

- fixes #731 Improves performance. Thanks @fdutton
- fixes #730 Removes need for network access when executing unit-tests. Thanks @fdutton
- fixes #728 Adds explicit Java module descriptor for JDK9+. Thanks @aalmiray
- fixes #725 custom uri fetcher doc. Thanks @michapojo
- update the contributors and sponsors
- fixes #720 Produces validation messages when oneOf has no valid schemas. Thanks @fdutton

## 1.0.80 - 2023-04-18

### Added

### Changed

- fixes #709 Throw the exception as it is in I18nSupport. Thanks @rishabh413
- update javadoc comments
- fixe #716 Adds support for unevaluatedProperties that uses a non-boolean schema. Thanks @fdutton
- fixes #714 Adds explicit support for tracking evaluated properties. Thanks @fdutton
- fixes #712 Corrects malformed tests. Thanks @fdutton
- fixes #710 Add support for the Draft 2020-12 interpretation of prefixItems. Thanks @fdutton
- fixes #708 remove System.exit from I18nSupport.
- fixes #707 Corrects treating 1.0 as an integer. Thanks @fdutton
- fixes #706 Adds support for validating regular expressions. Thanks @fdutton
- fixes #705 Adds support for email addresses containing an IPv6 literal value. Thanks @fdutton
- fixes #704 Adds support for validating leap seconds. Thanks @fdutton
- fixes #703 Corrects validation of duration and provides the option to validate against the ISO 8601 duration format. Thanks @fdutton
- fixes #720 Adds support for minContains and maxContains. Thanks @fdutton
- Updates tests from JSON Schema Test Suite. Thanks @fdutton
- fixes #698 avoid warning for additionalItems keyword
- fixes #697 Moves JSON Schema Test Suite to a separate test-resources folder. Thanks @fdutton
- fixes #696 add then and else to as NonValidationKeyword for v7
- fixes #690 Uses JUnit dynamic tests to generate tests from specification files. Thanks @fdutton
- upgrade slf4j to 2.0.7
- upgrade logback to 1.4.6.
- fixes #687 Return valid JSONPath (or JSONPointer) expressions for each ValidationMessage. Thanks @costas80
- fixes #688 CI Bump used latest non-LTS Java: 19 -> 20. Thanks @valfirst

## 1.0.79 - 2023-03-27

### Added

### Changed

- add a doc for metaschema validation
- fixes #682 Adds support for translating one URI into another. Thanks @fdutton
- fixes #604 add disabled test case to reproduce the NPE.
- fixes changing ReadOnlyValidator to use boolean property instead of array. Thanks @jorgesartori
- fixes #679 Add option to disable uri schema cache in JsonSchemaFactory. Thanks @Kaaviyan
- fixes #664 Avoid throwing exceptions and error-level logging. Thanks @CremboC
- fixes #675 Update README.md file. Thanks @hcnicepink
- fixes #672 add multiple language doc.
- fixes #671 Support time offsets in the time format. Thanks @JDziurlaj


## 1.0.78 - 2023-03-04

### Added

### Changed

- update the README.md to indicate that 202012 version is only partially supported.
- fixes #668 handle references to yaml sub-schemas. Thanks @danfelicetta-RL
- fixes #664 Provide/unify schema path for applicator schemas. Thanks @htdan
- fixes #666 Clarify usage of Apache commons lang in README.md. Thanks @loadedice
- fixes #663 Use full schema path to look up type validators for anyOf operator. Thanks @pshevche
- fixes #661 Make DependentRequired error message more helpful. Thanks @bernie-schelberg-mywave


## 1.0.77 - 2023-02-13

### Added

- fixes #637 Setup CI based on GH Actions. Thanks @valfirst
- fixes #635 add persian language to json validator. Thanks @mahdimalverdi
### Changed

- upgrade jackson to 2.14.2
- fixes #651 Map BinaryNodes to type string. Thanks @k-oliver
- fixes #649 Improve logging performance. Thanks @valfirst
- fixes #648 Drop unused test dependency: Mockito. Thanks @valfirst
- fixes #647 Use Javadoc badge with dynamic version instead of plain link in README. Thanks @valfirst
- fixes #646 Add ability to detect spec version optionally. Thanks @valfirst
- fixes #645 Add MavenCentral badge to README. Thanks @valfirst
- fixes #644 Improve example of Gradle dependency in README. Thanks @valfirst
- fixes #643 Make sure all constants are static final. Thanks @valfirst
- fixes #642 Remove unused fields from JsonSchemaVersion. Thanks @valfirst
- fixes #641 Improve error messages on spec version detection. Thanks @valfirst
- fixes #640 Update build badge from README to point GH Actions CI. Thanks @valfirst
- fixes #639 Drop Travis CI config. Thanks @valfirst
- fixes #638 Restore code coverage calculation. Thanks @valfirst
- fixes #636 Adding tests for overriding error messages at schema level for individual keywords. Thanks @anjnerajat
- fixes #634 Quick fix for issue causing the wrong custom message to be used. Thanks @chaosape
- fixes #627 custom message for format. Thanks @vickyrathod

## 1.0.76 - 2022-12-19

### Added

### Changed

- fixes #629 adding new walk method to start walking from a specific part of a given schema node. Thanks @prashanthjos

## 1.0.75 - 2022-12-10

### Added

### Changed

- fixes #628 schema path fixes in oneOf,allOf and anyOf validators. Thanks @prashanthjos

## 1.0.74 - 2022-12-02

### Added

### Changed

- upgrade undertow to 2.3.0.Final
- upgrade jackson to 2.14.0
- fixes #620 upgrade commons-lang3 to 3.12.0
- fixes #619 Add support for subschema references in getSchema. Thanks @aznan2
- fixes #626 Correcting the oneOf,anyOf and allOf child schema validators. Thanks @prashanthjos
- fixes #617 Beautify code blocks. Thanks @limboinf
- fixes #614 Update spec version tests. Thanks @tuncererdogan
- fixes #613 Update the specversion.md and pom.xml. Thanks @tuncererdogan

## 1.0.73 - 2022-09-19

### Added
- fixes #593 Add validator for duration format. Thanks @iouakrim

### Changed

- upgrade undertow to 2.2.18.Final to 2.2.19.Final
- fixes #563 Support adding custom message at attribute level. Thanks @makeItEasyQ
- fixes #606 Handle matched state in AnyOfValidator. Thanks @sgerke-1L
- fixes #598 Add italian translation. Thanks @sbernardo
- fixes #594 Remove commons lang as a compile time dependency. Thanks @agentgt
- fixes #592 Add NonValidationKeyword "else" on 201909 and 202012. Thanks @ionutalex88


## 1.0.72 - 2022-07-17

### Added

### Changed

- upgrade undertow to 2.2.14.Final to 2.2.18.Final
- fixes #586 Add V202012 to SpecVersionDetector And JsonMetaSchema Thanks @Tuxzx
- fixes #585 Changed data type to preserve order of schema attributes. Thanks @sabarinathan590

## 1.0.71 - 2022-06-15

### Added

### Changed

- upgrade jackson to 2.13.3
- upgrade logback to 1.2.11
- upgrade slf4j to 1.7.36
- fixes #575 upgrade com.ethlo.time:itu to version 1.7.0 Thanks @jody-mcdonnell
- fixes #380 Add support for draft 2020-12 Thanks @open-abbott
- fixes #582 Fix unevaluatedPropeties with patternProperties and type union. Thanks @jkevan

## 1.0.70 - 2022-05-23

### Added

- fixes #558 Add French translation for validation messages. Thanks @sebastienrospars

### Changed

- fixes #535 part 2 fix the same issue in AnyOfValidator. Thanks @AndreasALoew
- fixes #570 Upgrade javadoc plugin. Thanks @poorguy-tech
- fixes #569 Fix broken tests on non-english setup. Thanks @dreis2211
- fixes #566 Remove unused variable in JsonNodeUtil. Thanks @dreis2211
- fixes #565 Improve performance of URLFactory.create. Thanks @dreis2211
- fixes #561 Prevent from throwing an exception when setting default values. Thanks @josejulio

## 1.0.69 - 2022-04-18

### Added

- fixes #534 Adding Unevaluated properties keyword. Thanks @prashanthjos

### Changed

- fixes #554 removed unnecessary check. Thanks @harishvashistha
- fixes #555 Setting default value even if that value is null. Thanks @harishvashistha
- fixes #544 Fixing unevaluated properties with larger test base. Thanks @prashanthjos
- fixes #552 Add schemaPath to ValidationMessage. Thanks @ymszzq
- fixes #541 Allow fetching properties from map with comparator. Thanks @0x4a616e


## 1.0.68 - 2022-03-27

### Added

- fixes #534 Adding Unevaluated properties keyword. Thanks @prashanthjos

### Changed

- fixes #537 Fix oneOf bug. Thanks @RenegadeWizard and @sychlak
- fixes #511 Improve validation messages (German and default) Thanks @AndreasALoew
- fixes #539 Refactoring-code. Thanks @Sahil3198
- fixes #532 Invalid (non-string) $schema produces NullPointerException. Thanks @christi-square
- fixes #530 Fixed a typo in the validators documentation. Thanks @jontrost
- fixes #529 Updates to German translation. Thanks @rustermi

## 1.0.67 - 2022-03-05

### Changed

- fixes #525 Leap seconds are handled even better Thanks @aznan2 and @Matti Hansson
- fixes #524 Fix handling of leap seconds in date-time validation
- fixes #523 synched ipv4 and ipv6 and fix some gaps for the IP format
- fixes #522 synch the official test suite for draft v4 from schema.org
- fixes #509 NPE with oneOf and custom URI Fetcher or Factory
- fixes #508 Make date-time validation align with RFC3339 Thanks @aznan2 and @Matti Hansson
- fixes #519 Preserve # suffix during metaschema URI normalization Thanks @pondzix
- fixes #516 fix the additionalProperties in oneOf failed test cases
- fixes #505 AdditionalPropertiesOneOfFails test Thanks @huubfleuren
- fixes #510 try to reproduce the issue but failed
- fixes #511 Add German validation messages. Thanks @rustermi
- fixes #500 Support fragment references using $anchor @Whathecode

## 1.0.66 - 2022-01-24

### Changed

- fixes #496 Improve type validation of integrals. Thanks @christi-square
- fixes #497 Support fragment references using $anchor  @carolkao

## 1.0.65 - 2022-01-07

### Changed

- fixes #492 Sort ValidationMessage by its type. Thanks @jsu216
- fixes #490 Handle the situation when context class loader is null. Thanks @vti and @Viacheslav Tykhanovskyi
- fixes #489 Fix flakiness in CollectorContextTest. Thanks @pthariensflame
- upgrade to logback 1.2.7 to resolve some x-ray warnnings
- upgrade to undertow 2.2.14 to resolve some x-ray warnnings.
- fixes #488 Fix violations of Sonar rule 2142. Thanks @khaes-kth
- fixes #477 apply default in objects and arrays. Thanks @SiemelNaran
- fixes #485 FailFast should not cause exception on if. Thanks @gareth-robinson
- fixes #483 Add Java Syntax Highlighting to specversion.md. Thanks @JLLeitschuh
- fixes #482 upgrade to joni 2.1.41 to resolve a security concern

## 1.0.64 - 2021-11-10

### Changed

- fixes #480 Time format validation supports milliseconds. Thanks @@MatusSivak
- fixes #479 Add dependentRequired and dependentSchemas validators. Thanks @@kmalski

## 1.0.63 - 2021-10-21

### Changed

- fixes #470 OneOfValidator give incorrect message when the wrong json element is not the first one in the list. Thanks @jsu216
- fixes #472 fix i18n doesn't work with locale CHINA. Thanks @wyzfzu


## 1.0.62 - 2021-10-16

### Changed

- fixes #456 OneOf only validate the first sub schema. This was a defect introduced in 1.0.58 and everyone should upgrade to 1.0.62 if you are using 1.0.58 to 1.0.61.

## 1.0.61 - 2021-10-09

### Changed

- fixes #461 1.0.60 Expects type To Be Array. Thanks @bartoszm
- fixes #459 Correcting the ref listeners config in WalkEvent class when fetching the getRefSchema. Thanks @prashanthjos

## 1.0.60 - 2021-09-22

### Changed

- fixes #451 walk method for AnyOfValidator not implemented. Thanks @bartoszm
- fixes #450 changed from isIntegralNumber to canConvertToExactIntegral to support. Thanks @mohsin-sq
- fixes #449 Refactor JSON Schema Test Suite tests. Thanks @olegshtch
- fixes #448 Test CI with JDK 11. Thanks @olegshtch
- fixes #447 Bump JUnit version to 5.7.2. Thanks @olegshtch

## 1.0.59 - 2021-09-11

### Changed

- fixes #445 JsonValidator: mark preloadJsonSchema as default. Thanks @DaNizz97
- fixes #443 $ref caching issue. Thanks @prashanthjos
- fixes #426 Adding custom ValidatorTypeCodes. Thanks @adilath18

## 1.0.58 - 2021-08-23

### Added
-
- fixes #439 add i18n support for ValidationMessage. Thanks @leaves615
- fixes #438 Adding custom message support in the schema. Thanks @adilath18

### Changed

- fixes #436 Relaxation of the discriminator validation. Thanks FWiesner
- fixes #435 Added exampleSetFlag to nonValidationKeyword. Thanks @ShubhamRwt
- fixes #428 A schema with nullable oneOf does not work as expect. Thanks @rongyj
- fixes #429 Update collector-context.md. Thanks @Petapath
- fixes #425 Cannot distinguish the "TextNode" and the "ArrayNode" with single value for oneOf. Thanks @rongyj

## 1.0.57 - 2021-07-09

### Added

### Changed

- fixes #423 make sure additionalPropertiesSchema is not null in AdditionalPropertiesValidator. Thanks @flozano
- fixes #421 Wrong validation of MultipleOfValidator. Thanks @ubergrohman
- fixes #418 201909 false flag keywords additonalItems and then. Thanks @pgalbraith


## 1.0.56 - 2021-07-02

### Added

### Changed

- fixes #416 Circular $ref occurrences with schema.initializeValidators() lead to StackOverflowError. Thanks @FWiesner
- fixes #414 Simplify the uri format validation regexp. Thanks @vmaurin

## 1.0.55 - 2021-06-23

### Added

### Changed

- fixes #411 uri format regexp is fixed to support empty fragment and query string. Thanks @vmaurin

## 1.0.54 - 2021-06-22

### Added

### Changed

- fixes #408 uri format regexp is validating invalid URI. Thanks @vmaurin
- fixes #406 Behavior change of $ref resolution. Thanks @FWiesner

## 1.0.53 - 2021-05-19

### Added

### Changed

- fixes #400 Introduce forceHttps flag in JsonSchemaFactory.Builder. Thanks @hisener

## 1.0.52 - 2021-04-13

### Added

### Changed

- fixes #398 Two issues with OpenAPI 3 discriminators. Thanks @FWiesner
- fixes #396 Implement propertyNames in terms full schema validation. Thanks @JonasProgrammer

## 1.0.51 - 2021-03-30

### Added

### Changed

- fixes #392 NPE due to concurrency bug. Thanks @Keymaster65
- fixes #391 override default EmailValidator, if set custom email format. Thanks @whirosan
- fixes #390 Add discriminator support. Thanks @FWiesner

## 1.0.50 - 2021-03-18

### Added

### Changed

- fixes #387 Resolve the test case errors for TypeFactoryTest
- fixes #385 Fixing concurrency and compilation issues. Thanks @prashanthjos
- fixes #383 Nested oneOf gives incorrect validation error. Thanks @JonasProgrammer
- fixes #379 Add lossless narrowing convertion. Thanks @hkupty
- fixes #378 Upgrade Jackson to 2.12.1 and Undertow to 2.2.4.Final

## 1.0.49 - 2021-02-17

### Added

### Changed

- fixes #375 PropertyNames to return validator value on error. Thanks @Eivyses
- fixes #335 Fixed parallel processing. @Thanks @mweber03

## 1.0.48 - 2021-02-04

### Added

### Changed

- fixes #326 pattern validation for propertyNames. @Thanks @LeifRilbeATG
- fixes #366 Fast fail issue with One Of Validator. Thanks @Krishna-capone

## 1.0.47 - 2021-01-16

### Added

### Changed

- fixes #368 Fixing Walk Listeners Issues. @Thanks prashanthjos
- fixes #363 Date-time validation fails depending on local time zone. Thanks @ennoruijters

## 1.0.46 - 2020-12-30

### Added

### Changed

- fixes #362 Date-time validation fails depending on local time zone Thanks @ennoruijters
- fixes #361 Validation of oneOf depends on schema order @Thanks ennoruijters
- fixes #360 add four project links to the README.md
- fixes #354 OneOf validator is not throwing valid error if any of the child nodes has invalid schemas Thanks @prubdeploy
- fixes #351 Add anchor and deprecated as NonValidationKeywords for v2019-09 draft Thanks @anicolasgar
- fixes #340 YAML source location handling Thanks @ascertrobw

## 1.0.45 - 2020-11-21

### Added

### Changed

- fixes #350 Add builder method that accepts iterable Thanks @wheelerlaw
- fixes #347 NPE at JsonSchema.combineCurrentUriWithIds(JsonSchema.java:90) Thanks @wheelerlaw
- fixes #346 Update docs about javaSemantics flag Thanks @oguzhanunlu
- fixes #345 optimize imports in the src folder
- fixes #343 Improve type validation of numeric values Thanks @oguzhanunlu
- fixes #341 Add contentMediaType, contentEncoding and examples as a NonValidationKeyword Thanks @jonnybbb
- fixes #337 JSON Schema Walk Changes Thanks @prashanthjos

## 1.0.44 - 2020-10-20

### Added

### Changed
- fixes #336 Adding walk capabilities to networknt. Thanks @prashanthjos
- fixes #332 Bump junit from 4.12 to 4.13.1
- fixes #329 JRuby Joni dependency and its dependencies
- fixes #328 Add $comment as a NonValidationKeyword for v7 and v2019 drafts. Thanks @kmalski
- fixes #324 Generate module-info, fix build on JDK11 Thanks @handcraftedbits
- fixes #323 FIX: potential duplicate log entry due to race condition Thanks @kkonrad
- fixes #319 resolve a java doc warning in CollectorContext

## 1.0.43 - 2020-08-10

### Added

### Changed

- fixes #317 Compatible with Jackson 2.9.x. Thanks @pan3793
- fixes #315 implement propertyNames validator for v6, v7 and v2019-09

## 1.0.42 - 2020-06-30

### Added

### Changed

- fixes #311 Split the PatternValidator into 2 classes. Thanks @Buuhuu

## 1.0.41 - 2020-06-25

### Added

### Changed

- fixes #307 Make runtime dependency to org.jruby.joni:joni optional. Thanks @Buuhuu
- fixes #305 Automatically determine schema version from schema file. Thanks @Subhajitdas298
- fixes #297 ValidationContext using is not correct in UUIDValidator. Thanks @qiunju


## 1.0.40 - 2020-05-27

### Added

### Changed

- fixes #294 fixes unknownMetaSchema error with normalized URI

## 1.0.39 - 2020-04-28

### Added

### Changed

- fixes #289 Adding getAll method on CollectorContext class. Thanks @prashanthjos

## 1.0.38 - 2020-04-12

### Added

### Changed

- fixes #281 EmailValidator use ValidatorTypeCode Datetime

## 1.0.37 - 2020-04-06

### Added

### Changed

- fixes #280 NullPointerException in regex pattern validation if no SchemaValidatorsConfig is passed. Thanks @waizuwolf

## 1.0.36 - 2020-03-22

### Added

### Changed

- fixes #273 make the getInstance() deprecated
- fixes #258 Cyclic dependencies result in StackOverflowError. Thanks @francesc79

## 1.0.35 - 2020-03-13

### Added

### Changed

- fixes #272 Use ECMA-262 validator when requested. Thanks @eirnym

## 1.0.34 - 2020-03-12

### Added

### Changed

- fixes #268 Collector Context changes to handle simple Objects. Thanks @prashanthjos
- fixes #266 reformat the code and resolve javadoc warnnings

## 1.0.33 - 2020-03-09

### Added

### Changed

- fixes #264 Handling JSONPointer (URI fragment identifier) with no base uri. Thanks @rzukowski
- fixes #255 Dereferencing subschemas by $id with $ref in the same file does not seem to work. Thanks @rzukowski

## 1.0.32 - 2020-03-07

### Added

### Changed

- fixes #260 Changes for adding collector context. Thanks @prashanthjos

## 1.0.31 - 2020-02-21

### Added

### Changed

- fixes #226 Implements contains. Thanks @Asamsig

## 1.0.30 - 2020-02-11

### Added

### Changed

- fixes #244 Android 6 support. Thanks @msattel
- fixes #247 Resolve schema id from the schema document (for v6 and above). Thanks @martin-sladecek
- fixes #243 Improve accuracy of rounding with multipleOf. Thanks @seamusv
- fixes #242 add customized fetcher and meta schema doc

## 1.0.29 - 2019-12-16

### Added

### Changed

- Update description in pom.xml to match readme.md. Thanks @reftel
- fixes #232 update meta schema URI to https
- fixes #229 move the remotes to resource from draftv4
- fixes #228 support boolean schema in the dependencies validator
- enable const validator test for v6
- fixes #224 support boolean schema for the item validator
- fixes #222 add document for URL mapping

## 1.0.28 - 2019-11-25

### Added

### Changed

- fixes #219 Fix for oneOf when not all properties are matched. Thanks @aznan2

## 1.0.27 - 2019-11-18

### Added

### Changed

- fixes #216 Fix remote ref to follow redirects. Thanks @andersonf
- fixes #214 the if-then-else.json is failed in test for V7 and V2019-09. Thanks @andersonf
- fixes #54 support for draft V6, V7 and V2019-09
- fixes #211 move the current test cases from tests to draft4 folder in the resource

## 1.0.26 - 2019-11-07

### Added

### Changed

- fixes #208 error when same ref name in different ref files. Thanks @andersonf

## 1.0.25 - 2019-11-06

### Added

### Changed

- fixes #206 IF-THEN-ELSE Conditional (Draft 7). Thanks @andersonf

## 1.0.24 - 2019-10-28

### Added

### Changed

- fixes #203 String for Number should fail with the default SchemaValidatorsConfig

## 1.0.23 - 2019-10-28

### Added

### Changed

- fixes #199 More than a million validation errors crashes the application. Thanks @khiftikhar


## 1.0.22 - 2019-10-22

### Added

### Changed

- fixes #200 Use with obfuscation.Thanks @complex1ty

## 1.0.21 - 2019-10-17

### Added

### Changed

- fixes #192 upgrade jackson to 2.9.10
- fixes #190 OneOfValidator cannot validate object with multiple properties.Thanks @ddobrin
- fixes #188 couldnot validate the email format in json schema
- fixes #187 SchemaValidatorsConfig not propagated

## 1.0.20 - 2019-09-10

### Added

### Changed

- fixes #183 Validation error when field is nullable and consumer sends in a null value. Thanks @ddobrin
- fixes #185 Validation issue in oneOf when elements have optional fields. Thanks @ddobrin

## 1.0.19 - 2019-08-13

### Added

### Changed

- fixes #182 Jackson-databind vulnerability version update
- fixes #180 Stack overflow when using recursive references, $ref. Thanks @davidvisiedo
- fixes #96 stackOverflowError loading schema file. Thanks @davidvisiedo
- fixes #44 Validator hang on validation. Thanks @davidvisiedo
- fixes #28 Validator hangs on large json data files. Thanks @davidvisiedo
- fixes #13 Cannot get the validation result with self-reference schema. Thanks @davidvisiedo
- fixes #177 OneOf Validator Incorrectly Failing. Thanks @jawaff

## 1.0.18 - 2019-07-29

### Added

### Changed

- fixes #173 AnyOfValidator ignores all previous validations errors if any of the type does not match. Thanks @grssam

## 1.0.17 - 2019-07-20

### Added

### Changed

- fixes #174 Insights into performance gains of tuning min/max validators. Thanks @kosty
- fixes #171 Support minimum/maximum on quoted numerals. Thanks @kosty

## 1.0.16 - 2019-06-24

### Added

### Changed

- fixes #166 Allow using URN and not just URLs. Thanks @jawaff

## 1.0.15 - 2019-06-14

### Added

### Changed

- fixes #160 when schema type is integer but max/min value is a float point number. Thanks @BalloonWen

## 1.0.14 - 2019-06-06

### Added

### Changed

- fixes #163 update typeLoose to false as before merging the PR 141
- fixes #162 bump up java version to 1.8
- fixes #141 Improved Ref Validator. Thanks @jawaff

## 1.0.13 - 2019-06-05

### Added

### Changed

- fixes #158 date-time format should consider colon in timezone optional. Thanks @chuwy

## 1.0.12 - 2019-05-30

### Added

### Changed

- fixes #155 Fix date-time validation. Thanks @jiachen1120

## 1.0.11 - 2019-05-28

### Added

### Changed

- fixes #151 add validation for string type uuid. Thanks @chenyan71

## 1.0.10 - 2019-05-22

### Added

### Changed

- fixes #138 validation of date fields. Thanks @jiachen1120

## 1.0.9 - 2019-05-21

### Added

### Changed

- fixes #147 Fails to validate MIN and MAX when number type is converted to BigInteger. Thanks @jiachen1120

## 1.0.8 - 2019-05-17

### Added

### Changed

- fixes #145 Fix bug parsing array query params when only one item present. Thanks @jiachen1120
- fixes #142 validation for enum object type. Thanks @jiachen1120
- fixes #136 Maps of URLs can have performance impacts. Thanks @rhwood
- fixes #134 $ref external schema references do not use URL mappings. Thanks @rhwood

## 1.0.7 - 2019-04-29

### Added

### Changed

- fixes #140 Convert double to BigDecimal in MultipleOfValidator to make the validation more accurate. Thanks @jiachen1120

## 1.0.6 - 2019-04-10

### Added

### Changed

- fixes #132 minimum/maximum validation of integral numbers prone to overflow. Thanks @kosty
- fixes #123 Add link to Javadocs. Thanks @rhwood

## 1.0.5 - 2019-04-01

### Added

### Changed

- fixes #127 update license copyright and add NOTICE
- fixes #125 feat: Add URL mappings. Thanks @rhwood

## 1.0.4 - 2019-03-14

### Added

### Changed

- fixes #119 Almost JSON-spec compliant validation of numeric values. Thanks @kosty
- fixes #120 Update the version in the README.md file. Thanks @chenyan71

## 1.0.3 - 2019-02-10

### Added

### Changed

- fixes #116 Fail to validate numeric and Integer in TypeValidator. Thanks @jiachen1120

## 1.0.2 - 2019-02-05

### Added

### Changed

- fixes #114 LocalDateTime validation error. Thanks @chenyan71
- fixes #113 Fixed validation for path parameters and query parameters. Thanks @jiachen1120

## 1.0.1 - 2019-01-10

### Added

### Changed
- fixes #112 AnyOfValidator: only return expectedTypeList if not empty. Thanks @c14s
- fixes #111 Validation failure for optional field in a schema - in the PropertiesValidator. Thanks @ddobrin

## 0.1.26 - 2018-12-24

### Added

### Changed
- fixes #110 Validation Error when using OneOf in OpenAPI specs. Thanks @ddobrin

## 0.1.25 - 2018-12-12

### Added

### Changed
- fixes #108 v0.1.24 error on array union type. Thanks @nitin456
- fixes #107 Fix for perfomance issue Thanks @nitin456
- fixes #106 Fix for enable loose type validator for REST Thanks @BalloonWen

## 0.1.24 - 2018-11-21

### Added

### Changed
- fixes #105 temporary fix to performance issue. Thanks @nitin456

## 0.1.23 - 2018-10-02

### Added

### Changed
- fixes #103 Boolean type validation for the string type is incorrect

## 0.1.22 - 2018-09-11

### Added

### Changed
- fixes #101 enhance TypeValidator trying to convert type from TEXT

## 0.1.21 - 2018-08-14

### Added

### Changed
- fixes #94 Fix min/max error message of integer fields displayed as doubles. Thanks @NicholasAzar
- fixes #93 Adding support for nullable fields. Thanks @NicholasAzar

## 0.1.20 - 2018-07-30

### Added

### Changed
- fixes #85 Update version in maven dependnecy sample. Thanks @banterCZ
- fixes #89 Added example for custom keywords in tests. Thanks @Klas Kalaß
- fixes #90 Remove unused dependency to slf4j-ext due to security issue. Thanks @Thorbias
- fixes #91 update one test case to ensure compatibility of Java 6
- fixes #92 rollback type validator for null value as it is against spec.

## 0.1.19 - 2018-04-07

### Added

### Changed
- fixes #84 remove Java 8 optional to ensure that this library can be Java 6 compatible. Thanks @johnygeorge
- fixes #81 java.lang.NoClassDefFoundError: Failed resolution of: Ljava/util/Optional. Thanks @johnygeorge
- fixes #83 upgrade to undertow 1.4.23.Final in sync with other repo

## 0.1.18 - 2018-04-04

### Added

### Changed
- Fixes #80 upgrade to jackson 2.9.5 and undertow 1.4.20.Final
- Fixes #77 One of was broken - it did not fail when there were no valid schemas. Thanks @kkalass
- Fixes #76 Make remaining JsonSchema constructors public. Thanks @kkalass

## 0.1.17 - 2018-03-09

### Added

### Changed
- Fixes #72 build JAR with OSGi support. Thanks @lichtin
- Fixes #71 Github Quickstart section out-of-date. Thanks @lichtin

## 0.1.16 - 2018-03-03

### Added

### Changed
- Fixes #62 Correct behavior when both allOf and type are present. Thanks @ehrmann
- Fixes #70 Minor optimizations. Thanks @ehrmann

## 0.1.15 - 2018-02-16

### Added

### Changed
- Fixes #65 enhance day validation regex for date format. Thanks @chenyan71


## 0.1.14 - 2018-02-14

### Added

### Changed
- Fixes #64 Add simple tests for ValidatorTypeCode. Thanks @ehrmann
- Fixes #61 Restore validator type code from value. Thanks @ehrmann

## 0.1.13 - 2017-12-10

### Added

### Changed
- Fixes #53 Optimization for OneOf. Thanks @kkalass
- Fixes #52 References that cannot be resolved should be treated as an error. Thanks @kkalass
- Fixes #51 Resolve sub schema node only if really needed. Thanks @kkalass

## 0.1.12 - 2017-11-23

### Added

### Changed
- Fixes #50 Support custom meta schemas with custom keywords and formats. Thanks @kkalass
- Fixes #49 Use LinkedHashSets for ValidationMessages. Thanks @ehrmann
- Fixes #48 Remove unnecessary todo. Thanks @ehrmann
- Fixes #47 Change access modifiers in ValidationMessage. Thanks @ehrmann
- Fixes #45 Added test case for loading schemas from classpath. Thanks @kenwa


## 0.1.11 - 2017-10-18
### Added
- Fixes #43 Load reference schemas from classpath is supported. Thanks @kenwa

### Changed

## 0.1.10 - 2017-07-22
### Added

### Changed
- Release the library in Java 6 as there are still developer using it. Thanks @basinilya

## 0.1.9 - 2017-07-03
### Added

### Changed
- Fixes #37 adding relative $ref url. Thanks @eskabetxe

## 0.1.8 - 2017-06-17
### Added

### Changed
- Recursive load fix #36 Thanks @thekensta

## 0.1.7 - 2017-04-26
### Added

### Changed
- Fixes #25 Enable Undertow server to test remote schemas
- Add test with id schema as url Thanks @eskabetxe
- If schema not valid to oneOf, added all errors. Thanks @eskabetxe

## 0.1.6 - 2017-04-03
### Added

### Changed
- Fixes #20 added default messages to empty messages on ValidatorTypeCode. Thanks @eskabetxe
- Fixes #22 only check subschema if distinct from schema, and minor changes. Thanks @eskabetxe
- Fixes #24 update dependencies versions. Thanks @eskabetxe

## 0.1.5 - 2017-03-25
### Added

### Changed
- Fixes #19 make undertow test scope

## 0.1.4 - 2017-02-06
### Added

### Changed
- Fixes #6 Match subsequence instead of entire input sequence. Thanks @mspiegel

## 0.1.3 - 2016-11-03
### Added

### Changed
- Sycn with official test suites and documented failed test cases.
- Fixes #4 MinLength and MaxLength validator for unicode string. Thanks for @dola to point me to the right direction.

## 0.1.2 - 2016-10-20
### Added

### Changed
- Broken escaping in pattern for uris [#1](https://github.com/networknt/json-schema-validator/issues/1)


## 0.1.1 - 2016-08-16
### Added
- First version
