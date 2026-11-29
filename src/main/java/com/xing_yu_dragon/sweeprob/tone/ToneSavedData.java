package com.xing_yu_dragon.sweeprob.tone;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Objects;

/** 世界存档：记录当前语气风格。 */
public final class ToneSavedData extends SavedData {

    private static final String DATA_NAME = "sweep_rob_tone";
    private static final String TAG_TONE = "tone";

    private Tone tone = Tone.DEFAULT;

    public static ToneSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(ToneSavedData::new, ToneSavedData::load, null), DATA_NAME);
    }

    private static ToneSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        ToneSavedData data = new ToneSavedData();
        Tone tone = Tone.byName(tag.getString(TAG_TONE));
        data.tone = tone == null ? Tone.DEFAULT : tone;
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putString(TAG_TONE, tone.id());
        return tag;
    }

    public Tone tone() {
        return tone;
    }

    public void setTone(Tone tone) {
        this.tone = Objects.requireNonNullElse(tone, Tone.DEFAULT);
        setDirty();
    }
}
