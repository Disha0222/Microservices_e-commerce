package com.shopmesh.ai;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "app.ai.provider=demo",
        "app.ai.vector-store-path=target/test-vector-store.json"
})
class AiServiceApplicationTests {

    @Test
    void contextLoadsInDemoMode() {
    }
}
