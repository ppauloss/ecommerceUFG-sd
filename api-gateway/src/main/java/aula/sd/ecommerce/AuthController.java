package aula.sd.ecommerce;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// Endpoint de login no API Gateway que valida as credenciais e emite o token JWT assinado com HS256.
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final String usuarioPermitido;
    private final String senhaPermitida;

    public AuthController(@Value("${app.auth.usuario:aluno}") String usuarioPermitido,
                          @Value("${app.auth.senha:123456}") String senhaPermitida) {
        this.usuarioPermitido = usuarioPermitido;
        this.senhaPermitida = senhaPermitida;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(@Valid @RequestBody LoginRequest request) {
        if (!usuarioPermitido.equals(request.usuario()) || !senhaPermitida.equals(request.senha())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                 .body(Map.of("mensagem", "Usuário ou senha inválidos"));
        }

        String token = GeradorTokenJwt.gerarToken(request.usuario());
        return ResponseEntity.ok(Map.of(
                "token", token,
                "usuario", request.usuario(),
                "mensagem", "Autenticação realizada com sucesso"
        ));
    }
}
