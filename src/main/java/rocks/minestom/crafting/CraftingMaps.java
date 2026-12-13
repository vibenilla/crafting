package rocks.minestom.crafting;

import net.kyori.adventure.key.Key;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public interface CraftingMaps {
    @Nullable MapData get(int id);

    int create(MapData data);

    record MapData(Key dimension, int centerX, int centerZ, int scale, boolean trackingPosition, boolean unlimitedTracking) {
        public MapData {
            if (scale < 0 || scale > 4) {
                throw new IllegalArgumentException("Invalid map scale");
            }
        }

        public MapData scaled() {
            var newScale = Math.min(this.scale + 1, 4);
            var size = 128 << newScale;
            var x = Math.floorDiv(this.centerX + 64, size) * size + size / 2 - 64;
            var z = Math.floorDiv(this.centerZ + 64, size) * size + size / 2 - 64;
            return new MapData(this.dimension, x, z, newScale, this.trackingPosition, this.unlimitedTracking);
        }
    }

    final class Memory implements CraftingMaps {
        private final Map<Integer, MapData> maps;
        private int nextId;

        public Memory() {
            this.maps = new HashMap<>();
        }

        @Override
        public synchronized @Nullable MapData get(int id) {
            return this.maps.get(id);
        }

        @Override
        public synchronized int create(MapData data) {
            var id = this.nextId++;
            this.maps.put(id, data);
            return id;
        }

        public synchronized void put(int id, MapData data) {
            this.maps.put(id, data);
            this.nextId = Math.max(this.nextId, id + 1);
        }
    }
}
