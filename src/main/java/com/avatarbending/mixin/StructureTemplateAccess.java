package com.avatarbending.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** The blocks of a structure template, for shaping the ground under and around a structure part (PartPiece). */
@Mixin(StructureTemplate.class)
public interface StructureTemplateAccess {
	@Accessor("palettes")
	List<StructureTemplate.Palette> avatarbending$palettes();
}
