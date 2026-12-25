package be.heh.clipclap.users.internal;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import be.heh.clipclap.users.UnauthenticatedException;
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

}
