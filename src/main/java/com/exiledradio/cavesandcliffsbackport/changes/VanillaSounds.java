package com.exiledradio.cavesandcliffsbackport.changes;

import com.exiledradio.backportcore.sound.ModernSounds;
import com.exiledradio.cavesandcliffsbackport.CavesAndCliffsBackport;
import com.exiledradio.cavesandcliffsbackport.common.ModSounds;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.BonemealEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;

/**
 * What 1.17 and 1.18 changed in the sounds 1.12.2 already has (Backport Core's {@code lookAndFeel.sounds}): thunder is
 * heard within the server's view distance, 256 blocks at most; items and experience orbs follow the Ambient slider and a
 * cured zombie villager the Hostile one; using bone meal and dyeing a sheep have sounds.
 */
@Mod.EventBusSubscriber(modid = CavesAndCliffsBackport.MOD_ID)
public final class VanillaSounds {

    private static SoundEvent boneMeal;
    private static SoundEvent dye;

    private VanillaSounds() {
    }

    /** From pre-init, before the sound registry event. */
    public static void preInit() {
        boneMeal = ModSounds.event("item.bone_meal.use");
        dye = ModSounds.event("item.dye.use");
        ModernSounds.use(ModernSounds.Rule.NEAR_THUNDER);
        ModernSounds.version("1.17").entityCategory(EntityItem.class, SoundCategory.AMBIENT).entityCategory(EntityXPOrb.class, SoundCategory.AMBIENT);
        ModernSounds.version("1.18").category(SoundCategory.NEUTRAL, SoundCategory.HOSTILE, "entity.zombie_villager.converted");
    }

    /** 1.17's {@code DyeItem.interactLivingEntity}. 1.12.2 dyes the sheep after this event. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDye(PlayerInteractEvent.EntityInteract event) {
        World world = event.getWorld();
        ItemStack stack = event.getItemStack();
        if (world.isRemote || stack.getItem() != Items.DYE || !(event.getTarget() instanceof EntitySheep) || !ModernSounds.on()) {
            return;
        }
        EntitySheep sheep = (EntitySheep) event.getTarget();
        if (sheep.isEntityAlive() && !sheep.getSheared() && sheep.getFleeceColor() != EnumDyeColor.byDyeDamage(stack.getMetadata())) {
            world.playSound(null, sheep.posX, sheep.posY, sheep.posZ, dye, SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
    }

    // Bone meal: 1.17's world event 1505 plays it with the particles. 1.12.2's event 2005 only draws them, and is also
    // what bees and turtle eggs use, so the sound is for the 2005 that follows a use of bone meal on the same block.

    @Nullable
    private static BlockPos used;
    @Nullable
    private static World usedIn;
    private static long usedAt;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBoneMeal(BonemealEvent event) {
        if (!event.getWorld().isRemote) {
            used = event.getPos().toImmutable();
            usedIn = event.getWorld();
            usedAt = event.getWorld().getTotalWorldTime();
        }
    }

    @SubscribeEvent
    public static void onWorldLoad(WorldEvent.Load event) {
        if (!event.getWorld().isRemote) {
            event.getWorld().addEventListener(new Growth(event.getWorld()));
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld() == usedIn) {
            usedIn = null;
        }
    }

    private static final class Growth implements IWorldEventListener {
        private final World world;

        Growth(World world) {
            this.world = world;
        }

        @Override
        public void playEvent(EntityPlayer player, int type, BlockPos pos, int data) {
            if (type != 2005 || usedIn != this.world || usedAt != this.world.getTotalWorldTime() || !pos.equals(used)) {
                return;
            }
            usedIn = null;
            if (ModernSounds.on()) {
                this.world.playSound(null, pos, boneMeal, SoundCategory.BLOCKS, 1.0F, 1.0F);
            }
        }

        @Override
        public void notifyBlockUpdate(World worldIn, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
        }

        @Override
        public void notifyLightSet(BlockPos pos) {
        }

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        }

        @Override
        public void playSoundToAllNearExcept(@Nullable EntityPlayer player, SoundEvent sound, SoundCategory category, double x, double y, double z,
                                             float volume, float pitch) {
        }

        @Override
        public void playRecord(SoundEvent sound, BlockPos pos) {
        }

        @Override
        public void spawnParticle(int id, boolean ignoreRange, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed,
                                  int... parameters) {
        }

        @Override
        public void spawnParticle(int id, boolean ignoreRange, boolean minimise, double x, double y, double z, double xSpeed, double ySpeed,
                                  double zSpeed, int... parameters) {
        }

        @Override
        public void onEntityAdded(Entity entity) {
        }

        @Override
        public void onEntityRemoved(Entity entity) {
        }

        @Override
        public void broadcastSound(int id, BlockPos pos, int data) {
        }

        @Override
        public void sendBlockBreakProgress(int breakerId, BlockPos pos, int progress) {
        }
    }
}
