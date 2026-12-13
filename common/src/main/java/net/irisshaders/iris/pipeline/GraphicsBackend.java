package net.irisshaders.iris.pipeline;

import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.api.GpuDeviceBackend;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import net.irisshaders.iris.mixin.FrontendDeviceAccessor;

import java.util.Locale;

public enum GraphicsBackend {
	OPENGL,
	VULKAN;

	private static volatile GraphicsBackend active;

	public static void initialize(GpuDevice device) {
		active = detect(device);
	}

	/**
	 * Prefer the actual RenderPearl backend object. It reflects the renderer Minecraft
	 * really created, so it does not depend on a driver-reported name string that may
	 * change between 26.1 and later versions.
	 */
	private static GraphicsBackend detect(GpuDevice device) {
		try {
			GpuDeviceBackend backend = ((FrontendDeviceAccessor) device).iris$getBackend();
			if (backend instanceof VulkanDevice) {
				return VULKAN;
			}
			if (backend instanceof GlDevice) {
				return OPENGL;
			}
		} catch (Throwable ignored) {
			// Not a FrontendGpuDevice (e.g. a stub) - fall back to name detection.
		}

		return fromName(device.getDeviceInfo().backendName());
	}

	/**
	 * Resolves a backend from the device-reported name. Minecraft 26.1 and later may
	 * report a versioned name such as "OpenGL 4.6" or "Vulkan 1.3", so match on the
	 * API name rather than requiring an exact string.
	 */
	public static GraphicsBackend fromName(String name) {
		if (name == null) {
			throw new IllegalArgumentException("Iris graphics backend name is null");
		}

		String normalized = name.toLowerCase(Locale.ROOT);
		if (normalized.contains("vulkan")) {
			return VULKAN;
		}

		if (normalized.contains("opengl") || normalized.contains("gles")) {
			return OPENGL;
		}

		throw new IllegalArgumentException("unsupported Iris graphics backend: " + name);
	}

	public static GraphicsBackend getActive() {
		return active;
	}

	public static boolean isInitialized() {
		return active != null;
	}

	public static boolean isOpenGL() {
		return active == OPENGL;
	}

	public static boolean isVulkan() {
		return active == VULKAN;
	}

}
