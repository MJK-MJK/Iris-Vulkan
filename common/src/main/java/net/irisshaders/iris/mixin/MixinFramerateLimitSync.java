package net.irisshaders.iris.mixin;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.config.IrisConfig;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional toggle that makes the effective framerate limit follow the value
 * the player chose in Minecraft's video settings, instead of letting vanilla
 * throttling states clamp it (60 FPS in menus, 30/10 FPS when AFK, 10 FPS for
 * an unfocused window).
 * <p>
 * This is gated behind the {@code syncFramerateLimit} Iris config option and is
 * disabled by default. When disabled, vanilla's throttling scheduling is left
 * completely untouched. Enable it only if a third-party global frame cap makes
 * it necessary to force the game's own setting through.
 */
@Mixin(com.mojang.blaze3d.platform.FramerateLimitTracker.class)
public abstract class MixinFramerateLimitSync {
	@Shadow
	@Final
	private Options options;

	private static boolean iris$loggedFramerateSync;

	@Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
	private void iris$syncFramerateLimit(CallbackInfoReturnable<Integer> cir) {
		IrisConfig config = Iris.getIrisConfig();
		if (config == null || !config.shouldSyncFramerateLimit()) {
			return;
		}

		int configured = this.options.framerateLimit().get();

		if (!iris$loggedFramerateSync) {
			iris$loggedFramerateSync = true;
			Iris.logger.info("[Iris] Framerate limit sync enabled: following Minecraft setting = " + configured
				+ " (unlimited = " + Options.UNLIMITED_FRAMERATE_CUTOFF + ")");
		}

		cir.setReturnValue(configured);
	}
}
