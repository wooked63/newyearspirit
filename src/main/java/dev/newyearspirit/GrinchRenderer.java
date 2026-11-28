package dev.newyearspirit;

import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Отрисовка Гринча: модель зомби-гуманоида, зелёный скин, увеличен в 1.3 раза. */
public class GrinchRenderer extends BipedEntityRenderer<GrinchEntity, BipedEntityModel<GrinchEntity>> {
    private static final Identifier TEXTURE = Identifier.of(NewYearSpirit.MOD_ID, "textures/entity/grinch.png");

    public GrinchRenderer(EntityRendererFactory.Context context) {
        super(context, new BipedEntityModel<>(context.getPart(EntityModelLayers.ZOMBIE)), 0.6f);
    }

    @Override
    protected void scale(GrinchEntity entity, MatrixStack matrices, float amount) {
        matrices.scale(1.3f, 1.3f, 1.3f);
    }

    @Override
    public Identifier getTexture(GrinchEntity entity) {
        return TEXTURE;
    }
}
