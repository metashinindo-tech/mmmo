package com.mmmo.client.audio;

import com.mmmo.Mmmo;
import com.mmmo.ui.BgmRules;
import com.mmmo.world.Continent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import com.mmmo.world.Dungeons;
import com.mmmo.world.DungeonSite;
import com.mmmo.world.ModDimensions;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import org.jetbrains.annotations.Nullable;

/**
 * BGM を鳴らす(依頼者の指示 2026-11-17)。どの曲かは ui/BgmRules。
 * 曲は繰り返し、音量は設定の「音楽」に従う。曲が変わる時は、前の曲が消えながら次の曲が入る(BgmRules.FADE_TICKS)。
 * 自前の曲が鳴っている間は、バニラの音楽を止める(重ならないように)。曲の無い所ではバニラの音楽のまま。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class Bgm {

    /** 鳴り始めてから、止まっていないかを見直すまでの tick(読み込みの間に鳴っていないと見なさないように)。 */
    private static final int RECHECK = 100;

    /** 今の曲の音の名前("" = 無し)。 */
    private static String key = "";
    @Nullable
    private static Track playing;
    private static int since;
    /** 今居る町(出入りの境で何度も変わらないように覚えておく)と、ダンジョンの中か(SCAN tick ごとに見直す)。 */
    @Nullable
    private static String site;
    private static boolean dungeon;
    private static final int SCAN = 10;
    /** レイドの主(レイドの始まりの合図で受け取る。-1 = 無し)。主が居て生きている間はレイドの曲(2026-11-26)。 */
    private static int raidBoss = -1;

    /** レイドの始まりの合図(client/ClientHooks.raidIntro から)。 */
    public static void raidStarted(int boss) {
        raidBoss = boss;
        raidSeen = false;
        raidWait = RAID_WAIT;
    }

    /** 主をもう見たか・まだ見えていない間に待つ残り(合図の時は主がまだ届いていないことがある: 2026-11-26)。 */
    private static boolean raidSeen;
    private static int raidWait;
    private static final int RAID_WAIT = 200;

    private Bgm() {}

    /** 繰り返す曲。音量を少しずつ上げ下げする。 */
    private static final class Track extends AbstractTickableSoundInstance {
        private boolean rising = true;

        Track(SoundEvent event) {
            super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0F;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        void fadeOut() {
            rising = false;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume = BgmRules.fade(volume, rising);
            if (!rising && volume <= 0F) stop();
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            // 世界を出た(音は全部止まっている)
            key = "";
            playing = null;
            site = null;
            dungeon = false;
            return;
        }
        if (mc.isPaused()) return;
        boolean world = mc.level.dimension().equals(ModDimensions.WORLD);
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        if (mc.player.tickCount % SCAN == 0 || !world) {
            site = world ? com.mmmo.ui.TownEntry.townAt(x, z, site) : null;
            dungeon = false;
            if (world) for (DungeonSite d : Dungeons.ALL) dungeon |= d.inside((int) Math.floor(x), y, (int) Math.floor(z));
        }
        // ボス戦 = ボスの体力の帯(音楽の印つき)が出ている間
        boolean boss = mc.gui.getBossOverlay().shouldPlayMusic();
        boolean raid = false;
        if (raidBoss >= 0) {
            net.minecraft.world.entity.Entity e = mc.level.getEntity(raidBoss);
            if (e != null && e.isAlive()) {
                raid = true;
                raidSeen = true;
            } else if (e == null && !raidSeen && raidWait-- > 0) {
                raid = true;                                   // 主がまだ届いていない(場へ運ばれた直後など): 待つ間もレイドの曲
            } else if (e == null && !boss) {
                raidBoss = -1;                                 // 主が見えなくなり、ボスの帯も消えた: レイドは終わり
            } else if (e != null) {
                raidBoss = -1;                                 // 主が倒れた
            }
        }
        // 曲を分ける主: レイドの主の種類、または近くのボス戦の曲を分ける主(灰に沈む王など)
        String kind = null;
        if (raid && raidBoss >= 0 && mc.level.getEntity(raidBoss) instanceof net.minecraft.world.entity.Entity e) kind = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
        else if (raid) kind = raidKind;
        else if (boss) {
            if (mc.player.tickCount % SCAN == 0) bossKind = nearBossKind(mc);
            kind = bossKind;
        }
        if (raid && kind != null) raidKind = kind;
        if (!raid) raidKind = null;
        boolean memory = ModDimensions.isMemory(mc.level) || ModDimensions.isRuins(mc.level);   // 燃える前の都: ダンジョンの曲(主が出たらボス戦の曲。2026-12-24)
        String want = BgmRules.track(world || memory, Continent.regionAt(x, z).id, site, dungeon || memory, boss, raid, kind);
        since++;
        if (!want.equals(key)) {
            if (playing != null) playing.fadeOut();
            playing = null;
            key = want;
            start(mc);
        } else if (playing != null && since > RECHECK && !mc.getSoundManager().isActive(playing)) {
            // 素材の読み直しなどで止まった: 鳴らし直す
            start(mc);
        }
    }

    /** 今のレイドの主の種類(主がまだ届いていない間も前の曲を保つ)と、近くのボス戦の曲を分ける主の種類。 */
    private static String raidKind, bossKind;
    /** ボス戦の曲を分ける主を探す範囲(ブロック)。 */
    private static final double BOSS_KIND_RANGE = 64;

    private static String nearBossKind(Minecraft mc) {
        var box = mc.player.getBoundingBox().inflate(BOSS_KIND_RANGE);
        for (net.minecraft.world.entity.Entity e : mc.level.getEntities(mc.player, box)) {
            if (!e.isAlive()) continue;
            String k = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
            if (BgmRules.BOSS_TRACKS.containsKey(k)) return k;
        }
        return null;
    }

    private static void start(Minecraft mc) {
        playing = null;
        since = 0;
        if (key.isEmpty()) return;
        SoundEvent event = BuiltInRegistries.SOUND_EVENT.get(Mmmo.id(key));
        if (event == null) return;
        playing = new Track(event);
        mc.getSoundManager().play(playing);
    }

    /** 自前の曲がある間は、バニラの音楽を選ばせない。 */
    @SubscribeEvent
    public static void onSelectMusic(SelectMusicEvent event) {
        if (!key.isEmpty()) event.setMusic(null);
    }
}
