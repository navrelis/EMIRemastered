package dev.emi.remastered.loot.util.stack;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.remastered.loot.EMILoot;
import dev.emi.remastered.loot.client.ClientResourceData;
import dev.emi.remastered.loot.util.LText;
import dev.emi.remastered.runtime.WorldBound;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.ComponentChanges;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@SuppressWarnings("deprecation")
public class EntityEmiStack extends EmiStack {
    /**
     * The entity that is drawn, made for the current client world and dropped on a world change or disconnect (see
     * {@link WorldBound}), so that the stack never keeps an old world; null if no entity could be made at all.
     */
    private final @Nullable WorldBound<World, Entity> preview;
    private final @Nullable EntityType<?> type;
    private final @Nullable Text name;
    private final EntityRenderContext ctx;

    private EntityEmiStack(@Nullable WorldBound<World, Entity> preview, @Nullable EntityType<?> type, @Nullable Text name, EntityRenderContext ctx) {
        this.preview = preview;
        this.type = type;
        this.name = name;
        this.ctx = ctx;
    }

    /**
     * @param entity a just made entity, used for its type, name and transform; it is kept only when made on the render
     *               thread, since the world may change while other threads work
     * @param setup  what was done to the entity after it was made (size, colour); done again to every entity made later
     */
    private EntityEmiStack(@Nullable Entity entity, Consumer<Entity> setup, double scale) {
        this(preview(entity, setup), entity == null ? null : entity.getType(), entity == null ? null : entity.getName(), context(entity, scale));
    }

    private static EntityRenderContext context(@Nullable Entity entity, double scale) {
        if (entity != null) {
            boolean hasTransform = ClientResourceData.MOB_ROTATIONS.containsKey(entity.getType());
            Vector3f transform = new Vector3f(ClientResourceData.MOB_ROTATIONS.getOrDefault(entity.getType(), new Vector3f(0, 0, 0))).mul(0.017453292F);
            return new EntityRenderContext(scale, hasTransform, transform);
        } else {
            return new EntityRenderContext(scale, false, new Vector3f(0, 0, 0));
        }
    }

    private static @Nullable WorldBound<World, Entity> preview(@Nullable Entity entity, Consumer<Entity> setup) {
        if (entity == null) {
            return null;
        }
        EntityType<?> type = entity.getType();
        return new WorldBound<>(world -> {
            try {
                Entity made = type.create(world);
                if (made != null) {
                    setup.accept(made);
                }
                return made;
            } catch (RuntimeException e) {
                EMILoot.LOGGER.warn("Could not create {} for its picture: {}", Registries.ENTITY_TYPE.getId(type), e.toString());
                return null;
            }
        }, Entity::getWorld, MinecraftClient.getInstance().isOnThread() ? entity : null);
    }

    public static EntityEmiStack of(@Nullable Entity entity, Consumer<Entity> setup) {
        return new EntityEmiStack(entity, setup, 8.0);
    }

    public static EntityEmiStack ofScaled(@Nullable Entity entity, Consumer<Entity> setup, double scale) {
        return new EntityEmiStack(entity, setup, scale);
    }

    /**
     * A stack that renders the entity at the given scale (pixels per block) with its origin moved from the middle of the
     * 16x16 stack area by the offsets (pixels), for example to centre a measured entity.
     */
    public static EntityEmiStack ofFitted(Entity entity, Consumer<Entity> setup, double scale, double offsetX, double offsetY) {
        EntityRenderContext base = context(entity, scale);
        return new EntityEmiStack(preview(entity, setup), entity.getType(), entity.getName(),
            new EntityRenderContext(scale, base.hasTransform, base.transform, true, offsetX, offsetY));
    }

    @Override
    public EmiStack copy() {
        EntityEmiStack stack = new EntityEmiStack(preview, type, name, ctx);
        stack.setRemainder(getRemainder().copy());
        stack.comparison = comparison;
        return stack;
    }

    @Override
    public boolean isEmpty() {
        return preview == null;
    }

