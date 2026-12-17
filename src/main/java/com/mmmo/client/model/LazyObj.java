package com.mmmo.client.model;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mmmo.Mmmo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.client.model.obj.ObjLoader;
import net.neoforged.neoforge.client.model.obj.ObjModel;

/**
 * 装備の OBJ の模型を、描く時に初めて焼く読み込み手(`"loader": "mmmo:lazy_obj"`。書き方は `neoforge:obj` と同じ)。
 *
 * 場所ごとの装備は同じ形で絵だけが違い、絵の位置が面に焼き込まれるので、読み込みの時に全部焼くと面が 100 万を越えて
 * メモリを 200 MB ほど使う(2026-12-09 の総点検)。ここでは読み込みの時は形(OBJ)と絵の名前だけを持ち、
 * 描かれた模型だけを焼いて {@link #KEEP} 個まで持っておく(古い物から捨て、また描かれたら焼き直す)。
 * 焼くのは NeoForge の {@link ObjModel} なので、出る面は `neoforge:obj` と同じ。
 */
public final class LazyObj implements IGeometryLoader<LazyObj.Geometry> {
    public static final ResourceLocation ID = Mmmo.id("lazy_obj");
    public static final LazyObj INSTANCE = new LazyObj();

    /** 焼いたまま持っておく模型の数の上限(1 つ 600 面ほど。目録や持ち物で 1 度に見える数より十分に多く)。 */
    public static final int KEEP = 512;

    /** 焼いてある模型(使った順。先頭が一番古い)。 */
    private static final LinkedHashMap<Baked, Boolean> LIVE = new LinkedHashMap<>(64, 0.75F, true);

    /** 描く時の絵の引き方(読み込みの時の引き方は模型の焼き手を掴んだままになるので持たない)。 */
    private static final Function<Material, TextureAtlasSprite> SPRITES =
            m -> Minecraft.getInstance().getModelManager().getAtlas(m.atlasLocation()).getSprite(m.texture());

    private LazyObj() {
    }

    @Override
    public Geometry read(JsonObject json, JsonDeserializationContext context) throws JsonParseException {
        ObjModel obj = ObjLoader.INSTANCE.read(json, context);   // 形はここで読む(無い・壊れているは読み込みの時に分かる)
        List<String> textures = new ArrayList<>();
        if (json.has("textures") && json.get("textures").isJsonObject()) textures.addAll(json.getAsJsonObject("textures").keySet());
        return new Geometry(obj, textures);
    }

    /** 今焼いてある模型の数(確かめ用)。 */
    public static int live() {
        synchronized (LIVE) {
            return LIVE.size();
        }
    }

    /** 焼いてある模型を全部捨てる(素材の読み直しの時)。 */
    public static void clear() {
        synchronized (LIVE) {
            for (Baked b : LIVE.keySet()) b.inner = null;
            LIVE.clear();
        }
    }

    public static final class Geometry implements IUnbakedGeometry<Geometry> {
        private final ObjModel obj;
        private final List<String> textures;

        Geometry(ObjModel obj, List<String> textures) {
            this.obj = obj;
            this.textures = textures;
        }

        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
                ModelState modelState, ItemOverrides overrides) {
            TextureAtlasSprite particle = spriteGetter.apply(context.getMaterial("particle"));
            // 無い絵の知らせは読み込みの時に出す(焼く時には出ないので、ここで名前だけ引いておく)
            for (String key : textures) {
                if (context.hasMaterial(key)) spriteGetter.apply(context.getMaterial(key));
            }
            return new Baked(obj, context, modelState, overrides, particle);
        }
    }

    /** 描かれるまで面を持たない模型。 */
    public static final class Baked implements BakedModel {
        private final ObjModel obj;
        private final IGeometryBakingContext context;
        private final ModelState modelState;
        private final ItemOverrides overrides;
        private final TextureAtlasSprite particle;
        private final boolean ambientOcclusion;
        private final boolean gui3d;
        private final boolean blockLight;
        private final ItemTransforms transforms;
        @Nullable
        private volatile BakedModel inner;

        Baked(ObjModel obj, IGeometryBakingContext context, ModelState modelState, ItemOverrides overrides, TextureAtlasSprite particle) {
            this.obj = obj;
            this.context = context;
            this.modelState = modelState;
            this.overrides = overrides;
            this.particle = particle;
            this.ambientOcclusion = context.useAmbientOcclusion();
            this.gui3d = context.isGui3d();
            this.blockLight = context.useBlockLight();
            this.transforms = context.getTransforms();
        }

        /** 焼いた模型(無ければ今焼く)。 */
        private BakedModel inner() {
            synchronized (LIVE) {
                BakedModel m = inner;
                if (m == null) {
                    m = obj.bake(context, null, SPRITES, modelState, overrides);   // ObjModel は焼き手(baker)を使わない
                    inner = m;
                }
                LIVE.put(this, Boolean.TRUE);
                if (LIVE.size() > KEEP) {
                    Iterator<Map.Entry<Baked, Boolean>> it = LIVE.entrySet().iterator();
                    Baked old = it.next().getKey();
                    it.remove();
                    old.inner = null;
                }
                return m;
            }
        }

        /** 今焼いてあるか(確かめ用)。 */
        public boolean baked() {
            return inner != null;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
            return inner().getQuads(state, side, rand);
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType renderType) {
            return inner().getQuads(state, side, rand, data, renderType);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            return inner().getRenderTypes(state, rand, data);
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return inner().getRenderTypes(stack, fabulous);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return ambientOcclusion;
        }

        @Override
        public boolean isGui3d() {
            return gui3d;
        }

        @Override
        public boolean usesBlockLight() {
            return blockLight;
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return particle;
        }

        @Override
        public ItemTransforms getTransforms() {
            return transforms;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }
}
