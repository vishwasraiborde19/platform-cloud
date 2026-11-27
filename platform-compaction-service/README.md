# platform-compaction-service

Stateless service that compacts JSON payloads. Port `9400`.

## API

`POST /api/v1/compact` - body is any JSON document; response is the compacted JSON.

| Query param   | Default | Effect |
|---------------|---------|--------|
| `removeNulls` | false   | drop object members that are `null` |
| `removeEmpty` | false   | drop `""`, `[]`, `{}` members (recursively) |
| `sortKeys`    | false   | alphabetical key order |

Array elements are never removed (positions matter); they become `null` if they compact away.
Response headers `X-Original-Bytes`, `X-Compacted-Bytes`, `X-Saved-Bytes` report the size change.
Invalid JSON returns `400` (problem+json).

```
curl -X POST "localhost:9400/api/v1/compact?removeNulls=true" -H "Content-Type: application/json" -d '{ "a": 1, "b": null }'
# {"a":1}
```
