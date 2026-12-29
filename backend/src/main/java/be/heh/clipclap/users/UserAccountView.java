package be.heh.clipclap.users;

import java.time.OffsetDateTime;

/**
 * Compte utilisateur tel que le voient les autres modules (#174, bloc « Comptes » du
 * back-office). L'identifiant Zitadel ({@code sub}) n'est volontairement pas exposé.
 *
 * @param id identifiant interne (table {@code users})
 * @param email adresse e-mail du compte
 * @param role {@code CLIENT}, {@code CREATOR} ou {@code ADMIN}
 * @param suspended {@code true} si le compte est suspendu
 * @param createdAt date de création du compte local
 */
public record UserAccountView(long id, String email, String role, boolean suspended, OffsetDateTime createdAt) {
}
