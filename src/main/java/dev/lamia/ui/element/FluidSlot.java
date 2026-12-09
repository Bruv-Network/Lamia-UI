package dev.lamia.ui.element;

import dev.lamia.ui.menu.FluidSlots;
import dev.lamia.ui.sync.ValueCodec;

/** A tank the player clicks with a bucket or any fluid container to fill or empty it: a {@link FluidGauge} in a slot. */
public class FluidSlot extends FluidGauge {

    public FluidSlot(FluidSlots.Binding binding) {
        super(binding.capacity());
        addClass("fluid-slot");
        bindAmount(binding.contents().observable());
        onClick(() -> binding.click().send(ValueCodec.Unit.UNIT));
    }
}
