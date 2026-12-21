package org.github.engine.auth.internal.config;

import jakarta.servlet.DispatcherType;
import org.github.engine.auth.internal.endpoints.PublicEndpointRegistry;
import org.github.engine.auth.internal.filter.AuthenticationTokenFilter;
import org.github.engine.auth.internal.filter.OriginValidationFilter;
import org.github.engine.auth.internal.handler.OAuth2AuthenticationHandler;
import org.github.engine.auth.internal.handler.SecurityExceptionHandler;
import org.github.engine.auth.internal.oauth2.CookieOAuth2AuthorizationRequestRepository;
import org.github.engine.auth.internal.oauth2.GithubOAuth2UserService;
import org.github.engine.auth.internal.security.OriginValidator;
import org.github.engine.auth.internal.security.TokenResolver;
import org.github.engine.auth.internal.utility.KeyLoader;
import org.github.engine.shared.properties.CorsProperties;
import org.github.engine.shared.properties.KeyProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
@EnableWebSecurity
public class SecurityConfiguration {

    @Bean
    public SecurityFilterChain filterChain(
            final HttpSecurity http,
            final SecurityExceptionHandler securityExceptionHandler,
            final PublicEndpointRegistry publicEndpointRegistry,
            final CookieOAuth2AuthorizationRequestRepository authorizationRequestRepository,
            final GithubOAuth2UserService githubOAuth2UserService,
            final OAuth2AuthenticationHandler oauth2AuthenticationHandler,
            final OriginValidator originValidator,
            final TokenResolver tokenResolver,
            final AuthenticationTokenFilter filter,
            final CorsConfigurationSource corsConfigurationSource
    ) {
        final OriginValidationFilter originValidationFilter = new OriginValidationFilter(originValidator, tokenResolver);
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                        .contentTypeOptions(Customizer.withDefaults())
                        .referrerPolicy(policy -> policy
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .authorizeHttpRequests(request -> request
                        .dispatcherTypeMatchers(DispatcherType.ASYNC)
                        .permitAll()
                        .requestMatchers(publicEndpointRegistry.patterns())
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2Login(oauth2 -> oauth2
                        .authorizationEndpoint(auth -> auth
                                .authorizationRequestRepository(authorizationRequestRepository))
                        .userInfoEndpoint(userInfo -> userInfo
                                .userService(githubOAuth2UserService))
                        .successHandler(oauth2AuthenticationHandler)
                        .failureHandler(oauth2AuthenticationHandler))
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(securityExceptionHandler)
                        .accessDeniedHandler(securityExceptionHandler))
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(originValidationFilter, AuthenticationTokenFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(final CorsProperties properties) {
        final var config = new CorsConfiguration();
        config.setAllowedOrigins(properties.allowedOrigins());
        config.setAllowedMethods(properties.allowedMethods());
        config.setAllowedHeaders(properties.allowedHeaders());
        config.setAllowCredentials(properties.allowCredentials());

        final var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public KeyLoader.KeyPair jwtKeyPair(final KeyProperties keyProperties) {
        return KeyLoader.load(keyProperties);
    }

}
