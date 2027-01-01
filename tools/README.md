# Building the client

Use a Java 25 JDK and Python 3.10 or newer. The scripts use Python's standard library. Run commands from the project root. On Windows you can substitute `py -3` for `python`.

```sh
python tools/build.py
```

The first run downloads the pinned Minecraft 26.2 client, its libraries, Fabric Loader, Fabric API and Mixin into `build/deps/26.2`. Their hashes come from [target.json](target.json) and the pinned Minecraft version manifest. No Minecraft classes are included in the output.

Each build compiles into an empty directory, packages the mod, compiles the checks against that JAR, and runs them with assertions enabled. A passing build writes the JAR and SHA-256 digest to `build/libs/`. Copy the JAR into your Fabric instance only if you want to install it.

## Run the checks again

```sh
python tools/build.py --offline
```

Use `--cache PATH` to point at an existing dependency directory. The offline option rejects missing or mismatched dependencies. The five generated Bazaar examples use made-up prices so checks can run without a player profile, an API key or a server connection. To exercise the same checks against recorded public Bazaar data, supply five local JSON responses.

```sh
python tools/build.py --offline --markets one.json two.json three.json four.json five.json
```

A snapshot needs enough orders to exercise the Forge, fusion and fuel planners. [PublicChecks.java](../src/test/java/dev/skyblockoptimizer/PublicChecks.java) describes the coverage. The separate live market probe never runs during a standard build.