    @Override
    public void render(DrawContext matrices, int x, int y, float delta, int flags) {
        try {
            Entity entity = preview == null ? null : preview.get(MinecraftClient.getInstance().world);
            if (entity != null) {
                if (entity instanceof LivingEntity living && ctx.centered)
                    renderEntity(matrices.getMatrices(), (int) Math.round(x + 8 + ctx.offsetX), (int) Math.round(y + 8 + ctx.offsetY), ctx, living);
                else if (entity instanceof LivingEntity living)
                    renderEntity(matrices.getMatrices(), x + 8, (int) (y + 8 + ctx.size), ctx, living);
                else
                    renderEntity(matrices.getMatrices(), (int) (x + (2 * ctx.size / 2)), (int) (y + (2 * ctx.size)), ctx, entity);
            }
        } catch (Throwable e) {
            // woopsie doopsies
            if (EMILoot.isDebug() && Util.getMeasuringTimeMs() % 1000 == 0) {
                EMILoot.LOGGER.error("Rendering error for entity stack" + this.toString());
            }
        }
    }

    @Override
    public ComponentChanges getComponentChanges() {
        return ComponentChanges.EMPTY;
    }

    @Override
    public Object getKey() {
        return preview;
    }

    @Override
    public Identifier getId() {
        if (type == null) throw new RuntimeException("Entity is null");
        return Registries.ENTITY_TYPE.getId(type);
    }

    @Override
    public List<Text> getTooltipText() {
        return List.of(getName());
    }

    @Override
    public List<TooltipComponent> getTooltip() {
        List<TooltipComponent> list = new ArrayList<>();
        if (type != null) {
            list.addAll(getTooltipText().stream().map(Text::asOrderedText).map(TooltipComponent::of).toList());
            EmiTooltipComponents.appendModName(list, Registries.ENTITY_TYPE.getId(type).getNamespace());
            if (!getRemainder().isEmpty()) {
                list.add(EmiTooltipComponents.getRemainderTooltipComponent(this));
            }
        }
        return list;
    }

    @Override
    public Text getName() {
        return name != null ? name : LText.literal("yet another missingno");
    }

    static void renderEntity(MatrixStack matrices, int x, int y, EntityRenderContext ctx, LivingEntity entity) {
        MinecraftClient client = MinecraftClient.getInstance();

        double width = client.getWindow().getScaledWidth();
        double height = client.getWindow().getScaledHeight();
        float mouseX = (float)(client.mouse.getX() * width / (double)client.getWindow().getWidth());
        float mouseY = (float)(client.mouse.getY() * height / (double)client.getWindow().getHeight());
        double posX = mouseX - width/2 + 63;
        if (Double.isNaN(posX)) return;
        double posY = mouseY - height/2;
        if (Double.isNaN(posY)) return;
        float f = (float)Math.atan(-posX / 40.0F);
        float g = (float)Math.atan(-posY / 40.0F);

        Matrix4fStack matrixStack = RenderSystem.getModelViewStack();
        matrixStack.pushMatrix();
        matrixStack.mul(matrices.peek().getPositionMatrix());
        matrixStack.translate(x, y, 1050.0f);
        matrixStack.scale(1.0F, 1.0F, -1.0F);
        RenderSystem.applyModelViewMatrix();
        MatrixStack matrixStack2 = new MatrixStack();
        matrixStack2.translate(0.0, 0.0, 1000.0);
        matrixStack2.scale((float) ctx.size, (float) ctx.size, (float) ctx.size);
        Quaternionf quaternion = new Quaternionf().rotateZ(3.1415927F);
        Quaternionf quaternion2 = new Quaternionf().rotateX(g * 20.0F * 0.017453292F * MathHelper.cos(ctx.transform.z) - f * 20.0F * 0.017453292F * MathHelper.sin(ctx.transform.z));
        if (ctx.hasTransform) {
            Quaternionf quaternion3 = new Quaternionf().rotateXYZ(ctx.transform.x, ctx.transform.y, ctx.transform.z);
            quaternion.mul(quaternion3);
        }

        quaternion.mul(quaternion2);
        matrixStack2.multiply(quaternion);
        float h = entity.bodyYaw;
        float i = entity.getYaw();
        float j = entity.getPitch();
        float k = entity.prevHeadYaw;
        float l = entity.headYaw;
        entity.bodyYaw = 180.0F + (f * 20.0F * MathHelper.cos(ctx.transform.z) + (g * 20.0F * MathHelper.sin(ctx.transform.z)));
        float yaw = 180.0F + (f * 40.0F * MathHelper.cos(ctx.transform.z) + (g * 40.0F * MathHelper.sin(ctx.transform.z)));
        entity.setYaw(yaw);
        float pitch = (-g * 20.0F * MathHelper.cos(ctx.transform.z)) + (- f * 20.0F * MathHelper.sin(ctx.transform.z));
        entity.setPitch(pitch);
        entity.headYaw = entity.getYaw();
        entity.prevHeadYaw = entity.getYaw();
        DiffuseLighting.method_34742();
        EntityRenderDispatcher entityRenderDispatcher = MinecraftClient.getInstance().getEntityRenderDispatcher();
        entityRenderDispatcher.setRenderShadows(false);
        VertexConsumerProvider.Immediate immediate = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
        try {
            RenderSystem.runAsFancy(() -> entityRenderDispatcher.render(entity, 0.0, 0.0, 0.0, 0.0F, 1.0F, matrixStack2, immediate, 15728880));
        } finally {
            immediate.draw();
        }
        entityRenderDispatcher.setRenderShadows(true);
        entity.bodyYaw = h;
        entity.setYaw(i);
        entity.setPitch(j);
        entity.prevHeadYaw = k;
        entity.headYaw = l;
        matrixStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        DiffuseLighting.enableGuiDepthLighting();
    }

