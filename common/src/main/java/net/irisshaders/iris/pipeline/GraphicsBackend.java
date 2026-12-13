package net.irisshaders.iris.pipeline;

import com.mojang.renderpearl.api.device.GpuDevice;

import java.util.Locale;

public enum GraphicsBackend {
	OPENGL,
	VULKAN;

	private static volatile GraphicsBackend active;

	public static void initialize(GpuDevice device) {
		active = fromName(device.getDeviceInfo().backendName());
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
