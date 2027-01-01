package top.yms.storage.client.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import top.yms.storage.client.StorageClient;
import top.yms.storage.client.impl.FileClient;
import top.yms.storage.client.impl.StorageClientImpl;

/**
 * 同时通过 spring.factories（Spring Boot 2）与
 * META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
 * （Spring Boot 3）注册，因此 Java 8 / Boot 2 与 Java 21 / Boot 3 调用方均可自动装配。
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageClientProperties.class)
public class StorageClientAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(StorageClientAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean
    public StorageClient storageClient(StorageClientProperties props) {
        log.info("storage sdk config={}", props);
        FileClient fileClient = new FileClient(
                props.getBaseUrl(), props.getToken(), props.getSysId(),
                props.getConnectTimeoutMs(), props.getReadTimeoutMs());
        return new StorageClientImpl(fileClient);
    }
}
