package com.securerag.config;

import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionRepository;
import com.securerag.authz.PermissionStore;
import com.securerag.authz.RelationalPermissionStore;
import com.securerag.fga.FgaModel;
import com.securerag.fga.OpenFgaAuthorizationService;
import com.securerag.fga.OpenFgaClient;
import com.securerag.fga.OpenFgaPermissionStore;
import com.securerag.fga.OpenFgaProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** securerag.authz.backend = relational (default) | openfga. */
@Configuration
public class AuthorizationConfig {

    @Bean
    @ConditionalOnProperty(name = "securerag.authz.backend", havingValue = "openfga")
    public OpenFgaClient openFgaClient(OpenFgaProperties props) {
        OpenFgaClient client = new OpenFgaClient(props.url(), RestClient.builder());
        client.ensureStore(props.storeName());
        client.writeModel(FgaModel.json());
        return client;
    }

    @Bean("baseAuthorizationService")
    @ConditionalOnProperty(name = "securerag.authz.backend", havingValue = "openfga")
    public AuthorizationService openFgaAuthorizationService(OpenFgaClient client) {
        return new OpenFgaAuthorizationService(client);
    }

    @Bean
    @ConditionalOnProperty(name = "securerag.authz.backend", havingValue = "openfga")
    public PermissionStore openFgaPermissionStore(OpenFgaClient client) {
        return new OpenFgaPermissionStore(client);
    }

    @Bean
    @ConditionalOnProperty(name = "securerag.authz.backend", havingValue = "relational", matchIfMissing = true)
    public PermissionStore relationalPermissionStore(PermissionRepository permissions) {
        return new RelationalPermissionStore(permissions);
    }
}
