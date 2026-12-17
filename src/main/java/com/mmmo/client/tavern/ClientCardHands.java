package com.mmmo.client.tavern;

import com.mmmo.tavern.CardHandPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;

/** サーバーから届いた自分の手札(卓ごと。表示用)。 */
public final class ClientCardHands {

    private static final Map<BlockPos, CardHandPayload> HANDS = new HashMap<>();

    private ClientCardHands() {}

    public static void set(CardHandPayload p) {
        HANDS.put(p.pos(), p);
    }

    public static CardHandPayload get(BlockPos pos) {
        return HANDS.get(pos);
    }
}
