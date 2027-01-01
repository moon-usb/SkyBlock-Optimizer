# Follow a shard price through the code

Take one [Abyssal Lanternfish](images/shards.png). The game offers it for 129.26k. SkyOpt proposes five Verdant and five Piranha shards for 109.41k. Where did those numbers come from?

## 1. Find the target

[PublicClient.register](../src/main/java/dev/skyblockoptimizer/PublicClient.java) gives `/skyopt shards` a destination. The next client tick opens [PublicScreen](../src/main/java/dev/skyblockoptimizer/PublicScreen.java). Search by name, ability or code. [ShardFocus](../src/main/java/dev/skyblockoptimizer/ShardFocus.java) groups the catalogue by activity. For example, **Honey → Hives** narrows it to two shards.

An Echo has an explicit list of targets. A similar name alone is weak evidence. Two interactions worth checking in the menu are Trophy Hunter and Cold Resistance. The beta flags both as uncertain. It does not read your active ranks.

## 2. Price the same amount both ways

[PublicTasks.compare](../src/main/java/dev/skyblockoptimizer/PublicTasks.java) starts a background comparison against one market snapshot. Changing the selected shard cancels the previous comparison. A new snapshot gets a new planner.

[ShardPlanner.quote](../src/main/java/dev/skyblockoptimizer/ShardPlanner.java) looks up the shard's product ID. If the cheapest offer has three units and you need five, the next two may cost more. Missing prices cannot produce a free route.

The planner estimates which recipes are promising, then evaluates actual batches. The `plan` and `extend` methods keep the direct purchase, fusion plan and recommended result together. Ingredients are counted across the route so the same low-priced units cannot be used twice.

## 3. Show the next step

[PublicTools.compare](../src/main/java/dev/skyblockoptimizer/PublicTools.java) writes the shopping list and the fusion order. In this screenshot the rounded saving is **129.26k − 109.41k = 19.85k**. With different stock, the direct purchase can win. If neither route has enough quoted stock, the screen asks for a smaller amount or fresh prices.

[PublicChecks.orders](../src/test/java/dev/skyblockoptimizer/PublicChecks.java) runs this path on five example markets. The checks look for valid fusion routes and reject stale quotes. The example prices in the screenshot are independent of those fixtures.

[Back to the overview](../README.md)
