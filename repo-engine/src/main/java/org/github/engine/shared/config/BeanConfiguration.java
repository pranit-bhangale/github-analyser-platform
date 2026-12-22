package org.github.engine.shared.config;

import org.github.engine.shared.properties.CryptoProperties;
import org.jspecify.annotations.NullMarked;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.encrypt.AesGcmBytesEncryptor;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

@Configuration
@EnableScheduling
@EnableAsync
public class BeanConfiguration {

    @Bean
    public RestClient.Builder restClientBuilder() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(60).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(300).toMillis());
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    public TextEncryptor tokenEncryptor(final CryptoProperties properties) {
        final AesGcmBytesEncryptor encryptor = AesGcmBytesEncryptor
                .withPassword(properties.tokenEncryptorPassword(), properties.tokenEncryptorSalt())
                .build();
        return new TextEncryptor() {

            @Override
            public @NullMarked String encrypt(String text) {
                return HexFormat.of().formatHex(encryptor.encrypt(text.getBytes(StandardCharsets.UTF_8)));
            }

            @Override
            public @NullMarked String decrypt(String encryptedText) {
                return new String(encryptor.decrypt(HexFormat.of().parseHex(encryptedText)), StandardCharsets.UTF_8);
            }
        };
    }

    @Bean(name = "syncExecutor")
    public Executor syncExecutor() {
        return Executors.newThreadPerTaskExecutor(Thread.ofVirtual()
                .name("repository-sync-", 0)
                .factory());
    }

    @Bean(name = "indexingExecutor")
    public Executor indexingExecutor() {
        return Executors.newThreadPerTaskExecutor(Thread.ofVirtual()
                .name("indexing-", 0)
                .factory());
    }
}