    static void renderEntity(MatrixStack matrices, int x, int y, EntityRenderContext ctx, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        Mouse mouse = client.mouse;
        float w = 1920;
        float h = 1080;
        Screen screen = client.currentScreen;
        if (screen != null) {
            w = screen.width;
            h = screen.height;
        }
        float mouseX = (float) ((w + 51) - mouse.getX());
        float mouseY = (float) ((h + 75 - 50) - mouse.getY());
        float f = (float)Math.atan(mouseX / 40.0F);
        float g = (float)Math.atan(mouseY / 40.0F);
        Matrix4fStack matrixStack = RenderSystem.getModelViewStack();
        matrixStack.pushMatrix();
        matrixStack.mul(matrices.peek().getPositionMatrix());
        matrixStack.translate(x, y, 1050.0f);
        matrixStack.scale(1.0F, 1.0F, -1.0F);
        RenderSystem.applyModelViewMatrix();
        MatrixStack matrixStack2 = new MatrixStack();
        matrixStack2.translate(0.0, 0.0, 1000.0);
        matrixStack2.scale((float) ctx.size, (float) ctx.size, (float) ctx.size);
        Quaternionf quaternion = new Quaternionf().rotateZ(3.1415927F);
        Quaternionf quaternion2 = new Quaternionf().rotateX(g * 20.0F * 0.017453292F * MathHelper.cos(ctx.transform.z) - f * 20.0F * 0.017453292F * MathHelper.sin(ctx.transform.z));
        if (ctx.hasTransform) {
            Quaternionf quaternion3 = new Quaternionf().rotateXYZ(ctx.transform.x, ctx.transform.y, ctx.transform.z);
            quaternion.mul(quaternion3);
        }

        quaternion.mul(quaternion2);
        matrixStack2.multiply(quaternion);
        float i = entity.getYaw();
        float j = entity.getPitch();
        entity.setYaw(180.0F + (f * 40.0F * MathHelper.cos(ctx.transform.z) + (g * 40.0F * MathHelper.sin(ctx.transform.z))));
        entity.setPitch((-g * 20.0F * MathHelper.cos(ctx.transform.z)) + (- f * 20.0F * MathHelper.sin(ctx.transform.z)) );
        DiffuseLighting.method_34742();
        EntityRenderDispatcher entityRenderDispatcher = MinecraftClient.getInstance().getEntityRenderDispatcher();
        entityRenderDispatcher.setRenderShadows(false);
        VertexConsumerProvider.Immediate immediate = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
        try {
            RenderSystem.runAsFancy(() -> entityRenderDispatcher.render(entity, 0.0, 0.0, 0.0, 0.0F, 1.0F, matrixStack2, immediate, 15728880));
        } finally {
            immediate.draw();
        }
        entityRenderDispatcher.setRenderShadows(true);
        entity.setYaw(i);
        entity.setPitch(j);
        matrixStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        DiffuseLighting.enableGuiDepthLighting();
    }

    private record EntityRenderContext(double size, boolean hasTransform, Vector3f transform, boolean centered, double offsetX, double offsetY) {
        EntityRenderContext(double size, boolean hasTransform, Vector3f transform) {
            this(size, hasTransform, transform, false, 0.0, 0.0);
        }

        static EntityRenderContext EMPTY = new EntityRenderContext(8.0, false, new Vector3f(0, 0, 0));
    }
}