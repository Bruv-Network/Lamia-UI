package dev.lamia.ui.sync;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * How a synced value or action argument travels as bytes. Enums go by name, never by ordinal, so a reordered enum
 * cannot change what a stale peer reads.
 */
public interface ValueCodec<T> {

    void write(DataOutput out, T value) throws IOException;

    T read(DataInput in) throws IOException;

    ValueCodec<Integer> INT = of(DataOutput::writeInt, DataInput::readInt);
    ValueCodec<Long> LONG = of(DataOutput::writeLong, DataInput::readLong);
    ValueCodec<Float> FLOAT = of(DataOutput::writeFloat, DataInput::readFloat);
    ValueCodec<Double> DOUBLE = of(DataOutput::writeDouble, DataInput::readDouble);
    ValueCodec<Boolean> BOOL = of(DataOutput::writeBoolean, DataInput::readBoolean);
    ValueCodec<String> STRING = of(DataOutput::writeUTF, DataInput::readUTF);
    /** For actions that carry nothing. */
    ValueCodec<Unit> NONE = of((out, value) -> {}, in -> Unit.UNIT);

    enum Unit { UNIT }

    interface Writer<T> {
        void write(DataOutput out, T value) throws IOException;
    }

    interface Reader<T> {
        T read(DataInput in) throws IOException;
    }

    static <T> ValueCodec<T> of(Writer<T> writer, Reader<T> reader) {
        return new ValueCodec<>() {
            @Override
            public void write(DataOutput out, T value) throws IOException {
                writer.write(out, value);
            }

            @Override
            public T read(DataInput in) throws IOException {
                return reader.read(in);
            }
        };
    }

    static <E extends Enum<E>> ValueCodec<E> enumOf(Class<E> type) {
        return of((out, value) -> out.writeUTF(value.name()), in -> Enum.valueOf(type, in.readUTF()));
    }

    default byte[] encode(T value) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            write(out, value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** Throws {@link IOException} on truncated data and {@link IllegalArgumentException} on unknown values. */
    default T decode(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        T value = read(in);
        if (in.available() > 0) throw new IOException(in.available() + " bytes left over");
        return value;
    }
}
