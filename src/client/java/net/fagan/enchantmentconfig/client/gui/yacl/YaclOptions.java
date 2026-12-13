package net.fagan.enchantmentconfig.client.gui.yacl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.isxander.yacl3.api.Binding;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.BooleanControllerBuilder;
import dev.isxander.yacl3.api.controller.DoubleFieldControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerFieldControllerBuilder;
import dev.isxander.yacl3.gui.YACLScreen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.client.gui.ConfigCommandSender;
import net.fagan.enchantmentconfig.client.gui.GuiText;
import net.fagan.enchantmentconfig.client.gui.Sharing;
import net.fagan.enchantmentconfig.config.BalanceWarnings;

/**
 * Builders shared by the YACL screens. Every option reads the synced config and, on save, sends a
 * command only if the value differs from what the server currently has. Options are greyed out for
 * players who may not edit.
 */
final class YaclOptions {
	/** YACL screens that already rebuild on sync; weak so closed screens are not kept. */
	private static final Set<YACLScreen> WATCHED = Collections.newSetFromMap(new WeakHashMap<>());

	private YaclOptions() { }

	/**
	 * A tooltip: what the setting does, its default next to its current server value, any notes, and
	 * the balance warnings that concern {@code target} (an option key as {@link BalanceWarnings} names it).
	 */
	static OptionDescription describe(Component what, Object defaultValue, Object current, String target, Component... notes) {
		List<Component> lines = new ArrayList<>();
		lines.add(what);
		lines.add(Component.empty());
		MutableComponent values = GuiText.t("option.default").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(String.valueOf(defaultValue)).withStyle(ChatFormatting.WHITE))
				.append(GuiText.t("option.current").withStyle(ChatFormatting.GRAY))
				.append(Component.literal(String.valueOf(current)).withStyle(Objects.equals(defaultValue, current) ? ChatFormatting.WHITE : ChatFormatting.GOLD));
		lines.add(values);
		for (Component note : notes) {
			lines.add(note.copy().withStyle(ChatFormatting.YELLOW));
		}
		for (BalanceWarnings.Warning warning : Sharing.currentWarnings()) {
			if (warning.targets().contains(target)) {
				lines.add(GuiText.t("option.warning", warning.message()).withStyle(ChatFormatting.GOLD));
			}
		}
		if (!ConfigCommandSender.canEdit()) {
			lines.add(GuiText.t("option.read_only").withStyle(ChatFormatting.RED));
		}
		return OptionDescription.of(lines.toArray(Component[]::new));
	}

	/** Whether any balance warning concerns {@code target}; such options get a marker in their name. */
	static Component name(Component name, String target) {
		boolean warned = Sharing.currentWarnings().stream().anyMatch(w -> w.targets().contains(target));
		return warned ? name.copy().append(Component.literal(" \u26A0").withStyle(ChatFormatting.GOLD)) : name;
	}

	static Option<Boolean> bool(Component name, OptionDescription description, boolean defaultValue, Supplier<Boolean> current, Consumer<Boolean> send) {
		return Option.<Boolean>createBuilder()
				.name(name)
				.description(description)
				.binding(binding(defaultValue, current, send))
				.controller(option -> BooleanControllerBuilder.create(option).coloured(true))
				.available(ConfigCommandSender.canEdit())
				.build();
	}

	static Option<Integer> integer(Component name, OptionDescription description, int min, int max, int defaultValue, Supplier<Integer> current, Consumer<Integer> send) {
		return Option.<Integer>createBuilder()
				.name(name)
				.description(description)
				.binding(binding(defaultValue, current, send))
				.controller(option -> IntegerFieldControllerBuilder.create(option).range(min, max))
				.available(ConfigCommandSender.canEdit())
				.build();
	}

	static Option<Double> decimal(Component name, OptionDescription description, double min, double max, double defaultValue, Supplier<Double> current, Consumer<Double> send) {
		return Option.<Double>createBuilder()
				.name(name)
				.description(description)
				.binding(binding(defaultValue, current, send))
				.controller(option -> DoubleFieldControllerBuilder.create(option).range(min, max))
				.available(ConfigCommandSender.canEdit())
				.build();
	}

	/**
	 * Binds an option to the synced config. YACL calls every setter on save; only real changes become
	 * commands. Until the server's answer arrives (and the screen is rebuilt from it), the getter
	 * reports the value just sent, as YACL expects a setter to take effect at once. If the server
	 * refuses it, the refusal shows in chat and the next rebuild shows the server's value again.
	 */
	static <T> Binding<T> binding(T defaultValue, Supplier<T> current, Consumer<T> send) {
		AtomicReference<T> sent = new AtomicReference<>();
		return Binding.generic(defaultValue, () -> {
			T value = sent.get();
			return value != null ? value : current.get();
		}, value -> {
			if (!Objects.equals(value, current.get())) {
				sent.set(value);
				send.accept(value);
			}
		});
	}

	/**
	 * Builds the screen and rebuilds it whenever the server sends a new config (the reply to our own
	 * commands, or another op's edit), unless the player has unsaved changes on it. YACL options
	 * show the bound value only when built, so rebuilding is how the screen shows the server's truth.
	 */
	static Screen liveScreen(Supplier<YetAnotherConfigLib.Builder> builder, Screen parent) {
		YetAnotherConfigLib.Builder config = builder.get();
		config.screenInit(screen -> watch(screen, () -> liveScreen(builder, parent)));
		return config.build().generateScreen(parent);
	}

	private static void watch(YACLScreen screen, Supplier<Screen> rebuild) {
		// screenInit runs again on every resize; one listener per screen is enough.
		if (WATCHED.contains(screen)) {
			return;
		}
		WATCHED.add(screen);
		ClientSyncedConfig.addListener(new Runnable() {
			@Override
			public void run() {
				Minecraft client = Minecraft.getInstance();
				if (client.gui.screen() != screen) {
					stop();
					return;
				}
				if (ClientSyncedConfig.status() == ClientSyncedConfig.Status.RECEIVED && !screen.pendingChanges()) {
					stop();
					client.gui.setScreen(rebuild.get());
				}
			}

			private void stop() {
				ClientSyncedConfig.removeListener(this);
				WATCHED.remove(screen);
			}
		});
	}

}
