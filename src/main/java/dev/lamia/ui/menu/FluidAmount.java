package dev.lamia.ui.menu;

import dev.golem.core.Ids;
import dev.lamia.ui.sync.ValueCodec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** A fluid and an amount in millibuckets, the value a fluid gauge shows. Travels by registry name. */
public record FluidAmount(Fluid fluid, long mb) {

    public static final FluidAmount EMPTY = new FluidAmount(Fluids.EMPTY, 0);

    public static final ValueCodec<FluidAmount> CODEC = ValueCodec.of(
            (out, value) -> {
                out.writeUTF(BuiltInRegistries.FLUID.getKey(value.fluid()).toString());
                out.writeLong(value.mb());
            },
            in -> {
                String id = in.readUTF();
                Fluid fluid = BuiltInRegistries.FLUID.getOptional(Ids.parse(id))
                        .orElseThrow(() -> new IllegalArgumentException("unknown fluid " + id));
                return new FluidAmount(fluid, in.readLong());
            });

    public boolean isEmpty() {
        return mb <= 0 || fluid == Fluids.EMPTY;
    }
}
