# DataStore schemas

`datastore.json` maps each DataStore file name to its JSON Schema. Each entry is a
standalone schema; extract the entry before resolving its local references.

From the repository root:

```sh
./gradlew :features:safari:checkDataStoreSchemas
./gradlew :features:safari:updateDataStoreSchemas
```

The check is also part of the module's `check` task. Generation scans DataStore
spec objects on the Android host test classpath and writes
`build/generated/datastore-schema/datastore.json` under this module. The update
task copies that output into this directory. Review the diff before committing.

Schemas describe the serializers' descriptors and the nullable root written by
the store. A custom serializer whose descriptor differs from its JSON output
needs explicit support in `SchemaFactory`. Unsupported descriptor kinds fail
generation rather than silently producing a schema.
