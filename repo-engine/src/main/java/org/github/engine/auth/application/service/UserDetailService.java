package org.github.engine.auth.application.service;

import org.github.engine.auth.entity.User;
import org.github.engine.auth.model.UserDetail;
import org.jspecify.annotations.NullMarked;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.UUID;

@NullMarked
public interface UserDetailService extends UserDetailsService {

    UserDetail loadUserById(UUID userId);

    UserDetail toUserDetail(User user);
}
