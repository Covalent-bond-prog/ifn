package com.covalent.ifn.item;

import com.covalent.ifn.IfnMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.SimpleTier;

import java.util.ArrayList;
import java.util.List;

public final class ComputerNetworksItem extends SwordItem {
    private static final String BOOK = "book.ifn.computer_networks.";
    private static final int CONTENTS_PAGE = 2;
    private static final int CHAPTERS = 12;
    private static final int PAGES_PER_CHAPTER = 8;
    public static final ResourceKey<Enchantment> LINK_STORM = enchantment("link_storm");
    public static final ResourceKey<Enchantment> BROADCAST = enchantment("broadcast_domain");
    public static final ResourceKey<Enchantment> WEIGHT = enchantment("weight_of_knowledge");
    private static final SimpleTier BINDING = new SimpleTier(BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
            12500, 8, 3, 10, () -> Ingredient.of(Items.BOOK));

    private static ResourceKey<Enchantment> enchantment(String name) {
        return ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, name));
    }

    public ComputerNetworksItem() {
        super(BINDING, new Properties().attributes(createAttributes(BINDING, 3, -3.0F))
                .component(DataComponents.WRITTEN_BOOK_CONTENT, textbook()));
    }

    private static Component link(String key, int page) {
        return Component.translatable(BOOK + key).withStyle(style -> style.withColor(ChatFormatting.DARK_BLUE)
                .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.CHANGE_PAGE, Integer.toString(page))));
    }

    private static WrittenBookContent textbook() {
        List<Filterable<Component>> pages = new ArrayList<>();
        pages.add(Filterable.passThrough(Component.empty()
                .append(Component.translatable(BOOK + "cover").withStyle(ChatFormatting.DARK_RED))
                .append("\n\n").append(Component.translatable(BOOK + "loan"))
                .append("\n\n").append(link("contents", CONTENTS_PAGE))));

        var contents = Component.empty().append(Component.translatable(BOOK + "contents").withStyle(ChatFormatting.DARK_RED));
        for (int chapter = 1; chapter <= CHAPTERS; chapter++) {
            int firstPage = CONTENTS_PAGE + 1 + (chapter - 1) * PAGES_PER_CHAPTER;
            contents.append("\n" + firstPage + "  ").append(link("chapter." + chapter, firstPage));
        }
        int references = CONTENTS_PAGE + CHAPTERS * PAGES_PER_CHAPTER + 1;
        contents.append("\n" + references + "  ").append(link("page." + references + ".title", references));
        pages.add(Filterable.passThrough(contents));
        for (int page = CONTENTS_PAGE + 1; page <= references + 1; page++) {
            String key = "page." + page;
            pages.add(Filterable.passThrough(Component.empty().append(link(key + ".title", CONTENTS_PAGE))
                    .append("\n\n").append(Component.translatable(BOOK + key))));
        }
        return new WrittenBookContent(Filterable.passThrough("Computer Networks"), "IFN Factory Library", 0,
                List.copyOf(pages), true);
    }

    public ItemStack edition(HolderLookup.Provider registries, boolean complete) {
        ItemStack book = new ItemStack(this);
        var enchants = registries.lookupOrThrow(Registries.ENCHANTMENT);
        book.enchant(enchants.getOrThrow(Enchantments.SHARPNESS), 10);
        book.enchant(enchants.getOrThrow(Enchantments.LOOTING), 3);
        book.enchant(enchants.getOrThrow(LINK_STORM), 10);
        if (complete) {
            for (var key : List.of(Enchantments.SMITE, Enchantments.BANE_OF_ARTHROPODS,
                    Enchantments.KNOCKBACK, Enchantments.FIRE_ASPECT, Enchantments.SWEEPING_EDGE,
                    Enchantments.UNBREAKING, Enchantments.DENSITY, Enchantments.BREACH,
                    Enchantments.WIND_BURST, BROADCAST, WEIGHT)) {
                var enchantment = enchants.getOrThrow(key);
                book.enchant(enchantment, enchantment.value().getMaxLevel());
            }
        }
        return book;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundOpenBookPacket(hand));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public float getAttackDamageBonus(Entity target, float damage, DamageSource source) {
        return Items.MACE.getAttackDamageBonus(target, damage, source);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return Items.MACE.hurtEnemy(stack, target, attacker);
    }

    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        Items.MACE.postHurtEnemy(stack, target, attacker);
    }

    @Override
    public boolean canDisableShield(ItemStack stack, ItemStack shield, LivingEntity entity, LivingEntity attacker) {
        return true;
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return !enchantment.is(Enchantments.MENDING) && super.supportsEnchantment(stack, enchantment);
    }

    @Override
    public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> enchantment) {
        return stack.getEnchantments().getLevel(enchantment) == 0 && super.isPrimaryItemFor(stack, enchantment);
    }

    public static boolean isFirstEdition(ItemStack stack) {
        return stack.getItem() instanceof ComputerNetworksItem && stack.getEnchantments().keySet().stream()
                .allMatch(key -> key.is(Enchantments.SHARPNESS) || key.is(Enchantments.LOOTING) || key.is(LINK_STORM));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("book.ifn.computer_networks.author").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("book.ifn.computer_networks.read").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("book.ifn.computer_networks.priceless").withStyle(ChatFormatting.DARK_GRAY));
    }
}
