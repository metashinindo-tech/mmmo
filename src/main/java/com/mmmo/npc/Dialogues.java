package com.mmmo.npc;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/** 会話の一覧(NPC の名前 → 会話)。会話は JSON だけが正。 */
public final class Dialogues {

    public static final RpgJsonLoader<Dialogue> LOADER = new RpgJsonLoader<>("dialogues", Dialogue.CODEC, Map.of());

    private Dialogues() {}

    @Nullable
    public static Dialogue of(String npc) {
        return LOADER.get(Mmmo.id(npc));
    }
}
