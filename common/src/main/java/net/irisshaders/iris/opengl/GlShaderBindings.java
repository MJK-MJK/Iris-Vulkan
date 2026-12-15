package net.irisshaders.iris.opengl;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import com.mojang.renderpearl.backend.opengl.GlTextureView;
import it.unimi.dsi.fastutil.objects.Object2IntAVLTreeMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.PatchedShader;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;
import net.irisshaders.iris.uniforms.buffer.FrameUniforms;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL43C;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class GlShaderBindings implements AutoCloseable {
	// External mods (e.g. Voxy) can inject sampler textures into Iris shaders, then close
	// those textures while Iris still holds a binding to them. Warn only once per sampler
	// so a live render loop doesn't flood the log.
	private static final Set<String> WARNED_CLOSED_SAMPLERS = ConcurrentHashMap.newKeySet();

	public final int program;
	public final PatchedShader source;
	private final Object2IntMap<String> bindings;
	private final String name;
	private final Object2IntMap<PatchShaderType> shaders = new Object2IntAVLTreeMap<>();
	private boolean ready;
	private final GlLooseUniforms looseUniforms;
	private FrameUniforms frameUniforms;
	private int frameRevision;
	private int references = 1;

	public GlShaderBindings(String name, PatchedShader input) {
		this.name = name;
		this.source = input;
		this.bindings = new Object2IntOpenHashMap<>();
		int[] counts = new int[ShaderResourceLayout.Kind.values().length];
		for (var descriptor : input.layout().descriptors()) {
			int kind = descriptor.kind().ordinal();
			this.bindings.put(descriptor.name(), counts[kind]);
			counts[kind] += descriptor.count();
		}
		var sources = this.source.sources();
		this.program = GL20C.glCreateProgram();
		this.looseUniforms = new GlLooseUniforms(this.program);

		try {
			for (var entry : sources.entrySet()) {
				int type = switch (entry.getKey()) {
					case VERTEX -> GL20C.GL_VERTEX_SHADER;
					case FRAGMENT -> GL20C.GL_FRAGMENT_SHADER;
					case GEOMETRY -> GL32C.GL_GEOMETRY_SHADER;
					case TESS_CONTROL -> GL40C.GL_TESS_CONTROL_SHADER;
					case TESS_EVAL -> GL40C.GL_TESS_EVALUATION_SHADER;
					case COMPUTE -> GL43C.GL_COMPUTE_SHADER;
				};
				int shader = GL20C.glCreateShader(type);
				this.shaders.put(entry.getKey(), shader);
				IrisRenderSystem.getGlStateManager().glShaderSource(shader, entry.getValue());
				GL20C.glCompileShader(shader);

				GL20C.glAttachShader(this.program, shader);
			}

			GL20C.glLinkProgram(this.program);
		} catch (RuntimeException | Error failure) {
			this.close();
			throw failure;
		}
	}

	public void finishCompilation() {
		if (this.ready) {
			return;
		}

		try {
			if (GL20C.glGetProgrami(this.program, GL20C.GL_LINK_STATUS) == 0) {
				for (var entry : this.shaders.object2IntEntrySet()) {
					if (GL20C.glGetShaderi(entry.getIntValue(), GL20C.GL_COMPILE_STATUS) == 0) {
						throw new IllegalStateException("failed to compile " + this.name + entry.getKey().extension + ": "
							+ IrisRenderSystem.getShaderInfoLog(entry.getIntValue()));
					}
				}
				throw new IllegalStateException("failed to link " + this.name + ": " + IrisRenderSystem.getProgramInfoLog(this.program));
			}

			this.assignBindings();
			this.ready = true;
		} finally {
			this.deleteShaders();
		}
	}

	private void deleteShaders() {
		this.shaders.values().forEach(GL20C::glDeleteShader);
		this.shaders.clear();
	}

	public static void bindTexture(int target, int id) {
		if (target == GL11C.GL_TEXTURE_2D) {
			IrisRenderSystem.getGlStateManager()._bindTexture(id);
		} else {
			GL11C.glBindTexture(target, id);
		}
	}

	private void assignBindings() {
		int previous = GL20C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
		IrisRenderSystem.useProgram(this.program);

		try {
			for (var descriptor : this.source.layout().descriptors()) {
				int binding = this.bindings.getInt(descriptor.name());

				for (int i = 0; i < descriptor.count(); i++) {
					String name = descriptor.count() == 1 ? descriptor.name() : descriptor.name() + "[" + i + "]";

					switch (descriptor.kind()) {
						case UNIFORM_BUFFER -> {
							int index = IrisRenderSystem.getUniformBlockIndex(this.program, name);

							if (index == GL31C.GL_INVALID_INDEX && descriptor.count() == 1) {
								index = IrisRenderSystem.getUniformBlockIndex(this.program, name + "[0]");
							}

							if (index != GL31C.GL_INVALID_INDEX) {
								IrisRenderSystem.uniformBlockBinding(this.program, index, binding + i);
							}
						}
						case STORAGE_BUFFER -> {
							int index = GL43C.glGetProgramResourceIndex(this.program, GL43C.GL_SHADER_STORAGE_BLOCK, name);

							if (index == GL31C.GL_INVALID_INDEX && descriptor.count() == 1) {
								index = GL43C.glGetProgramResourceIndex(this.program, GL43C.GL_SHADER_STORAGE_BLOCK, name + "[0]");
							}

							if (index != GL31C.GL_INVALID_INDEX) {
								GL43C.glShaderStorageBlockBinding(this.program, index, binding + i);
							}
						}
						case SAMPLER, IMAGE ->
							GL20C.glUniform1i(GL20C.glGetUniformLocation(this.program, name), binding + i);
					}
				}
			}
		} finally {
			IrisRenderSystem.useProgram(previous);
		}
	}

	public void bind(ProgramSamplers resources, DrawUniforms uniforms) {
		this.finishCompilation();
		IrisRenderSystem.useProgram(this.program);
		var buffers = resources.getPackSamplers().getBufferBindings(this.source.layout());
		buffers.putAll(uniforms.uniformBuffers());

		var frame = uniforms.frameUniforms();
		if (frame != null && this.bindings.containsKey(ShaderResourceLayout.FRAME_BLOCK)) {
			buffers.put(ShaderResourceLayout.FRAME_BLOCK, List.of(frame.snapshot()));
		} else if (frame != null && (this.frameUniforms != frame || this.frameRevision != frame.revision())) {
			// Program-local values override the same names in the shared frame layout.
			this.looseUniforms.upload(frame.getLayout().uniforms(), frame.data(), this.source.layout().uniforms().keySet());
			this.frameUniforms = frame;
			this.frameRevision = frame.revision();
		}
		this.looseUniforms.upload(this.source.layout().uniforms(), uniforms.data());

		var nativePack = (GlRenderBackend.GlPackResources) resources.getPackSamplers().getResources();

		for (var descriptor : this.source.layout().descriptors()) {
			int binding = this.bindings.getInt(descriptor.name());

			switch (descriptor.kind()) {
				case UNIFORM_BUFFER, STORAGE_BUFFER -> {
					var slices = buffers.get(descriptor.name());

					if (slices == null && descriptor.name().equals("iris_SodiumPushConstants")) {
						continue;
					}

					if (slices == null) {
						throw new IllegalStateException("missing block " + descriptor.name());
					}

					for (int i = 0; i < slices.size(); i++) {
						var slice = slices.get(i);
						GL30C.glBindBufferRange(
							descriptor.kind() == ShaderResourceLayout.Kind.UNIFORM_BUFFER ? GL31C.GL_UNIFORM_BUFFER : GL43C.GL_SHADER_STORAGE_BUFFER,
							binding + i, ((GlBuffer) slice.buffer()).handle(), slice.offset(), slice.length());
					}
				}

				case SAMPLER -> {
					var samplerBinding = resources.getSamplers().get(descriptor.name());
					SamplerHolder.TextureBinding.Resolved texture;

					try {
						texture = samplerBinding.texture() == null ? null
							: samplerBinding.texture().resolve(samplerBinding.reference().type());
					} catch (IllegalStateException unavailable) {
						// An external mod (e.g. Voxy) injected a sampler texture into the shader
						// and then closed it while this program still references it. Don't crash
						// the whole render frame: bind an empty texture for this unit instead.
						if (WARNED_CLOSED_SAMPLERS.add(descriptor.name())) {
							Iris.logger.warn("Sampler '" + descriptor.name()
								+ "' references a texture that was closed or became unavailable (likely by an external mod); "
								+ "binding an empty texture instead of crashing. This may cause minor visual artifacts.", unavailable);
						}
						texture = null;
					}

					IrisRenderSystem.getGlStateManager()._activeTexture(GL13C.GL_TEXTURE0 + binding);
					if (texture == null) {
						var texelBuffer = samplerBinding.texelBuffer();
						if (texelBuffer != null) {
							GL11C.glBindTexture(GL31C.GL_TEXTURE_BUFFER, Math.toIntExact(texelBuffer.getAsLong()));
						} else {
							GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, 0);
						}
						IrisRenderSystem.bindSamplerToUnit(binding, 0);
						continue;
					}

					int target;
					int id;

					if (texture.image() != null) {
						var image = texture.image();
						target = image.getType().getGlType();
						id = Math.toIntExact(image.getView());
					} else {
						var view = (GlTextureView) texture.texture();

						target = (view.texture().usage() & 16) != 0 ? GL13C.GL_TEXTURE_CUBE_MAP : GL11C.GL_TEXTURE_2D;
						id = view.glId();
					}

					bindTexture(target, id);

					var external = texture.nativeSampler();
					int sampler = external == null ? nativePack.getSampler(texture.sampler()) : ((GlSampler) external).getId();
					IrisRenderSystem.bindSamplerToUnit(binding, sampler);
				}

				case IMAGE -> {
					var resource = resources.getImages().get(descriptor.name());
					int image = resource.image() == null ? ((GlTextureView) resource.texture().get()).glId() : Math.toIntExact(
						resource.image().get().getView());
					int format = resource.format().getGlFormat();
					int access = switch (descriptor.access()) {
						case READ_ONLY -> GL15C.GL_READ_ONLY;
						case WRITE_ONLY -> GL15C.GL_WRITE_ONLY;
						case READ_WRITE -> GL15C.GL_READ_WRITE;
					};
					IrisRenderSystem.bindImageTexture(binding, image, 0, descriptor.type().contains("3D"), 0, access, format);
				}
			}
		}
	}

	public void bindPushConstants(GpuBufferSlice data) {
		int binding = this.bindings.getInt("iris_SodiumPushConstants");

		if (this.bindings.containsKey("iris_SodiumPushConstants")) {
			GL30C.glBindBufferRange(GL31C.GL_UNIFORM_BUFFER, binding, ((GlBuffer) data.buffer()).handle(), data.offset(), data.length());
		}
	}

	public boolean hasStorageWrites() {
		return this.source.layout().descriptors().stream().anyMatch(descriptor ->
			(descriptor.kind() == ShaderResourceLayout.Kind.STORAGE_BUFFER || descriptor.kind() == ShaderResourceLayout.Kind.IMAGE)
				&& descriptor.access().writes());
	}

	public GlShaderBindings retain() {
		if (this.references == 0) {
			throw new IllegalStateException("shader closed");
		}

		this.references++;
		return this;
	}

	@Override
	public void close() {
		if (this.references > 0 && --this.references == 0) {
			this.frameUniforms = null;
			this.deleteShaders();
			GL20C.glDeleteProgram(this.program);
		}
	}
}
