package be.heh.clipclap.moderation.internal;

import java.time.Instant;

/** Signalement enregistré, tel que renvoyé à son auteur (#46). */
record Report(long id, String targetType, long targetId, String reason, Instant createdAt) {}
