package com.mmmo.core.data;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mmmo.Mmmo;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * data/&lt;名前空間&gt;/rpg/&lt;kind&gt;/*.json を読む共通の部品。ゲームデータの唯一の正は JSON(データパックで上書きできる)。
 * 壊れたファイルは、そのファイルだけ読み飛ばしてコード内の既定値(defaults)を使う。落とさない。
 * 新しく作ったら RpgData.LOADERS に足す(足し忘れると読み込まれず、既定値のままになる)。
 */
public class RpgJsonLoader<T> extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new Gson();

    private final String kind;
    private final Codec<T> codec;
    private final Map<ResourceLocation, T> defaults;
    private volatile Map<ResourceLocation, T> values;
    private volatile int filesFound = -1;

    public RpgJsonLoader(String kind, Codec<T> codec, Map<ResourceLocation, T> defaults) {
        super(GSON, "rpg/" + kind);
        this.kind = kind;
        this.codec = codec;
        this.defaults = Collections.unmodifiableMap(new LinkedHashMap<>(defaults));
        this.values = this.defaults;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        this.values = decode(kind, codec, files, defaults);
        this.filesFound = files.size();
    }

    /** 直近の読み込みで見つけたファイルの数。まだ読み込んでいなければ -1(登録漏れの検出用)。 */
    public int filesFound() {
        return filesFound;
    }

    /** 読み込みの中身(純関数。テストから直接呼べる)。既定値に、読めたファイルを上書きして返す。 */
    public static <T> Map<ResourceLocation, T> decode(String kind, Codec<T> codec, Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, T> defaults) {
        Map<ResourceLocation, T> out = new LinkedHashMap<>(defaults);
        files.forEach((id, json) -> {
            DataResult<T> r;
            try {
                r = codec.parse(JsonOps.INSTANCE, json);
            } catch (RuntimeException e) {
                Mmmo.LOGGER.error("rpg/{} の {} を読み飛ばした(既定値を使う): {}", kind, id, e.toString());
                return;
            }
            if (r.isSuccess()) out.put(id, r.getOrThrow());
            else Mmmo.LOGGER.error("rpg/{} の {} を読み飛ばした(既定値を使う): {}", kind, id, r.error().map(DataResult.Error::message).orElse("?"));
        });
        return Collections.unmodifiableMap(out);
    }

    /** id の値。無ければ null。 */
    public T get(ResourceLocation id) {
        return values.get(id);
    }

    /** id の値。無ければ fallback。 */
    public T getOr(ResourceLocation id, T fallback) {
        T v = values.get(id);
        return v != null ? v : fallback;
    }

    /** 今の値を全部(読み取り専用)。 */
    public Map<ResourceLocation, T> all() {
        return values;
    }

    /** コード内の既定値(読み取り専用)。 */
    public Map<ResourceLocation, T> defaults() {
        return defaults;
    }

    public Codec<T> codec() {
        return codec;
    }

    public String kind() {
        return kind;
    }
}
