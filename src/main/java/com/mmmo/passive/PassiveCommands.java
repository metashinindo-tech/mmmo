package com.mmmo.passive;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 確認用のコマンド(/mmmo の下。権限 2。依頼者の指示 2026-11-16: 確かめやすいように)。
 * <ul>
 *   <li>passive learn &lt;id|all&gt; / equip &lt;id&gt; / unequip &lt;id&gt; / clear / list / info &lt;id&gt; / count &lt;数える物&gt; &lt;数&gt; / state</li>
 *   <li>hp &lt;値&gt; / mana &lt;値&gt; / cooldown / gauge &lt;値&gt;</li>
 * </ul>
 */
public final class PassiveCommands {

    private PassiveCommands() {}

    private static final List<String> COUNTERS = List.of("dodge", "parry", "guard_hit", "hurt_low", "skill_lowmana", "skill_lowhp", "craft_star3",
            "kill_oneshot", "kill_airborne", "kill_boss_full", "kill_underground", "kill_surrounded", "kill_far", "kill_behind", "kill_status", "kill_elite",
            "kill_lowself", "kill_skill", "kill_weapon_sword", "kill_weapon_dagger", "kill_weapon_spear", "kill_weapon_bow", "kill_weapon_staff");

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> ids(CommandContext<CommandSourceStack> ctx,
            com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggest(Passives.DEFS.all().keySet().stream().map(ResourceLocation::getPath), b);
    }

    private static Component name(String id) {
        return id.startsWith(Passives.QUIRK) ? Component.translatable("quirk.mmmo." + id.substring(Passives.QUIRK.length())) : Component.translatable(PassiveDef.nameKey(id));
    }

