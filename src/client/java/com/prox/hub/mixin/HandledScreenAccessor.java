package com.prox.hub.mixin; // ganti sesuai package mod kamu

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
    @Accessor("x")
    int prox$getX();

    @Accessor("y")
    int prox$getY();
}