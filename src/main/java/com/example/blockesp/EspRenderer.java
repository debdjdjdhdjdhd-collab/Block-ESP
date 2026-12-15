package com.example.blockesp;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/** Draws translucent boxes through walls. Pattern follows the Fabric 1.21.11 docs. */
public final class EspRenderer {
    private static final float PAD = 0.002f;

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("blockesp", "pipeline/esp_filled_through_walls"))
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .build()
    );

    private static final ByteBufferBuilder ALLOCATOR = new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE);
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private static BufferBuilder buffer;
    private static MappableRingBuffer vertexBuffer;

    private EspRenderer() {}

    public static void onRender(WorldRenderContext context) {
        if (!EspConfig.enabled) return;
        List<EspScanner.Hit> hits = EspScanner.hits();
        if (hits.isEmpty()) return;

        PoseStack matrices = context.matrices();
        Vec3 cam = context.worldState().cameraRenderState.pos;

        matrices.pushPose();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        buffer = new BufferBuilder(ALLOCATOR, PIPELINE.getVertexFormatMode(), PIPELINE.getVertexFormat());
        Matrix4fc m = matrices.last().pose();
        float alpha = EspConfig.alpha;
        for (EspScanner.Hit h : hits) {
            BlockPos p = h.pos();
            int rgb = EspConfig.colorOf(h.block());
            float r = ((rgb >> 16) & 0xFF) / 255f;
            float g = ((rgb >> 8) & 0xFF) / 255f;
            float b = (rgb & 0xFF) / 255f;
            box(m, buffer,
                p.getX() - PAD, p.getY() - PAD, p.getZ() - PAD,
                p.getX() + 1 + PAD, p.getY() + 1 + PAD, p.getZ() + 1 + PAD,
                r, g, b, alpha);
        }
        matrices.popPose();

        draw(Minecraft.getInstance());
    }

    private static void box(Matrix4fc pm, BufferBuilder bb, float x0, float y0, float z0, float x1, float y1, float z1,
                            float r, float g, float b, float a) {
        // front
        bb.addVertex(pm, x0, y0, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y0, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x0, y1, z1).setColor(r, g, b, a);
        // back
        bb.addVertex(pm, x1, y0, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x0, y1, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y1, z0).setColor(r, g, b, a);
        // left
        bb.addVertex(pm, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x0, y0, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x0, y1, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x0, y1, z0).setColor(r, g, b, a);
        // right
        bb.addVertex(pm, x1, y0, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y0, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y1, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y1, z1).setColor(r, g, b, a);
        // top
        bb.addVertex(pm, x0, y1, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y1, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x0, y1, z0).setColor(r, g, b, a);
        // bottom
        bb.addVertex(pm, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y0, z0).setColor(r, g, b, a);
        bb.addVertex(pm, x1, y0, z1).setColor(r, g, b, a);
        bb.addVertex(pm, x0, y0, z1).setColor(r, g, b, a);
    }

    private static void draw(Minecraft client) {
        MeshData built = buffer.buildOrThrow();
        MeshData.DrawState state = built.drawState();
        VertexFormat format = state.format();

        int size = state.vertexCount() * format.getVertexSize();
        if (vertexBuffer == null || vertexBuffer.size() < size) {
            if (vertexBuffer != null) vertexBuffer.close();
            vertexBuffer = new MappableRingBuffer(() -> "blockesp vertices",
                GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, size);
        }

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (GpuBuffer.MappedView view = encoder.mapBuffer(
                vertexBuffer.currentBuffer().slice(0, built.vertexBuffer().remaining()), false, true)) {
            MemoryUtil.memCopy(built.vertexBuffer(), view.data());
        }
        GpuBuffer vertices = vertexBuffer.currentBuffer();

        // QUADS: sort and upload an index buffer
        built.sortQuads(ALLOCATOR, RenderSystem.getProjectionType().vertexSorting());
        GpuBuffer indices = PIPELINE.getVertexFormat().uploadImmediateIndexBuffer(built.indexBuffer());
        VertexFormat.IndexType indexType = built.drawState().indexType();

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
            .writeTransform(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "blockesp render",
                client.getMainRenderTarget().getColorTextureView(), OptionalInt.empty(),
                client.getMainRenderTarget().getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setVertexBuffer(0, vertices);
            pass.setIndexBuffer(indices, indexType);
            pass.drawIndexed(0, 0, state.indexCount(), 1);
        }

        built.close();
        vertexBuffer.rotate();
        buffer = null;
    }

    public static void close() {
        ALLOCATOR.close();
        if (vertexBuffer != null) {
            vertexBuffer.close();
            vertexBuffer = null;
        }
    }
}
