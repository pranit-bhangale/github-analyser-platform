package org.github.engine.auth.api;

import java.util.Optional;

public interface CurrentUserProvider {

    Optional<CurrentUser> getCurrentUser();
}
