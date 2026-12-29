package be.heh.clipclap.users.internal;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import be.heh.clipclap.users.AdminAccountNotSuspendableException;
import be.heh.clipclap.users.UnauthenticatedException;
import be.heh.clipclap.users.UserAccountView;
import be.heh.clipclap.users.UserApi;
import be.heh.clipclap.users.UserNotFoundException;

@Service
class UserApiImpl implements UserApi {

	private final UserRepository repository;

	UserApiImpl(UserRepository repository) {
		this.repository = repository;
	}

	@Override
	public Optional<Long> findIdBySub(String sub) {
		return repository.findIdBySub(sub);
	}

	@Override
	public long requireCurrentUserId(Authentication authentication) {
		if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
			throw new UnauthenticatedException();
		}
		return repository.findIdBySub(authentication.getName())
				.orElseThrow(UserNotFoundException::new);
	}

	@Override
	public Set<Long> findSuspendedIds(Set<Long> userIds) {
		return repository.findSuspendedIds(userIds);
	}

	@Override
	public Set<Long> findAllSuspendedIds() {
		return repository.findAllSuspendedIds();
	}

	@Override
	public Map<Long, String> findEmails(Set<Long> userIds) {
		return repository.findEmails(userIds);
	}

	@Override
	public Map<String, Long> countByRole() {
		return repository.countByRole();
	}

	@Override
	public List<UserAccountView> findAccounts() {
		return repository.findAccounts();
	}

	@Override
	public void suspend(long userId) {
		// Rôle lu d'abord pour distinguer un compte inconnu (404) d'un compte admin (409)
		String role = repository.findRoleById(userId).orElseThrow(UserNotFoundException::new);
		if ("ADMIN".equals(role)) {
			throw new AdminAccountNotSuspendableException();
		}
		repository.updateSuspended(userId, true);
	}

	@Override
	public void reactivate(long userId) {
		if (repository.updateSuspended(userId, false) == 0) {
			throw new UserNotFoundException();
		}
	}

}
