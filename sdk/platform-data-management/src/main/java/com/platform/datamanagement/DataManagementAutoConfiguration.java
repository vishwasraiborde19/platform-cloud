package com.platform.datamanagement;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

/** Registers a {@link DataProtection} backed by the KMS when {@code platform.data-management.kms.url} is set. */
@AutoConfiguration
@ConditionalOnClass(RestClient.class)
@ConditionalOnProperty(prefix = "platform.data-management.kms", name = "url")
@EnableConfigurationProperties(DataManagementProperties.class)
public class DataManagementAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(DataProtection.class)
    DataProtection dataProtection(DataManagementProperties props, ObjectProvider<RestClient.Builder> builders) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(props.getConnectTimeout()).build());
        factory.setReadTimeout(props.getReadTimeout());
        RestClient.Builder builder = builders.getIfAvailable(RestClient::builder).clone()
                .baseUrl(props.getUrl())
                .requestFactory(factory);
        if (props.getClientId() != null) {
            builder.defaultHeaders(h -> h.setBasicAuth(props.getClientId(), props.getClientSecret()));
        }
        return new KmsRestDataProtection(builder.build());
    }
}
