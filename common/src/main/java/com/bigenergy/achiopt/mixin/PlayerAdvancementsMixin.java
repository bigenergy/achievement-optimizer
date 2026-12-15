package com.bigenergy.achiopt.mixin;

import com.bigenergy.achiopt.config.AchiOptConfig;
import com.bigenergy.achiopt.core.AchiOptStats;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.ServerAdvancementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla re-encodes and rewrites every player's advancement JSON on each autosave, changed or not.
 * Skips the write when nothing was awarded or revoked since the last successful save.
 */
@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {

    /** false (dirty) until a save succeeds, so loading and the first save behave like vanilla. */
    @Unique
    private boolean achiopt$saved;

    @Unique
    private boolean achiopt$saveFailed;

    @Inject(method = "award", at = @At("RETURN"))
    private void achiopt$onAward(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            this.achiopt$saved = false;
        }
    }

    @Inject(method = "revoke", at = @At("RETURN"))
    private void achiopt$onRevoke(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            this.achiopt$saved = false;
        }
    }

    @Inject(method = "reload", at = @At("RETURN"))
    private void achiopt$onReload(ServerAdvancementManager manager, CallbackInfo ci) {
        this.achiopt$saved = false;
    }

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void achiopt$skipUnchanged(CallbackInfo ci) {
        if (this.achiopt$saved && AchiOptConfig.skipSaves()) {
            AchiOptStats.savesSkipped++;
            ci.cancel();
            return;
        }
        this.achiopt$saveFailed = false;
        AchiOptStats.savesWritten++;
    }

    /** Vanilla logs and swallows I/O errors: keep the data dirty so the next save retries. */
    @Inject(method = "save",
            at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V"),
            require = 0)
    private void achiopt$onSaveError(CallbackInfo ci) {
        this.achiopt$saveFailed = true;
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void achiopt$onSaved(CallbackInfo ci) {
        if (!this.achiopt$saveFailed) {
            this.achiopt$saved = true;
        }
    }
}
