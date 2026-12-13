# crafting
Crafting for Minestom

## Installation

<details>
<summary>Gradle (Kotlin)</summary>
<br>

```kts [Gradle (Kotlin)]
repositories {
    maven("https://maven.skylite.gg/releases")
}

dependencies {
    implementation("rocks.minestom:crafting:2026.12.13a-26.4")
}
```

</details>

<details>
<summary>Gradle (Groovy)</summary>
<br>

```groovy [Gradle (Groovy)]
repositories {
    maven {
        url 'https://maven.skylite.gg/releases'
    }
}

dependencies {
    implementation 'rocks.minestom:crafting:2026.12.13a-26.4'
}
```

</details>

<details>
<summary>Maven</summary>
<br>

```xml [Maven]
<repositories>
    <repository>
        <id>skylite</id>
        <url>https://maven.skylite.gg/releases</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>rocks.minestom</groupId>
        <artifactId>crafting</artifactId>
        <version>2026.12.13a-26.4</version>
    </dependency>
</dependencies>
```

</details>

## Setup

After `MinecraftServer.init()`, point the manager at the extracted `data/minecraft` directory from the matching Minecraft version. Include `recipe` and `tags/item`. Include `advancement/recipes` for automatic recipe-book discovery.

```java
var maps = new CraftingMaps.Memory();
var crafting = new CraftingManager(Path.of("data", "minecraft"), maps);
var events = MinecraftServer.getGlobalEventHandler();
events.addListener(new CraftingPlayerSpawnListener(crafting));
events.addListener(new CraftingPlayerDisconnectListener(crafting));
events.addListener(new CraftingTableListener(crafting));
events.addListener(new CraftingGridListener(crafting));
events.addListener(new CraftingShiftClickListener(crafting));
events.addListener(new CraftingCloseListener(crafting));
```

Register the listeners before players join. The manager attaches recipe placement, death, and tick handlers to registered players. `PlayerCraftEvent` provides the recipe ID and the original grid for each completed batch.

### Recipe book

Use `crafting.getBook().unlock(player, ids)` or `revoke(player, ids)` with a `Set<Key>` of recipe IDs. `setLimitedCrafting(player -> true)` on the book requires unlocks for ordinary recipes. If the predicate depends on changing server rules, call `crafting.refresh(player)` after a rule change. Persist the player's `vibenilla:crafting_recipes` and `vibenilla:crafting_advancements` tags to retain progress between sessions.

### Maps and drops

Map extension needs saved data for the input map. Populate `maps.put(id, data)` for existing maps or implement `CraftingMaps` with the server's persistent map store. `create` must reserve a fresh ID and save the new map. The in-memory implementation lasts for the lifetime of the manager.

Crafting drops spawn item entities by default. If your server already spawns drops through `ItemDropEvent`, use `crafting.setDropHandler(Player::dropItem)` instead. A custom handler should return `true` only after accepting the whole stack. Returning `false` rejects a result throw or queues unavoidable overflow for later insertion.
