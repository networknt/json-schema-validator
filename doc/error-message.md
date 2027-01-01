# Custom Error Messages
Schema authors can provide their own custom messages within the schema using a specified keyword.

This is not enabled by default and the `SchemaRegistryConfig` must be configured with the `errorMessageKeyword`.

```java
SchemaRegistryConfig config = SchemaRegistryConfig.builder().errorMessageKeyword("errorMessage").build();
```

## Examples
### Example 1 :
The custom message can be provided outside properties for each type, as shown in the schema below.
```json
{
  "type": "object",
  "properties": {
    "firstName": {
      "type": "string",
      "description": "The person's first name."
    },
    "foo": {
      "type": "array",
      "maxItems": 3
    }
  },
  "errorMessage": {
    "maxItems": "MaxItem must be 3 only",
    "type": "Invalid type"
  }
}
```
### Example 2 :
To keep custom messages distinct for each type, one can even give them in each property.
```json
{
  "type": "object",
  "properties": {
    "dateTime": {
      "type": "string",
      "format": "date",
      "errorMessage": {
        "format": "Keep date format yyyy-mm-dd"
      }
    },
    "uuid": {
      "type": "string",
      "format": "uuid",
      "errorMessage": {
        "format": "Input should be uuid"
      }
    }
  }
}
```
### Example 3 :
For the keywords `required` and `dependencies`, different messages can be specified for different properties.

```json
{
  "type": "object",
  "properties": {
    "foo": {
      "type": "number"
    },
    "bar": {
      "type": "string"
    }
  },
  "required": ["foo", "bar"],
  "errorMessage": {
    "type": "should be an object",
    "required": {
      "foo": "'foo' is required",
      "bar": "'bar' is required"
    }
  }
}
```
### Example 4 :
Custom messages can use numbered arguments such as `{0}` and `{1}`. When using arguments, double each literal single quote as shown below.

```json
{
  "type": "object",
  "properties": {
    "foo": {
      "type": "number"
    },
    "bar": {
      "type": "string"
    }
  },
  "required": ["foo", "bar"],
  "errorMessage": {
    "type": "should be an object",
    "required": {
      "foo": "{0}: ''foo'' is required",
      "bar": "{0}: ''bar'' is required"
    }
  }
}
```

## Formatting and literal text

Schema messages and patterns passed to `Error.builder().message(...)` use the same formatting rules.
Messages containing an opening brace are processed by `java.text.MessageFormat`.
If it rejects the pattern or an argument has an incompatible type, the entire original message is returned.
For example, `Got {0}, use {name}` stays exactly as written, including `{0}`.
A choice pattern with no alternatives, such as `{1,choice,zero}`, also preserves the original message.

The fallback also applies if a custom argument throws `IllegalArgumentException` from its
`toString()` method during formatting. In that case, reading the message returns the original
pattern. Exceptions thrown while retrieving the arguments still propagate to the caller.

Quote literal braces with single quotes. Some malformed patterns are accepted silently by
`MessageFormat`, so the fallback cannot catch them. For example, `Use {{ here` can lose everything
after `Use `. Write `Use '{{' here` to display `Use {{ here`.

## Format
```json
"errorMessage": {
  "[keyword]": "[customMessage]"
}
```
Users can provide custom messages in the configured keyword, typically `errorMessage` or `message` field. 
The `keyword` should be the key and the `customMessage` should be the value.