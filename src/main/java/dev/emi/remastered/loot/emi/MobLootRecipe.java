package dev.emi.remastered.loot.emi;

import dev.emi.remastered.loot.util.LText;
import dev.emi.remastered.loot.LootSettings;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.emi.remastered.info.search.SourceLabels;
import dev.emi.remastered.info.search.SourceText;
import dev.emi.remastered.loot.EMILoot;
import dev.emi.remastered.loot.client.ClientBuiltPool;
import dev.emi.remastered.loot.client.ClientMobLootTable;
import dev.emi.remastered.loot.client.ClientResourceData;
import dev.emi.remastered.loot.util.*;
import dev.emi.remastered.loot.util.stack.EntityEmiStack;
import dev.emi.remastered.loot.util.stack.MobLootEmiStack;
import dev.emi.remastered.mobs.emi.MobEmiStack;
import dev.emi.remastered.module.Modules;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Pair;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

public class MobLootRecipe implements EmiRecipe, SourceLabels {

    //private final static Map<EntityType<?>, Integer> needsElevating;
    private static final Identifier ARROW_ID = Identifier.of(EMILoot.MOD_ID, "textures/gui/downturn_arrow.png");

    public MobLootRecipe(MobLootRecipeData data) {
        this.lootId = data.loot.id;

        inputStack = data.entityStack;

        List<EmiStack> list = new ArrayList<>();
        data.loot.builtItems.forEach((builtPool)-> {
                builtPool.stacks().forEach(cs -> {
                    list.addAll(cs.getStacks());
                });
                try {
                    addWidgetBuilders(builtPool, false);
                } catch (Throwable e) {
                    EMILoot.LOGGER.error("Error encountered while preparing layout for mob recipe {}, display may be incomplete.", data.loot.id);
                    EMILoot.LOGGER.error("Thrown error:", e);
                }
            }
        );
        outputStacks = list;

        this.egg = data.spawnEggItem != null ? EmiStack.of(data.spawnEggItem) : null;
        // the mob stack of the mobs module is an input too: a mob whose spawn egg is not in the index is found through it
        this.mobStack = data.type != null && Modules.MOBS.isEnabled() ? MobEmiStack.of(data.type) : EmiStack.EMPTY;
        this.lootStack = new MobLootEmiStack(lootId);
        this.name = data.name;
        this.type = data.type;
    }

    private final Identifier lootId;
    private final EmiStack inputStack;
    private final EmiStack mobStack;
    private final List<EmiStack> outputStacks;
    private final TrimmedTitle name;
    private final EntityType<?> type;
    @Nullable
    private final EmiStack egg;
    private final MobLootEmiStack lootStack;
    private final List<WidgetRowBuilder> rowBuilderList = new ArrayList<>();

    private void addWidgetBuilders(ClientBuiltPool newPool, boolean recursive) {
        if (recursive || rowBuilderList.isEmpty()) {
            rowBuilderList.add(new WidgetRowBuilder(154));
        }
        for (WidgetRowBuilder builder : rowBuilderList) {
            if (builder.canAddPool(newPool)) {
                builder.addAndTrim(newPool);
                return;
            }
        }
        Optional<ClientBuiltPool> opt = rowBuilderList.get(rowBuilderList.size() - 1).addAndTrim(newPool);
        if (opt.isEmpty()) return;
        addWidgetBuilders(opt.get(), true);
    }

    private volatile List<String> searchLabels;

    /** Source search ({@code ~}): the mob's name and the loot table id. */
    @Override
    public List<String> sourceLabels() {
        List<String> labels = searchLabels;
        if (labels == null) {
            labels = new ArrayList<>();
            labels.add(lootId.getPath());
            labels.add(SourceText.spaced(lootId.getPath()));
            if (type != null) {
                labels.add(type.getName().getString());
                labels.add(Registries.ENTITY_TYPE.getId(type).getPath());
            }
            labels = List.copyOf(labels);
            searchLabels = labels;
        }
        return labels;
    }

    /** Every pool the recipe shows, for the Item Info sections. */
    public List<ClientBuiltPool> getPools() {
        List<ClientBuiltPool> pools = new ArrayList<>();
        for (WidgetRowBuilder builder : rowBuilderList) {
            pools.addAll(builder.getPoolList());
        }
        return pools;
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return LootEmiRegistration.MOB_CATEGORY;
    }

    @Override
    public @Nullable Identifier getId() {
        return Identifier.of(EMILoot.MOD_ID, "/" + getCategory().id.getPath() + "/" + lootId.getNamespace() + "/" + lootId.getPath());
    }

