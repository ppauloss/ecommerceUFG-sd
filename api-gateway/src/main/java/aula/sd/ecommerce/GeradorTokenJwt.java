package aula.sd.ecommerce;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

// Emite tokens JWT assinados com HS256 (pode ser executado pelo terminal ou chamado pelo AuthController).
public class GeradorTokenJwt {

    // Segredo didático compartilhado com SecurityConfig; HS256 exige pelo menos 32 bytes.
    public static final String SEGREDO_JWT = "segredo-didatico-com-tamanho-suficiente-para-hs256";
    // Identifica o sujeito padrão do token.
    private static final String SUBJECT = "aluno";
    // Define que a expiração será 30 minutos depois da emissão.
    private static final Duration DURACAO = Duration.ofMinutes(30);

    public static String gerarToken(String usuario) {
        SecretKey chave = new SecretKeySpec(SEGREDO_JWT.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = NimbusJwtEncoder.withSecretKey(chave).algorithm(MacAlgorithm.HS256).build();
        Instant agora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                                          .subject(usuario)
                                          .issuedAt(agora)
                                          .expiresAt(agora.plus(DURACAO))
                                          .build();
        JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(cabecalho, claims)).getTokenValue();
    }

    // Executa o gerador como programa independente pelo terminal, igual à Aula 7.
    public static void main(String[] args) {
        System.out.println(gerarToken(SUBJECT));
    }
}
