package aula.sd.ecommerce.frontend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// Expõe a URL pública HTTPS do API Gateway definida na variável de ambiente GATEWAY_URL no Cloud Run.
@RestController
public class ConfigController {

    private final String gatewayUrl;

    public ConfigController(@Value("${app.gateway-url:}") String gatewayUrl) {
        this.gatewayUrl = gatewayUrl;
    }

    @GetMapping("/config.json")
    public Map<String, String> config() {
        return Map.of("gatewayUrl", gatewayUrl != null ? gatewayUrl.trim() : "");
    }
}
