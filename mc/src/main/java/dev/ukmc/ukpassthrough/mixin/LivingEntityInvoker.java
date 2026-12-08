package dev.ukmc.ukpassthrough.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface LivingEntityInvoker {
	@Invoker("getDamageAfterArmorAbsorb")
	float ukpassthrough$afterArmor(DamageSource source, float amount);

	@Invoker("getDamageAfterMagicAbsorb")
	float ukpassthrough$afterMagic(DamageSource source, float amount);

	@Invoker("checkTotemDeathProtection")
	boolean ukpassthrough$useTotem(DamageSource source);

	@Invoker("dropEquipment")
	void ukpassthrough$dropEquipment();
}
