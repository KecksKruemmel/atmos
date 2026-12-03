package de.keckskruemmel.atmos.world;

import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.phys.Vec3;

public final class GuardGoal extends Goal {
	public record Post(BlockPos pos, Vec3 gaze) {
	}

	private static final double HOLD = 2.5;
	private final IronGolem golem;
	private final Map<UUID, Post> posts;

	GuardGoal(IronGolem golem, Map<UUID, Post> posts) {
		this.golem = golem;
		this.posts = posts;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		return posts.containsKey(golem.getUUID());
	}

	@Override
	public boolean canContinueToUse() {
		return canUse();
	}

	@Override
	public void stop() {
		golem.getNavigation().stop();
	}

	@Override
	public void tick() {
		Post post = posts.get(golem.getUUID());
		if (post == null) {
			return;
		}
		if (golem.distanceToSqr(Vec3.atBottomCenterOf(post.pos())) > HOLD * HOLD) {
			if (golem.getNavigation().isDone() || golem.tickCount % 20 == 0) {
				golem.getNavigation().moveTo(post.pos().getX() + 0.5, post.pos().getY(), post.pos().getZ() + 0.5, 1.0);
			}
		} else {
			golem.getNavigation().stop();
			golem.getLookControl().setLookAt(post.gaze());
		}
	}
}