    private static int result(CommandSourceStack src, String id, Passives.Result r) {
        src.sendSuccess(() -> Component.translatable("commands.mmmo.passive.result", name(id), r.name().toLowerCase(Locale.ROOT)), false);
        return r == Passives.Result.OK ? 1 : 0;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> passive() {
        return Commands.literal("passive")
                .then(Commands.literal("learn").then(Commands.argument("id", StringArgumentType.word()).suggests(PassiveCommands::ids).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    String id = StringArgumentType.getString(ctx, "id");
                    if (!"all".equals(id)) return result(ctx.getSource(), id, Passives.learn(p, id));
                    for (ResourceLocation k : Passives.DEFS.all().keySet()) Passives.learn(p, k.getPath());
                    return list(ctx);
                })))
                .then(Commands.literal("equip").then(Commands.argument("id", StringArgumentType.word()).suggests(PassiveCommands::ids).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    String id = StringArgumentType.getString(ctx, "id");
                    if (Passives.log(p).on(id)) return result(ctx.getSource(), id, Passives.Result.ALREADY);
                    if (!Passives.log(p).has(id)) Passives.learn(p, id);
                    return result(ctx.getSource(), id, Passives.toggle(p, id, true));   // 枠の数は見ない
                })))
                .then(Commands.literal("unequip").then(Commands.argument("id", StringArgumentType.word()).suggests(PassiveCommands::ids).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    String id = StringArgumentType.getString(ctx, "id");
                    if (!Passives.log(p).on(id)) return result(ctx.getSource(), id, Passives.Result.NOT_LEARNED);
                    return result(ctx.getSource(), id, Passives.toggle(p, id));
                })))
                .then(Commands.literal("clear").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    p.setData(com.mmmo.core.registry.ModAttachments.PASSIVES, PassiveLog.NEW);
                    com.mmmo.playerclass.Progression.applyStats(p, false);
                    Passives.sync(p);
                    ctx.getSource().sendSuccess(() -> Component.translatable("commands.mmmo.passive.cleared"), false);
                    return 1;
                }))
                .then(Commands.literal("list").executes(PassiveCommands::list))
                .then(Commands.literal("info").then(Commands.argument("id", StringArgumentType.word()).suggests(PassiveCommands::ids).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    String id = StringArgumentType.getString(ctx, "id");
                    PassiveDef d = Passives.def(id);
                    if (d == null) return result(ctx.getSource(), id, Passives.Result.UNKNOWN);
                    CommandSourceStack src = ctx.getSource();
                    src.sendSuccess(() -> Component.translatable("commands.mmmo.passive.info", name(id), Component.translatable("mmmo.passive.tier." + d.tier()),
                            Component.translatable(PassiveDef.descKey(id))), false);
                    if (!d.quest().isEmpty()) src.sendSuccess(() -> Component.translatable("commands.mmmo.passive.how_quest", Component.translatable("quest.mmmo." + d.quest())), false);
                    if (!d.counter().isEmpty())
                        src.sendSuccess(() -> Component.translatable("commands.mmmo.passive.how_count", d.counter(), Passives.log(p).count(d.counter()), d.need()), false);
                    return 1;
                })))
                .then(Commands.literal("count").then(Commands.argument("key", StringArgumentType.word()).suggests((ctx, b) -> SharedSuggestionProvider.suggest(COUNTERS, b))
                        .then(Commands.argument("amount", LongArgumentType.longArg(1)).executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            String key = StringArgumentType.getString(ctx, "key");
                            Passives.count(p, key, LongArgumentType.getLong(ctx, "amount"));
                            ctx.getSource().sendSuccess(() -> Component.translatable("commands.mmmo.passive.counted", key, Passives.log(p).count(key)), false);
                            return 1;
                        }))))
                .then(Commands.literal("state").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    MagicData m = MagicData.getPlayerMagicData(p);
                    int[] cd = new int[com.mmmo.skill.SkillRunner.ULTIMATE_SLOT];
                    for (int i = 0; i < cd.length; i++) cd[i] = (com.mmmo.skill.SkillRunner.cooldownLeft(p, i) + 19) / 20;
                    ctx.getSource().sendSuccess(() -> Component.translatable("commands.mmmo.passive.state",
                            String.format(Locale.ROOT, "%.1f / %.1f", p.getHealth(), p.getMaxHealth()),
                            String.format(Locale.ROOT, "%.0f / %.0f", m.getMana(), p.getAttributeValue(AttributeRegistry.MAX_MANA)),
                            String.format(Locale.ROOT, "%.0f", com.mmmo.skill.SkillRunner.gauge(p)),
                            java.util.Arrays.toString(cd),
                            String.format(Locale.ROOT, "%.3f", p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)),
                            String.format(Locale.ROOT, "%.2f", p.getAttributeValue(AttributeRegistry.MANA_REGEN)),
                            flag(Passives.tempOn(p, "streak_speed")), flag(Passives.tempOn(p, "empty_regen")), flag(Passives.invulnerable(p))), false);
                    return 1;
                }));
    }

    private static Component flag(boolean on) {
        return Component.translatable(on ? "commands.mmmo.passive.on" : "commands.mmmo.passive.off");
    }

    private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        PassiveLog log = Passives.log(p);
        List<Component> on = new ArrayList<>();
        for (String id : log.equipped()) on.add(name(id));
        MutableComponent names = Component.empty();
        for (int i = 0; i < on.size(); i++) names.append(i == 0 ? Component.empty() : Component.literal("・")).append(on.get(i));
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.mmmo.passive.list", log.learned().size(), names), false);
        return 1;
    }

    /** 体力を値にする(最大を超えない)。 */
    public static LiteralArgumentBuilder<CommandSourceStack> hp() {
        return Commands.literal("hp").then(Commands.argument("value", FloatArgumentType.floatArg(1)).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            p.setHealth(Math.min(p.getMaxHealth(), FloatArgumentType.getFloat(ctx, "value")));
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.mmmo.hp", String.format(Locale.ROOT, "%.1f", p.getHealth()), String.format(Locale.ROOT, "%.1f", p.getMaxHealth())), false);
            return 1;
        }));
    }

    /** マナを値にする。 */
    public static LiteralArgumentBuilder<CommandSourceStack> mana() {
        return Commands.literal("mana").then(Commands.argument("value", FloatArgumentType.floatArg(0)).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            MagicData m = MagicData.getPlayerMagicData(p);
            float max = (float) p.getAttributeValue(AttributeRegistry.MAX_MANA);
            m.setMana(Math.min(max, FloatArgumentType.getFloat(ctx, "value")));
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new io.redspace.ironsspellbooks.network.SyncManaPacket(m));
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.mmmo.mana", String.format(Locale.ROOT, "%.0f", m.getMana()), String.format(Locale.ROOT, "%.0f", max)), false);
            return 1;
        }));
    }

    /** スキルの待ち時間を全部消す。 */
    public static LiteralArgumentBuilder<CommandSourceStack> cooldown() {
        return Commands.literal("cooldown").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            com.mmmo.skill.SkillRunner.clearCooldowns(p);
            com.mmmo.skill.SkillRunner.sync(p);
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.mmmo.cooldown"), false);
            return 1;
        });
    }

    /** 必殺のゲージを値にする(0〜100)。 */
    public static LiteralArgumentBuilder<CommandSourceStack> gauge() {
        return Commands.literal("gauge").then(Commands.argument("value", FloatArgumentType.floatArg(0, com.mmmo.skill.SkillRunner.GAUGE_MAX)).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            com.mmmo.skill.SkillRunner.setGauge(p, FloatArgumentType.getFloat(ctx, "value"));
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.mmmo.gauge", String.format(Locale.ROOT, "%.0f", com.mmmo.skill.SkillRunner.gauge(p))), false);
            return 1;
        }));
    }
}
