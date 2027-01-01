# SkyBlock Optimizer 0.2.0-beta.1

The client targets Minecraft 26.2 and Java 25. See [the six commands](README.md) and [build instructions](tools/README.md).

- Filter 326 shards by Fishing, Honey or Hunting. Look up 14 Echoes and see the abilities they may boost.
- Compare an instant purchase with a fusion, including a shopping list and the order to combine ingredients.
- Reprice saved Shard Profits runs using current orders. The read-only importer supports 0.1.7 files.
- Plan nested Forge work and compare Inferno fuel costs over the selected period.
- Explore 360 Bestiary families and 41 trophy routes, and quote full orders on the Bazaar.

## Verify a build

The original beta JAR is 634,129 bytes. Its SHA-256 digest is

```text
71f4969117a2769188007cc4f821e1e1d165727f0b6541272a62cf1c38975307
```

The standalone source checkout reproduced this digest with JDK 25.0.5 on Windows. Other compiler or compression versions may produce different bytes. The build checks run against the finished JAR before it goes into `build/libs/`.
