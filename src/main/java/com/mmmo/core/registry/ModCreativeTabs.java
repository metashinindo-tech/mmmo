package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** クリエイティブタブ。ModItems に登録した物を全部、登録順に並べる(一覧を二重に持たない)。アイテムが無い間は表示されない。 */
public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Mmmo.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mmmo.main"))
            .icon(() -> ModItems.ITEMS.getEntries().stream().findFirst().map(h -> new ItemStack(h.get())).orElseGet(() -> new ItemStack(Items.IRON_SWORD)))
            .displayItems((params, out) -> ModItems.ITEMS.getEntries().forEach(h -> out.accept(h.get())))
            .build());

    /** スキルブックだけのタブ(依頼者の指示 2026-11-22): 全部のスキルの本を、スキルの ID の順に並べる。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> SKILL_BOOKS = TABS.register("skill_books", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mmmo.skill_books"))
            .icon(() -> new ItemStack(ModItems.SKILL_BOOK.get()))
            .withTabsBefore(MAIN.getKey())
            .displayItems((params, out) -> skillBookIds().forEach(id -> out.accept(com.mmmo.skill.SkillBookItem.of(id))))
            .build());

    /**
     * 本にするスキルの ID(名前の順)。読み込んだスキルの表と、MOD の jar の data/mmmo/rpg/skills/ のファイル名を合わせる
     * (クライアントはサーバーのデータを受け取らないので、サーバーに繋いだ時も jar のファイルから全部並ぶように)。
     */
    public static List<String> skillBookIds() {
        Set<String> ids = new TreeSet<>();
        com.mmmo.skill.SkillDefs.LOADER.all().keySet().forEach(id -> ids.add(id.getPath()));
        var file = ModList.get().getModFileById(Mmmo.MOD_ID);
        if (file != null) {
            Path dir = file.getFile().findResource("data", Mmmo.MOD_ID, "rpg", "skills");
            if (Files.isDirectory(dir)) {
                try (Stream<Path> files = Files.list(dir)) {
                    files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json")).forEach(n -> ids.add(n.substring(0, n.length() - ".json".length())));
                } catch (IOException e) {
                    Mmmo.LOGGER.warn("スキルの一覧を読めない: {}", e.toString());
                }
            }
        }
        return new ArrayList<>(ids);
    }

    private ModCreativeTabs() {}
}
