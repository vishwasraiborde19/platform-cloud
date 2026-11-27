# platform-compaction

Library that compacts JSON: minify, optionally drop `null` / empty values, optionally sort keys.
Jackson is the only dependency. Stateless and thread-safe.

```java
var compactor = new JsonCompactor();
CompactionResult r = compactor.compact(json, new CompactionOptions(true, true, false));
r.json();        // compacted JSON
r.savedBytes();  // size reduction
```

Invalid input throws `InvalidPayloadException`. Array elements are never removed (positions matter); they become
`null` if they compact away.

Services that need it over HTTP (non-JVM callers) can use `platform-compaction-service`, which is a thin REST wrapper
around this library.
