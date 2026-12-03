package de.keckskruemmel.atmos.block;

import java.util.function.Consumer;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class SirenBlockEntity extends BlockEntity {
	public static Consumer<SirenBlockEntity> clientTick = siren -> {};
	public Object sound;
	public float angle, speed;
	public double lastTime = -1;

	public SirenBlockEntity(BlockPos pos, BlockState state) {
		super(Atmos.SIREN_ENTITY, pos, state);
	}
}
