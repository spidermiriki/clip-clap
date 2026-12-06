package be.heh.clipclap.creators.internal;

import be.heh.clipclap.creators.Album;
import be.heh.clipclap.creators.Album.Photo;
import be.heh.clipclap.users.UserApi;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Albums du créateur connecté (#15). L'upload d'une photo se fait en trois temps :
 * signature demandée ici, envoi direct du navigateur à Cloudinary, puis enregistrement
 * de la réponse de Cloudinary une fois sa signature vérifiée.
 */
@RestController
@RequestMapping("/api/creators/me/albums")
class AlbumController {

    record AlbumName(String name) {}

    private final AlbumServiceImpl albumService;
    private final UserApi userApi;

    AlbumController(AlbumServiceImpl albumService, UserApi userApi) {
        this.albumService = albumService;
        this.userApi = userApi;
    }

    @GetMapping
    List<Album> list(Authentication auth) {
        return albumService.listMine(userApi.requireCurrentUserId(auth));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Album create(Authentication auth, @RequestBody AlbumName body) {
        return albumService.create(userApi.requireCurrentUserId(auth), body.name());
    }

    @PutMapping("/{albumId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rename(Authentication auth, @PathVariable long albumId, @RequestBody AlbumName body) {
        albumService.rename(userApi.requireCurrentUserId(auth), albumId, body.name());
    }

    /** {@code type} : {@code PHOTO} (par défaut) ou {@code VIDEO} (#94). */
    @PostMapping("/{albumId}/upload-signature")
    UploadSignature signUpload(Authentication auth, @PathVariable long albumId,
                               @RequestParam(defaultValue = "PHOTO") String type) {
        return albumService.signUpload(userApi.requireCurrentUserId(auth), albumId, type);
    }

    @PostMapping("/{albumId}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    Photo addPhoto(Authentication auth, @PathVariable long albumId, @RequestBody AddPhotoCommand command) {
        return albumService.addPhoto(userApi.requireCurrentUserId(auth), albumId, command);
    }

    @DeleteMapping("/{albumId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAlbum(Authentication auth, @PathVariable long albumId) {
        albumService.deleteAlbum(userApi.requireCurrentUserId(auth), albumId);
    }

    @DeleteMapping("/{albumId}/photos/{mediaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deletePhoto(Authentication auth, @PathVariable long albumId, @PathVariable long mediaId) {
        albumService.deletePhoto(userApi.requireCurrentUserId(auth), albumId, mediaId);
    }
}