    @Override
    public List<EmiIngredient> getInputs() {
        if (egg != null) {
            return mobStack.isEmpty() ? List.of(egg) : List.of(egg, mobStack);
        }
        return mobStack.isEmpty() ? Collections.emptyList() : List.of(mobStack);
    }

    @Override
    public List<EmiIngredient> getCatalysts() {
                    return EmiRecipe.super.getCatalysts();
                }

    @Override
    public List<EmiStack> getOutputs() {
        return outputStacks;
    }

    @Override
    public int getDisplayWidth() {
        return LootSettings.isTooltipStyle() ? 144 : 154;
    }

    @Override
    public int getDisplayHeight() {
        if (LootSettings.isTooltipStyle()) {
            int stacks = outputStacks.size();
            if (stacks <= 4) {
                return 29;
            } else {
                if (EMILoot.Type.MOB.isCompact()) {
                    int ingredients = 0;
                    for (WidgetRowBuilder builder: rowBuilderList) {
                        ingredients += builder.ingredientCount();
                    }
                    if (ingredients <= 4) {
                        return 29;
                    } else {
                        return 29 + 18 * (((ingredients - 5) / 8) + 1);
                    }
                } else {
                    return 29 + 18 * (((stacks - 5) / 8) + 1);
                }
            }
        } else {
            if (rowBuilderList.size() > 1 || rowBuilderList.get(0).getWidth() > 94) {
                return 28 + 23 + 29 * (rowBuilderList.size() - 1);
            } else {
                return 34;
            }
        }
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        int x = 0;
        int y = 0;
        //draw the mob
        if (!ClientResourceData.MOB_OFFSETS.containsKey(type)) {
            widgets.addSlot(inputStack, x, y).large(true);
        } else {
            int offset = ClientResourceData.MOB_OFFSETS.getOrDefault(type, 0);
            widgets.addTexture(EmiTexture.LARGE_SLOT, x, y);
            widgets.addDrawable(x, y, 16, 16, (matrices, mx, my, delta) -> inputStack.render(matrices, 5, 6 + offset, delta));
            widgets.addTooltip(inputStack.getTooltip(), x, y, 24, 24);
        }

        //draw the name, moved over if the spawn egg is available
        if (egg == null) {
            widgets.addText(name.title(), 30, 0, 0x404040, false);
            if (name.trimmed()) {
                widgets.addTooltipText(List.of(name.rawTitle()), 30, 0, LootSettings.isTooltipStyle() ? 108 : 118, 10);
            }
        } else {
            widgets.addText(name.title(), 49, 0, 0x404040, false);
            if (name.trimmed()) {
                widgets.addTooltipText(List.of(name.rawTitle()), 30, 0, LootSettings.isTooltipStyle() ? 89 : 99, 10);
            }
            widgets.addSlot(egg, 28, 0);
        }

        //draw the items
        if (LootSettings.isTooltipStyle()) {
            if (egg == null) {
                widgets.addTexture(new EmiTexture(ARROW_ID, 0, 16, 28, 15, 28, 15, 64, 32), 30, 10);
            } else {
                widgets.addTexture(new EmiTexture(ARROW_ID, 32, 16, 28, 15, 28, 15, 64, 32), 28, 15);
            }
            List<ConditionalStack> stacks = (outputStacks.size() <= 4 || !EMILoot.Type.MOB.isCompact())
                    ?
                rowBuilderList.stream().map(WidgetRowBuilder::stacks).collect(ArrayList::new, ArrayList::addAll, ArrayList::addAll)
                    :
                rowBuilderList.stream().map(WidgetRowBuilder::ingredients).collect(ArrayList::new, ArrayList::addAll, ArrayList::addAll);
            int i = 4;
            int j = 0;
            for (ConditionalStack stack: stacks) {
                SlotWidget widget = widgets.addSlot(stack.getIngredient(), i * 18, 11 + (18 * j));
                widget.appendTooltip(RollsText.of(stack.weight(), LootSettings.chanceDecimalPlaces()).formatted(Formatting.GRAY));
                if (LootSettings.showConditionsInTooltip()) {
                    for (Pair<Integer, Text> pair : stack.conditions()) {
                        for (Text line : ConditionIcons.tooltipLines(pair)) {
                            widget.appendTooltip(line);
                        }
                    }
                }
                ++i;
                if (i > 7) {
                    i = 0;
                    ++j;
                }
            }
        } else {
            if (rowBuilderList.size() == 1 && rowBuilderList.get(0).getWidth() <= 94) {
                if (egg == null) {
                    widgets.addTexture(new EmiTexture(ARROW_ID, 0, 16, 27, 15, 27, 15, 64, 32), 30, 10);
                } else {
                    widgets.addTexture(new EmiTexture(ARROW_ID, 32, 16, 28, 15, 28, 15, 64, 32), 28, 15);
                }
                x = 60;
                y = 11;
                WidgetRowBuilder builder = rowBuilderList.get(0);
                for (ClientBuiltPool pool: builder.getPoolList()) {
                    IconGroupEmiWidget widget = new IconGroupEmiWidget(x, y, pool, this);
                    widgets.add(widget);
                    x += widget.getWidth() + 6;
                }
            } else {
                if (egg == null) {
                    widgets.addTexture(new EmiTexture(ARROW_ID, 0, 0, 39, 15, 39, 15, 64, 32), 30, 10);
                } else {
                    widgets.addTexture(new EmiTexture(ARROW_ID, 0, 0, 39, 15, 39, 15, 64, 32), 49, 10);
                }
                y += 28;
                for (WidgetRowBuilder builder: rowBuilderList) {
                    for (ClientBuiltPool pool: builder.getPoolList()) {
                        IconGroupEmiWidget widget = new IconGroupEmiWidget(x, y, pool, this);
                        widgets.add(widget);
                        x += widget.getWidth() + 6;
                    }
                    y += 29;
                    x = 0;
                }
            }
        }

    }

