package net.irisshaders.iris.mixin;

import net.irisshaders.iris.Iris;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Integrates an "unlimited framerate" mode with Minecraft's vanilla framerate
 * throttling schedule, without requiring any config toggle.
 *
 * <p>Vanilla {@code FramerateLimitTracker} clamps the effective limit in
 * several throttling states (60 FPS in menus, 30 FPS on long AFK, 10 FPS on
 * short AFK or an iconified window). This mixin keeps that vanilla scheduling
 * intact whenever the player has chosen a specific framerate cap, but bypasses
 * all throttling when the player has explicitly selected "Unlimited" in
 * Minecraft's video settings — so "unlimited" really means unlimited in every
 * state.</p>
 *
 * <p>Applies to both the OpenGL and Vulkan backends.</p>
 */
@Mixin(com.mojang.blaze3d.platform.FramerateLimitTracker.class)
public abstract class MixinFramerateLimitSync {
	@Shadow
	@Final
	private Options options;

	private static boolean iris$loggedFramerateIntegration;

	@Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
	private void iris$integrateFramerateLimit(CallbackInfoReturnable<Integer> cir) {
		int configured = this.options.framerateLimit().get();

		// Only lift the cap when the player explicitly asked for unlimited
		// framerate. Otherwise let vanilla throttling (menus, AFK, unfocused
		// window) run exactly as it normally would.
		if (configured < Options.UNLIMITED_FRAMERATE_CUTOFF) {
			return;
		}

		if (!iris$loggedFramerateIntegration) {
			iris$loggedFramerateIntegration = true;
			Iris.logger.info("[Iris] Unlimited framerate mode active: bypassing vanilla throttling (cap = "
				+ configured + ")");
		}

		cir.setReturnValue(configured);
	}
}
