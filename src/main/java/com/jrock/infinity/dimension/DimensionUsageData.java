package com.jrock.infinity.dimension;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.Map;

/** Persists player block-break counts used to retire lightly explored procedural dimensions. */
public final class DimensionUsageData extends SavedData {

    private final Map<String, Integer> blockBreaks;

    public DimensionUsageData() {
        this(new HashMap<>());
    }

    private DimensionUsageData(Map<String, Integer> blockBreaks) {
        this.blockBreaks = new HashMap<>(blockBreaks);
    }

    public static final Codec<DimensionUsageData> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT)
            .xmap(DimensionUsageData::new, data -> Map.copyOf(data.blockBreaks));

    public static final SavedDataType<DimensionUsageData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("endless_portals", "dimension_usage"),
            DimensionUsageData::new,
            CODEC,
            DataFixTypes.LEVEL
    );

    public boolean contains(String dimensionId) {
        return blockBreaks.containsKey(dimensionId);
    }

    public int getBlockBreaks(String dimensionId) {
        return blockBreaks.getOrDefault(dimensionId, 0);
    }

    public void initialize(String dimensionId, int initialCount) {
        if (!blockBreaks.containsKey(dimensionId)) {
            blockBreaks.put(dimensionId, initialCount);
            setDirty();
        }
    }

    public void recordBlockBreak(String dimensionId) {
        blockBreaks.compute(dimensionId, (id, count) ->
                count == null ? 1 : count == Integer.MAX_VALUE ? Integer.MAX_VALUE : count + 1);
        setDirty();
    }

    /** Marks a dimension permanent: a block was placed, a player died there, items were left behind. */
    public void protect(String dimensionId) {
        if (blockBreaks.getOrDefault(dimensionId, 0) < PROTECTED) {
            blockBreaks.put(dimensionId, PROTECTED);
            setDirty();
        }
    }

    public static final int PROTECTED = 1_000_000;

    public void remove(String dimensionId) {
        if (blockBreaks.remove(dimensionId) != null) setDirty();
    }
}
