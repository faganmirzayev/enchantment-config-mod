package net.fagan.enchantmentconfig.mixin;

import java.util.List;
import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;

import net.fagan.enchantmentconfig.apply.AcquisitionTagFilter;

/**
 * {@code wrapTags} is the last step of both server-side tag paths: the initial registry load
 * ({@code loadTagsForRegistry}) and data-pack reloads ({@code loadPendingTags}).
 */
@Mixin(TagLoader.class)
abstract class TagLoaderMixin {
	@ModifyReturnValue(method = "wrapTags", at = @At("RETURN"))
	private static <T> Map<TagKey<T>, List<Holder<T>>> enchanmentconfig$filterDisabled(
			Map<TagKey<T>, List<Holder<T>>> tags, ResourceKey<? extends Registry<T>> registryKey) {
		return AcquisitionTagFilter.filter(registryKey, tags);
	}
}
