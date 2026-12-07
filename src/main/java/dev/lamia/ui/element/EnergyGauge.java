package dev.lamia.ui.element;

import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.Tooltips;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/**
 * A vertical bar of stored energy against a capacity, with the {@code energy} class for its theme and a tooltip of
 * the amount in {@code unit} (FE by default).
 */
public class EnergyGauge extends ProgressBar {

    private final Observable<Long> stored = Observable.of(0L);
    private long capacity;
    private String unit = "FE";

    public EnergyGauge(long capacity) {
        this.capacity = capacity;
        addClass("energy", "vertical");
        bind(stored, v -> fraction(this.capacity <= 0 ? 0F : v / (float) this.capacity));
        Tooltips.set(this, () -> {
            NumberFormat format = NumberFormat.getIntegerInstance(Locale.ROOT);
            return List.of(Component.literal(format.format(stored.get()) + " / " + format.format(this.capacity) + " " + unit));
        });
    }

    public Observable<Long> stored() {
        return stored;
    }

    public EnergyGauge bindStored(Observable<Long> value) {
        bind(value, stored::set);
        return this;
    }

    public EnergyGauge capacity(long capacity) {
        this.capacity = capacity;
        fraction(capacity <= 0 ? 0F : stored.get() / (float) capacity);
        return this;
    }

    public EnergyGauge unit(String unit) {
        this.unit = unit;
        return this;
    }
}
