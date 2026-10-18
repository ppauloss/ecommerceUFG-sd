package aula.sd.ecommerce;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;

// Configura a autenticação por JWT no API Gateway (Aula 7) e habilita CORS para o Frontend.
@Configuration
public class SecurityConfig {

    // Mesmo segredo HS256 usado em GeradorTokenJwt para assinar o token.
    private static final String SEGREDO_JWT = GeradorTokenJwt.SEGREDO_JWT;

    // Registra a cadeia de filtros que o Spring Security usará nas requisições.
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // Desativa CSRF para API REST com Bearer token e habilita CORS para o navegador do Frontend.
        http.csrf(AbstractHttpConfigurer::disable)
            .cors(Customizer.withDefaults())
            // STATELESS evita criar ou usar sessão HTTP; cada chamada deve apresentar seu token JWT.
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authorize -> authorize
                    // Permite requisições preflight OPTIONS do navegador (CORS) e o endpoint de login.
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                    // Exige token JWT válido em todas as operações de pedidos e produtos/estoque.
                    .requestMatchers("/pedidos/**", "/produtos/**").authenticated()
                    .anyRequest().permitAll())
            // Ativa a autenticação por Bearer JWT usando o JwtDecoder registrado abaixo.
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));

        return http.build();
    }

    // Cria o componente que verificará a assinatura HS256 e a expiração dos tokens apresentados pelo cliente.
    @Bean
    JwtDecoder jwtDecoder() {
        SecretKey chave = new SecretKeySpec(SEGREDO_JWT.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(chave).macAlgorithm(MacAlgorithm.HS256).build();
    }

    // Permite que o Frontend (em outra porta ou outra VM) envie cabeçalhos Authorization e Content-Type.
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
