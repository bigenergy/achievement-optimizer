package com.bigenergy.achiopt;

import com.bigenergy.achiopt.command.AchiOptCommand;
import com.bigenergy.achiopt.config.AchiOptConfig;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;

@Mod(AchievementOptimizer.MODID)
public class AchievementOptimizer {

    public static final String MODID = "achiopt";
    public static final Logger LOGGER = LogManager.getLogger("Achievements Optimizer");

    public AchievementOptimizer() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, AchiOptConfig.COMMON_CONFIG,
                "achievement_optimizer" + File.separator + "Achievement-Optimizer.toml");
        MinecraftForge.EVENT_BUS.addListener(this::registerCommands);
        LOGGER.info("[AchiOpt] Indexed advancement triggers enabled");
    }

    private void registerCommands(RegisterCommandsEvent event) {
        AchiOptCommand.register(event.getDispatcher());
    }
}
