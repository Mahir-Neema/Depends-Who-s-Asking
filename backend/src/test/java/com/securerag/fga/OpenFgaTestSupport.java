package com.securerag.fga;

import java.util.UUID;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

public final class OpenFgaTestSupport {

    /** Memory datastore (OpenFGA's default when no engine is configured). */
    public static final GenericContainer<?> OPENFGA =
            new GenericContainer<>(DockerImageName.parse("openfga/openfga:latest"))
                    .withCommand("run")
                    .withExposedPorts(8080)
                    .waitingFor(Wait.forHttp("/healthz").forPort(8080).forStatusCode(200));

    static {
        OPENFGA.start();
    }

    private OpenFgaTestSupport() {
    }

    public static String url() {
        return "http://" + OPENFGA.getHost() + ":" + OPENFGA.getMappedPort(8080);
    }

    /** A brand-new store with the model written — full isolation per test. */
    public static OpenFgaClient freshClient() {
        OpenFgaClient client = new OpenFgaClient(url(), RestClient.builder());
        client.ensureStore("test-" + UUID.randomUUID());
        client.writeModel(FgaModel.json());
        return client;
    }
}
