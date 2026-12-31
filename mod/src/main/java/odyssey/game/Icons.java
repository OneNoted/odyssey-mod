package odyssey.game;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ResolvableProfile;
import odyssey.lookup.Catalogue.Icon;

final class Icons {
    private static final List<String> SKULLS = List.of("skeleton_skull", "wither_skeleton_skull", "zombie_head", "player_head", "creeper_head");
    private static final Map<Object, Picture> SMALL = new HashMap<>(), LARGE = new HashMap<>();
    private static final Map<Object, ItemStack> PLAIN = new HashMap<>();

    private Icons() {}

    static Picture small(Object icon) { return SMALL.computeIfAbsent(icon, key -> picture(key, false)); }
    static Picture large(Object icon) { return LARGE.computeIfAbsent(icon, key -> picture(key, true)); }

    private static Picture picture(Object key, boolean large) { return picture(stack(key), large); }

    static Picture picture(ItemStack stack, boolean large) {
        Picture asked = new Picture(stack, large);
        return asked.sane() ? asked : new Picture(new ItemStack(Items.ITEM_FRAME), large);
    }

    static ItemStack plain(Object icon) {
        return PLAIN.computeIfAbsent(icon, key -> {
            ItemStack stack = stack(key);
            return new Picture(stack, false).sane() ? stack : new ItemStack(Items.ITEM_FRAME);
        });
    }

    static ItemStack stack(Object key) { return key instanceof Icon icon ? make(icon) : new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse((String) key)).orElse(Items.PAPER)); }

    static void forget() {
        Tips.forget();
        SMALL.clear();
        LARGE.clear();
        PLAIN.clear();
    }

    private static ItemStack make(Icon icon) {
        if (!icon.skin().isEmpty()) return head(icon.skin());
        Identifier name = Identifier.tryParse(icon.item().endsWith(":skull_item") && icon.model() < SKULLS.size() ? SKULLS.get(icon.model()) : icon.item());
        ItemStack stack = new ItemStack(name == null ? Items.PAPER : BuiltInRegistries.ITEM.getOptional(name).orElse(Items.PAPER));
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) icon.model()), List.of(), icon.select().isEmpty() ? List.of() : List.of(icon.select()), List.of()));
        return stack;
    }

    private static ItemStack head(String skin) {
        String texture = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + skin + "\"}}}";
        Property property = new Property("textures", Base64.getEncoder().encodeToString(texture.getBytes(StandardCharsets.UTF_8)));
        ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
        stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(skin.getBytes(StandardCharsets.UTF_8)), "", new PropertyMap(ImmutableMultimap.of("textures", property)))));
        return stack;
    }
}