    //may revisit later
    @Override
    public boolean supportsRecipeTree() {
        return false;
    }

    @Override
    public boolean hideCraftable() {
        return EmiRecipe.super.hideCraftable();
    }

    /**
     * @param type        the mob, null if no entity of it could be made
     * @param entityStack the mob as drawn; it does not keep the entity it was measured with (see {@link EntityEmiStack})
     */
    public record MobLootRecipeData(ClientMobLootTable loot, SpawnEggItem spawnEggItem, @Nullable EntityType<?> type, EmiStack entityStack, TrimmedTitle name) {

        public static MobLootRecipeData of(ClientMobLootTable loot) {
            loot.build(MinecraftClient.getInstance().world, Blocks.AIR);
            Identifier mobId = loot.mobId;
            EntityType<?> type = Registries.ENTITY_TYPE.get(mobId);
            SpawnEggItem eggItem = SpawnEggItem.forEntity(type);
            MinecraftClient client = MinecraftClient.getInstance();
            DyeColor sheepColor = Objects.equals(loot.color, "") ? null : DyeColor.byName(loot.color, DyeColor.WHITE);
            // done to this entity and again to each one made later for drawing
            Consumer<Entity> setup = e -> {
                if (e instanceof SlimeEntity slime) {
                    // resize first so the bounding box used for the scale below is the one that gets rendered
                    slime.setSize(5, false);
                }
                if (sheepColor != null && e instanceof SheepEntity sheep) {
                    sheep.setColor(sheepColor);
                }
            };
            Entity entity = null;
            try {
                 entity = type.create(client.world);
            } catch (Exception e) {
                EMILoot.LOGGER.error("Encountered critical exception trying to initialize entity of type: " + type.getName().getString(), e);
            }
            Text rawTitle;
            double scale = 0.125;
            if (entity != null) {
                setup.accept(entity);
                Box box = entity.getBoundingBox();
                double len = box.getAverageSideLength();
                if (len > 1.05) {
                    len = (len + Math.sqrt(len))/2.0;
                }
                if (entity instanceof SheepEntity && sheepColor != null) {
                    MutableText colorName = LText.translatable("color.minecraft." + sheepColor.getName());
                    rawTitle = LText.translatable("emi_loot.color_name", colorName, entity.getName());

                } else {
                    rawTitle = entity.getName();
                }
                scale = 1.05 / len * 8.0;
                if (ClientResourceData.MOB_SCALES.containsKey(type)) {
                    scale *= ClientResourceData.MOB_SCALES.getOrDefault(type, 1.0f);
                }
            } else {
                rawTitle = LText.translatable("emi_loot.missing_entity");
            }
            TrimmedTitle name = TrimmedTitle.of(rawTitle, (LootSettings.isTooltipStyle() ? 138 : 158) - ((eggItem != null) ? 49 : 30));
            EmiStack entityStack = entity != null ? EntityEmiStack.ofScaled(entity, setup, scale) : EmiStack.EMPTY;
            return new MobLootRecipeData(loot, eggItem, entity != null ? entity.getType() : null, entityStack, name);
        }

    }
}