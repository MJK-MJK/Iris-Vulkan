package net.irisshaders.iris.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the effective framerate limit in sync with the value the player chose
 * in Minecraft's video settings, instead of letting automatic throttling
 * states clamp it.
 * <p>
 * Vanilla {@link FramerateLimitTracker} reports 60 FPS in menus, 30/10 FPS
 * when AFK and 10 FPS for an unfocused window. With Iris active these states
 * can keep the game stuck at 60 FPS even when the framerate slider is set to
 * unlimited. Returning the configured value directly makes the limit follow
 * the MC setting on both the OpenGL and Vulkan backends.
 */
@Mixin(FramerateLimitTracker.class)
public abstract class MixinFramerateLimitSync {
	@Shadow
	private int framerateLimit;

	@Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
	private void iris$syncFramerateLimit(CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(this.framerateLimit);
	}
}
