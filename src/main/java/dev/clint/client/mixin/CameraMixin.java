package dev.clint.client.mixin;

import dev.clint.client.Freecam;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    private void clint$freecam(Level level, Entity entity, boolean detached, boolean mirrored, float partialTick,
                               CallbackInfo ci) {
        if (Freecam.active()) {
            Freecam.move();
            setRotation(Freecam.yaw(), Freecam.pitch());
            setPosition(Freecam.position());
        }
    }
}
