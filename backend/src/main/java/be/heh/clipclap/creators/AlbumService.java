package be.heh.clipclap.creators;

import java.util.List;
import java.util.Optional;

/** Lecture des albums d'un créateur par les autres modules (profil public de catalog, signalements de moderation). */
public interface AlbumService {

    List<Album> findAlbumsOf(long creatorId);

    /** Un média par son identifiant, quel que soit son album (signalement, #46) ; vide s'il n'existe pas. */
    Optional<Album.Photo> findMedia(long mediaId);

    /**
     * Supprime un média signalé, à la demande de l'administrateur (#48) : stockage d'abord, base
     * ensuite, comme une suppression par le créateur. Sans effet si le média n'existe plus.
     *
     * @throws MediaStorageUnavailableException si le stockage ne confirme pas la suppression ; le média
     *                                          reste alors en base
     */
    void deleteMediaByModeration(long mediaId);
}
