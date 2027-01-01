![SkyBlock Optimizer. Six in-game tools for Fabric 26.2.](docs/images/skyopt.svg)

<p align="center"><strong>0.2.0-beta.1</strong> &nbsp; · &nbsp; Minecraft 26.2 &nbsp; · &nbsp; Java 25 &nbsp; · &nbsp; Client-side Fabric mod</p>

<p align="center"><a href="docs/SHARD-GUIDE.md"><b>Follow a price through the code</b></a> &nbsp; · &nbsp; <a href="src/main/java/dev/skyblockoptimizer">Browse Java</a> &nbsp; · &nbsp; <a href="tools/README.md">Build it</a> &nbsp; · &nbsp; <a href="CREDITS.md">Credits</a></p>

## Should I buy this shard or fuse it?

In the example below, an Abyssal Lanternfish costs **129.26k** on the Bazaar. Five Verdant and five Piranha shards cost **109.41k** together. Fusing saves about **19.85k coins** at those prices. Select a shard and SkyOpt lists the ingredients and the order to fuse them in.

<p align="center"><a href="docs/images/shards.png"><img src="docs/images/shards.png" width="760" alt="Abyssal Lanternfish comparison with both prices, the shopping list and the fusion steps"></a></p>

The prices above are from a recorded session. SkyOpt checks the available quantity at each price level when you ask for a quote. You decide what to buy and handle each trade in game.

## Start in game

Install Fabric Loader 0.20.1 or later, Fabric API for Minecraft 26.2 and **one** SkyBlock Optimizer JAR. Use Java 25. To make the JAR from this checkout, [follow the build guide](tools/README.md). Open **`/skyopt`** in SkyBlock and start typing, or jump straight to a tool.

| What you want to know | Command | Where to read the code |
| --- | --- | --- |
| Which shards help my grind? | `/skyopt shards` | [Activity filters](src/main/java/dev/skyblockoptimizer/ShardFocus.java) · [Fusion planner](src/main/java/dev/skyblockoptimizer/ShardPlanner.java) |
| Can I finish the materials and the Forge job in time? | `/skyopt forge` | [Nested recipes](src/main/java/dev/skyblockoptimizer/ForgeBoard.java) |
| What does a fuel refill cost? | `/skyopt inferno` | [Minion output](src/main/java/dev/skyblockoptimizer/Core.java) · [Shopping list](src/main/java/dev/skyblockoptimizer/Procurement.java) |
| Which mob should I hunt next? | `/skyopt bestiary` | [Menu readings](src/main/java/dev/skyblockoptimizer/BestiaryMenus.java) · [Estimates](src/main/java/dev/skyblockoptimizer/FieldNotes.java) |
| Where can I catch two missing trophies? | `/skyopt trophies` | [Fish and frog spots](src/main/java/dev/skyblockoptimizer/TrophySpot.java) · [Map](src/main/java/dev/skyblockoptimizer/TrophyMap.java) |
| What will the entire order cost? | `/skyopt bazaar` | [Order books](src/main/java/dev/skyblockoptimizer/BazaarClient.java) |

### See what an Echo boosts, or reprice a saved run

| Echoes | Saved runs |
| --- | --- |
| [![Goldolot shows the two active ranks it can boost](docs/images/echoes.png)](docs/images/echoes.png) | [![Example Hawk and Solar rates shown side by side in the saved run list](docs/images/runs.png)](docs/images/runs.png) |
| Open **Shards → Echoes** to check the linked abilities. An inactive target gains nothing. | **Shards → Runs** reads compatible local files from **FrostingShadow's Shard Profits**. The two runs shown are examples. |

## Get into the source

Prefer a visual tour? Run `python tools/preview.py` and open `build/SkyBlock-Optimizer.html`. The offline page includes all 36 Java files, searchable filenames, clickable line numbers and a step-by-step path through a shard comparison.

1. Start at [PublicClient.java](src/main/java/dev/skyblockoptimizer/PublicClient.java). It registers the six commands and waits for chat to close.
2. Follow a selection through [PublicScreen.java](src/main/java/dev/skyblockoptimizer/PublicScreen.java) and [PublicTasks.java](src/main/java/dev/skyblockoptimizer/PublicTasks.java). The worker handles price comparisons while the screen stays responsive.
3. See how [PublicTools.java](src/main/java/dev/skyblockoptimizer/PublicTools.java) turns planner results into readable instructions. [PublicChecks.java](src/test/java/dev/skyblockoptimizer/PublicChecks.java) exercises the packaged client with sample order books.

```sh
python tools/build.py
```

This builds the standalone beta from source and runs the checks. The result lands in `build/libs/`. [Build options and offline mode](tools/README.md) · [Version and checksum](CHANGELOG.md)

## What stays on your device

The client reads [public Bazaar prices](https://api.hypixel.net/v2/skyblock/bazaar) without an API key. It reads recent Bestiary pages and can open two local Shard Profits files in read-only mode. It sends no player profile, inventory, or saved runs with that request. Rank costs start from zero. Bestiary times are estimates, and unseen families start at zero kills.

SkyBlock Optimizer is an independent community project, unaffiliated with Hypixel, Mojang or Microsoft. Please read the [creator credits and data licenses](CREDITS.md) before reusing material.
