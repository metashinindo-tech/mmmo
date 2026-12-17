package com.mmmo.skill.summon;

import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/** 召喚士が呼んだ物(浮かぶ物と獣)。 */
public interface Summoned {
    @Nullable
    UUID summonOwner();

    /** 何番目の枠か。 */
    int slot();
}
