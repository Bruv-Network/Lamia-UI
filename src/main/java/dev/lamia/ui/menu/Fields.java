package dev.lamia.ui.menu;

import com.mojang.serialization.Codec;
import dev.golem.core.data.FieldValue;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.sync.ValueCodec;
import java.io.IOException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

/** Golem Core's block entity and entity fields as values elements and menus understand. */
public final class Fields {

    private Fields() {}

    /**
     * The field as an observable: on the client it follows the values the server syncs, listening to the field only
     * while something is bound to it.
     */
    public static <T> Observable<T> observe(FieldValue<T> field) {
        return new Observable<>(field.get()) {
            private Runnable stop;

            @Override
            protected void beforeSubscribe() {
                if (stop == null) {
                    set(field.get());
                    stop = field.listen(this::set);
                }
            }

            @Override
            protected void afterUnsubscribe() {
                if (subscriberCount() == 0 && stop != null) {
                    stop.run();
                    stop = null;
                }
            }

            @Override
            public T get() {
                return stop == null ? field.get() : super.get();
            }
        };
    }

    /** A menu value codec for a Mojang codec, through NBT without registries: numbers, text, records of them. */
    public static <T> ValueCodec<T> codec(Codec<T> codec) {
        return ValueCodec.of((out, value) -> {
            CompoundTag wrapper = new CompoundTag();
            wrapper.put("v", codec.encodeStart(NbtOps.INSTANCE, value).result()
                    .orElseThrow(() -> new IllegalArgumentException("cannot encode " + value)));
            NbtIo.write(wrapper, out);
        }, in -> {
            Tag tag = NbtIo.read(in).get("v");
            return codec.parse(NbtOps.INSTANCE, tag).result().orElseThrow(() -> new IOException("cannot decode " + tag));
        });
    }
}
