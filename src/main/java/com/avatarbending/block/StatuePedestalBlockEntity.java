package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import com.avatarbending.registry.ModBlocks;

/** Which statue a pedestal's plaque describes ({@code Statue}, set by the structure template; decision 115). */
public class StatuePedestalBlockEntity extends BlockEntity {
	private String statue = "";

	public StatuePedestalBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.STATUE_PEDESTAL_ENTITY, pos, state);
	}

	public String statue() {
		return statue;
	}

	public void setStatue(String statue) {
		this.statue = statue == null ? "" : statue;
		setChanged();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		statue = input.getStringOr("Statue", "");
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putString("Statue", statue);
	}
}
