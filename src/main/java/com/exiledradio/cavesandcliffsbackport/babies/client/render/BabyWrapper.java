package com.exiledradio.cavesandcliffsbackport.babies.client.render;

import com.exiledradio.cavesandcliffsbackport.babies.client.BabyModels;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Method;

/**
 * Stands in for vanilla's renderer of one mob: babies go to the 26.3 baby renderer while
 * {@link BabyModels#active} (read every frame), everything else to vanilla's renderer untouched.
 *
 * <p>It is a {@link RenderLivingBase} as the one it stands for, with that one's model and layers: other mods look for
 * that (Techguns' gibs had no texture of their own without it).
 */
public final class BabyWrapper<T extends EntityLiving> extends RenderLivingBase<T> {

    private static Method getEntityTexture;
    private static Method preRenderCallback;

    private final Render<T> vanilla;
    private final BabyRender<T> baby;

    public BabyWrapper(Render<T> vanilla, BabyRender<T> baby) {
        super(vanilla.getRenderManager(), vanilla instanceof RenderLivingBase ? ((RenderLivingBase<T>) vanilla).getMainModel() : baby.getMainModel(), 0.0F);
        this.vanilla = vanilla;
        shareLayers();
        this.baby = baby;
    }

    public Render<T> vanilla() {
        return vanilla;
    }

    private boolean useBaby(T entity) {
        return entity.isChild() && BabyModels.active() && baby.handles(entity);
    }

    private Render<T> pick(T entity) {
        return useBaby(entity) ? baby : vanilla;
    }

    @Override
    public void doRender(T entity, double x, double y, double z, float entityYaw, float partialTicks) {
        this.mainModel = getMainModel();
        pick(entity).doRender(entity, x, y, z, entityYaw, partialTicks);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void doRenderShadowAndFire(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        pick((T) entity).doRenderShadowAndFire(entity, x, y, z, yaw, partialTicks);
    }

    @Override
    public boolean shouldRender(T entity, ICamera camera, double camX, double camY, double camZ) {
        return vanilla.shouldRender(entity, camera, camX, camY, camZ);
    }

    @Override
    public void setRenderOutlines(boolean renderOutlines) {
        super.setRenderOutlines(renderOutlines);
        vanilla.setRenderOutlines(renderOutlines);
        baby.setRenderOutlines(renderOutlines);
    }

    /** The model another mod finds here: what the wrapped renderer draws now. */
    @Override
    public ModelBase getMainModel() {
        return this.vanilla instanceof RenderLivingBase ? ((RenderLivingBase<T>) this.vanilla).getMainModel() : this.mainModel;
    }

    @Override
    protected void preRenderCallback(T entity, float partialTicks) {
        Render<T> render = pick(entity);
        if (!(render instanceof RenderLivingBase)) {
            return;
        }
        try {
            if (preRenderCallback == null) {
                preRenderCallback = ReflectionHelper.findMethod(RenderLivingBase.class, "preRenderCallback", "func_77041_b",
                        EntityLivingBase.class, float.class);
            }
            preRenderCallback.invoke(render, entity, partialTicks);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The wrapped renderer's own list, so a layer another mod adds here is drawn. */
    private void shareLayers() {
        if (this.vanilla instanceof RenderLivingBase) {
            this.layerRenderers = ReflectionHelper.getPrivateValue(RenderLivingBase.class, (RenderLivingBase<T>) this.vanilla,
                    "layerRenderers", "field_177097_h");
        }
    }

    @Override
    public boolean isMultipass() {
        return vanilla.isMultipass();
    }

    @Override
    public void renderMultipass(T entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (!useBaby(entity)) {
            vanilla.renderMultipass(entity, x, y, z, entityYaw, partialTicks);
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(T entity) {
        if (useBaby(entity)) {
            return baby.texture(entity);
        }
        try {
            if (getEntityTexture == null) {
                getEntityTexture = ReflectionHelper.findMethod(Render.class, "getEntityTexture", "func_110775_a", Entity.class);
            }
            return (ResourceLocation) getEntityTexture.invoke(vanilla, entity);
        } catch (Exception e) {
            return null;
        }
    }
}
