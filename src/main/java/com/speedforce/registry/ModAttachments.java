package com.speedforce.registry;

import com.speedforce.SpeedForce;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedMotion;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, SpeedForce.MODID);

    /** Server-authoritative speedster state, persisted with the player and kept across death. */
    public static final Supplier<AttachmentType<SpeedData>> SPEED = ATTACHMENTS.register("speed",
            () -> AttachmentType.builder(() -> SpeedData.DEFAULT).serialize(SpeedData.CODEC).copyOnDeath().build());

    /** Transient per-tick motion measurement (both sides, never saved). */
    public static final Supplier<AttachmentType<SpeedMotion>> MOTION = ATTACHMENTS.register("motion",
            () -> AttachmentType.builder(SpeedMotion::new).build());

    private ModAttachments() {}
}
