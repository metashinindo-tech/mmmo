package com.mmmo.quest;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/** 依頼の定義の一覧。依頼は JSON だけが正(既定値なし。読めない依頼は無い物として扱い、ログに出る)。 */
public final class QuestDefs {

    public static final RpgJsonLoader<QuestDef> LOADER = new RpgJsonLoader<>("quests", QuestDef.CODEC, Map.of());

    private QuestDefs() {}

    @Nullable
    public static QuestDef of(String id) {
        return id == null || id.isEmpty() || !net.minecraft.resources.ResourceLocation.isValidPath(id) ? null : LOADER.get(Mmmo.id(id));
    }
}
