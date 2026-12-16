package de.keckskruemmel.atmos.item;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class FirstAidKitItem extends Item {
	public static final float HEAL = 8f;
	public static final int COOLDOWN = 60;

	public FirstAidKitItem(Properties properties) {
		super(properties);
	}

	@Override
	public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(Level level, Player player, InteractionHand hand) {
		var stack = player.getItemInHand(hand);
		if (player.getHealth() >= player.getMaxHealth() && !player.hasEffect(MobEffects.POISON) && !player.hasEffect(MobEffects.WITHER)) {
			return net.minecraft.world.InteractionResultHolder.pass(player.getItemInHand(hand));
		}
		if (!level.isClientSide()) {
			player.heal(HEAL);
			player.removeEffect(MobEffects.POISON);
			player.removeEffect(MobEffects.WITHER);
			level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 1.2f);
			player.getCooldowns().addCooldown(this, COOLDOWN);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
	}
}
