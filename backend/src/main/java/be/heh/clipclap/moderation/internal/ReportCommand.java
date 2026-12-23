package be.heh.clipclap.moderation.internal;

/** Corps d'un signalement (#46) : le type et l'identifiant du contenu, un motif facultatif. */
record ReportCommand(String targetType, Long targetId, String reason) {}
