package de.keckskruemmel.atmos.client;

import de.keckskruemmel.atmos.block.SirenBlock;
import de.keckskruemmel.atmos.block.SirenBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

class SirenSound extends AbstractTickableSoundInstance {
	private static final int RETRY = 20;
	private final SirenBlockEntity siren;

	private SirenSound(SirenBlockEntity siren, SirenBlock.Kind kind) {
		super(kind.alert.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
		this.siren = siren;
		this.looping = true;
		this.delay = 0;
		this.volume = kind.volume;
		this.x = siren.getBlockPos().getX() + 0.5;
		this.y = siren.getBlockPos().getY() + 1;
		this.z = siren.getBlockPos().getZ() + 0.5;
	}

	private static boolean sounding(SirenBlockEntity siren) {
		return !siren.isRemoved() && siren.getBlockState().getValue(SirenBlock.ACTIVE);
	}

	@Override
	public void tick() {
		if (!sounding(siren)) {
			stop();
		}
	}

	static void tick(SirenBlockEntity siren) {
		var sounds = Minecraft.getInstance().getSoundManager();
		if (!sounding(siren) || siren.sound instanceof SoundInstance s && sounds.isActive(s)
				|| siren.sound != null && siren.getLevel().getGameTime() % RETRY != 0) {
			return;
		}
		SirenSound sound = new SirenSound(siren, ((SirenBlock) siren.getBlockState().getBlock()).kind);
		siren.sound = sound;
		sounds.play(sound);
	}
}
