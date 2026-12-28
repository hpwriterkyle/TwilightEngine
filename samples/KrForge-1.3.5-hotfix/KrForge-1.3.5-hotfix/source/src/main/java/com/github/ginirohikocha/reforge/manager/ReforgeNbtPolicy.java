/*
 * Decompiled with CFR 0.152.
 */
package com.github.ginirohikocha.reforge.manager;

import com.github.ginirohikocha.nbtapi.forge.NBTContainer;
import com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteNBT;
import com.github.ginirohikocha.nbtapi.forge.iface.ReadableNBT;
import java.util.Arrays;
import java.util.List;

final class ReforgeNbtPolicy {
    private static final List<String> GENERATED_NBT_KEYS = Arrays.asList("SX-Item", "display");

    ReforgeNbtPolicy() {
    }

    static void copyNonSxItemNbt(NbtCompound source, NbtCompound result) {
        NbtCompound preservedNbt = source.copy();
        for (String key : GENERATED_NBT_KEYS) {
            preservedNbt.removeKey(key);
        }
        preservedNbt.mergeInto(result);
    }

    static NbtCompound copyOf(ReadableNBT source) {
        return new NbtApiCompound(new NBTContainer(source.toString()));
    }

    static NbtCompound writable(ReadWriteNBT result) {
        return new NbtApiCompound(result);
    }

    static interface NbtCompound {
        public NbtCompound copy();

        public void removeKey(String var1);

        public void mergeInto(NbtCompound var1);
    }

    private static final class NbtApiCompound
    implements NbtCompound {
        private final ReadableNBT nbt;

        private NbtApiCompound(ReadableNBT nbt) {
            this.nbt = nbt;
        }

        @Override
        public NbtCompound copy() {
            return ReforgeNbtPolicy.copyOf(this.nbt);
        }

        @Override
        public void removeKey(String key) {
            ((ReadWriteNBT)this.nbt).removeKey(key);
        }

        @Override
        public void mergeInto(NbtCompound result) {
            NbtApiCompound target = (NbtApiCompound)result;
            ((ReadWriteNBT)target.nbt).mergeCompound(this.nbt);
        }
    }
}

