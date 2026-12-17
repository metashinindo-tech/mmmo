package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import com.mmmo.economy.Storage;
import com.mmmo.economy.Wallet;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.quest.QuestLog;
import com.mmmo.skill.SkillState;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 実体に持たせて保存するデータの登録簿。プレイヤーの物は、死んでも残す(copyOnDeath)。形を変える時は中身の版番号を上げる。 */
public final class ModAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Mmmo.MOD_ID);

    /** プレイヤーの RPG の記録(クラス・レベル・経験値)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<PlayerRpg>> PLAYER_RPG = ATTACHMENTS.register("player_rpg",
            () -> AttachmentType.builder(() -> PlayerRpg.NEW).serialize(PlayerRpg.CODEC).copyOnDeath().build());

    /** 所持金(通貨ヴェル)。 */
    /** 訪れた転移地点(P3)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.world.TravelLog>> TRAVEL = ATTACHMENTS.register("travel",
            () -> AttachmentType.builder(() -> com.mmmo.world.TravelLog.NEW).serialize(com.mmmo.world.TravelLog.CODEC).copyOnDeath().build());
    /** 探索の記録(発見地点・洞窟の宝の時刻。P4)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.world.ExploreLog>> EXPLORE = ATTACHMENTS.register("explore",
            () -> AttachmentType.builder(() -> com.mmmo.world.ExploreLog.NEW).serialize(com.mmmo.world.ExploreLog.CODEC).copyOnDeath().build());
    /** 闘技場の記録(勝ち負けと、その日に受け取った印。P4)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.arena.ArenaLog>> ARENA = ATTACHMENTS.register("arena",
            () -> AttachmentType.builder(() -> com.mmmo.arena.ArenaLog.NEW).serialize(com.mmmo.arena.ArenaLog.CODEC).copyOnDeath().build());
    /** シルヴァラの精霊の加護を最後に受けたゲーム内の時刻(tick。まだなら TownServices.NEVER)。economy/TownServices.bless。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> SPIRIT_BLESS = ATTACHMENTS.register("spirit_bless",
            () -> AttachmentType.builder(() -> com.mmmo.economy.TownServices.NEVER).serialize(com.mojang.serialization.Codec.LONG).copyOnDeath().build());
    /** 生産の熟練(系統ごとの経験。P4)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.craft.CraftLog>> CRAFT = ATTACHMENTS.register("craft",
            () -> AttachmentType.builder(() -> com.mmmo.craft.CraftLog.NEW).serialize(com.mmmo.craft.CraftLog.CODEC).copyOnDeath().build());
    /** ワイバーンの記録(レイドの角笛・強化の段。2026-11-22)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.mount.WyvernLog>> WYVERN = ATTACHMENTS.register("wyvern",
            () -> AttachmentType.builder(() -> com.mmmo.mount.WyvernLog.NEW).serialize(com.mmmo.mount.WyvernLog.CODEC).copyOnDeath().build());
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Wallet>> WALLET = ATTACHMENTS.register("wallet",
            () -> AttachmentType.builder(() -> Wallet.NEW).serialize(Wallet.CODEC).copyOnDeath().build());
    /** カジノのコイン(casino/CasinoData。死んでも残る。2026-11-21)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.casino.CasinoData>> CASINO = ATTACHMENTS.register("casino",
            () -> AttachmentType.builder(() -> com.mmmo.casino.CasinoData.NEW).serialize(com.mmmo.casino.CasinoData.CODEC).copyOnDeath().build());

    /** デザリア(名前・願い・形態・進化で選んだ物・行動の集計。P2c)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.desaria.DesariaData>> DESARIA = ATTACHMENTS.register("desaria",
            () -> AttachmentType.builder(() -> com.mmmo.desaria.DesariaData.NEW).serialize(com.mmmo.desaria.DesariaData.CODEC).copyOnDeath().build());

    /** 倉庫(個人の保管 54 枠)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Storage>> STORAGE = ATTACHMENTS.register("storage",
            () -> AttachmentType.builder(Storage::new).serialize(Storage.SERIALIZER).copyOnDeath().build());

    /** 倉庫の買い足した頁(2 頁目から。2026-11-15)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.economy.StoragePages>> STORAGE_PAGES = ATTACHMENTS.register("storage_pages",
            () -> AttachmentType.builder(com.mmmo.economy.StoragePages::new).serialize(com.mmmo.economy.StoragePages.SERIALIZER).copyOnDeath().build());

    /** 素材倉庫(2026-11-15)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.economy.MaterialBank>> MATERIAL_BANK = ATTACHMENTS.register("material_bank",
            () -> AttachmentType.builder(() -> com.mmmo.economy.MaterialBank.NEW).serialize(com.mmmo.economy.MaterialBank.CODEC).copyOnDeath().build());

    /** プレイヤーの戦闘の記録(必殺ゲージ)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<SkillState>> SKILL_STATE = ATTACHMENTS.register("skill_state",
            () -> AttachmentType.builder(() -> SkillState.NEW).serialize(SkillState.CODEC).copyOnDeath().build());

    /** 冒険者ギルドの記録(ランク・貢献点・受けた依頼。guild/GuildData)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.guild.GuildData>> GUILD = ATTACHMENTS.register("guild",
            () -> AttachmentType.builder(() -> com.mmmo.guild.GuildData.NEW).serialize(com.mmmo.guild.GuildData.CODEC).copyOnDeath().build());

    /** 食事の記録(直近の料理の栄養・今の効き目。craft/MealLog)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.craft.MealLog>> MEALS = ATTACHMENTS.register("meals",
            () -> AttachmentType.builder(() -> com.mmmo.craft.MealLog.NEW).serialize(com.mmmo.craft.MealLog.CODEC).copyOnDeath().build());

    /** 奇行スキルの記録(行動の数・覚えた物。quirk/QuirkLog)。 */
    /** パッシブ(覚えた物・付けた物・隠れスキルの数。passive/Passives。2026-11-16)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.passive.PassiveLog>> PASSIVES = ATTACHMENTS.register("passives",
            () -> AttachmentType.builder(() -> com.mmmo.passive.PassiveLog.NEW).serialize(com.mmmo.passive.PassiveLog.CODEC).copyOnDeath().build());

    /** スキルボード(キャラごと。2026-12-06)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.skillboard.BoardLog>> SKILL_BOARD = ATTACHMENTS.register("skill_board",
            () -> AttachmentType.builder(() -> com.mmmo.skillboard.BoardLog.NEW).serialize(com.mmmo.skillboard.BoardLog.CODEC).copyOnDeath().build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.quirk.QuirkLog>> QUIRKS = ATTACHMENTS.register("quirks",
            () -> AttachmentType.builder(() -> com.mmmo.quirk.QuirkLog.NEW).serialize(com.mmmo.quirk.QuirkLog.CODEC).copyOnDeath().build());
    /** 称号の記録(数え・手に入れた物・頭上に出す物。title/TitleLog。2026-11-25)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.title.TitleLog>> TITLES = ATTACHMENTS.register("titles",
            () -> AttachmentType.builder(() -> com.mmmo.title.TitleLog.NEW).serialize(com.mmmo.title.TitleLog.CODEC).copyOnDeath().build());

    /** 隠し依頼の数え(カードの連勝・宿に泊まった数・開けた神秘の宝箱の数。quest/Secrets)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.quest.Secrets.Data>> SECRETS = ATTACHMENTS.register("secrets",
            () -> AttachmentType.builder(() -> com.mmmo.quest.Secrets.Data.NEW).serialize(com.mmmo.quest.Secrets.Data.CODEC).copyOnDeath().build());

    /** 記念品(達成した物・勝ったカードの卓・闘技場の連勝。trophy/Trophies)。 */
    /** 釣りの記録(経験・釣った魚・一番大きな長さ。2026-11-17)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.fishing.FishLog>> FISHING = ATTACHMENTS.register("fishing",
            () -> AttachmentType.builder(() -> com.mmmo.fishing.FishLog.NEW).serialize(com.mmmo.fishing.FishLog.CODEC).copyOnDeath().build());
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.trophy.Trophies.Data>> TROPHIES = ATTACHMENTS.register("trophies",
            () -> AttachmentType.builder(() -> com.mmmo.trophy.Trophies.Data.NEW).serialize(com.mmmo.trophy.Trophies.Data.CODEC).copyOnDeath().build());

    /** 郵便(持ちきれない報酬。house/Mail)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.house.Mail.Data>> MAIL = ATTACHMENTS.register("mail",
            () -> AttachmentType.builder(() -> com.mmmo.house.Mail.Data.NEW).serialize(com.mmmo.house.Mail.Data.CODEC).copyOnDeath().build());

    /** 宿屋(復活の場所にした宿屋の主人と、休んでから起きている tick。economy/Inn)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.economy.Inn.Data>> INN = ATTACHMENTS.register("inn",
            () -> AttachmentType.builder(() -> com.mmmo.economy.Inn.Data.NEW).serialize(com.mmmo.economy.Inn.Data.CODEC).copyOnDeath().build());

    /** 開けた神秘の宝箱(「入れ替わりの番号:宝箱の名前」。今の入れ替わりの分だけ残す。world/HiddenChests)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<java.util.List<String>>> HIDDEN_CHESTS = ATTACHMENTS.register("hidden_chests",
            () -> AttachmentType.<java.util.List<String>>builder(() -> java.util.List.of()).serialize(com.mojang.serialization.Codec.STRING.listOf()).copyOnDeath().build());

    /** 倒した事のある敵(雑魚と精鋭の名前。攻城戦の傭兵として雇える。world/SiegeUnits。2026-12-09)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<java.util.List<String>>> HUNTED = ATTACHMENTS.register("hunted",
            () -> AttachmentType.<java.util.List<String>>builder(() -> java.util.List.of()).serialize(com.mojang.serialization.Codec.STRING.listOf()).copyOnDeath().build());

    /** 受けている恵みの名前(world/event の恵み。効果 mmmo:blessing の倍率を引く。死んだら残さない)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<String>> BLESSING = ATTACHMENTS.register("blessing",
            () -> AttachmentType.builder(() -> "").serialize(com.mojang.serialization.Codec.STRING).build());

    /** 自分の馬(毛色・育ちの点・世話の日。mount/MountData)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.mount.MountData>> MOUNT = ATTACHMENTS.register("mount",
            () -> AttachmentType.builder(() -> com.mmmo.mount.MountData.NEW).serialize(com.mmmo.mount.MountData.CODEC).copyOnDeath().build());

    /** NPC との親交(好感度・贈った日・頼まれ事。npc/AffinityLog)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.npc.AffinityLog>> AFFINITY = ATTACHMENTS.register("affinity",
            () -> AttachmentType.builder(() -> com.mmmo.npc.AffinityLog.NEW).serialize(com.mmmo.npc.AffinityLog.CODEC).copyOnDeath().build());

    /** プレイヤーの依頼の記録(quest/QuestLog)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<QuestLog>> QUESTS = ATTACHMENTS.register("quests",
            () -> AttachmentType.builder(() -> QuestLog.NEW).serialize(QuestLog.CODEC).copyOnDeath().build());

    /** 区画を作った地形の版(world/WorldMigration)。 */
    /** 最初の矢を渡したか(combat/shot/Arrows.starter。2026-11-22。死んでも残る)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> ARROW_KIT = ATTACHMENTS.register("arrow_kit",
            () -> AttachmentType.builder(() -> false).serialize(com.mojang.serialization.Codec.BOOL).copyOnDeath().build());
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Integer>> TERRAIN_VERSION = ATTACHMENTS.register("terrain_version",
            () -> AttachmentType.builder(() -> 0).serialize(com.mojang.serialization.Codec.INT).build());

    /** キャラの枠(依頼者の決定 2026-11-29: 2 枠。playerclass/Characters)。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.mmmo.playerclass.CharacterSlots>> CHARACTERS = ATTACHMENTS.register("characters",
            () -> AttachmentType.builder(() -> com.mmmo.playerclass.CharacterSlots.NEW).serialize(com.mmmo.playerclass.CharacterSlots.CODEC).copyOnDeath().build());

    private ModAttachments() {}
}
