package com.project.taskhub.controller;

import com.project.taskhub.dto.request.LoginRequestDTO;
import com.project.taskhub.dto.request.RegisterUserRequestDTO;
import com.project.taskhub.dto.response.LoginResponseDTO;
import com.project.taskhub.dto.response.RegisterUserResponseDTO;
import com.project.taskhub.service.AuthService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@ApiResponse(
        responseCode = "400",
        description = "Entrada inválida",
        content =
                @Content(
                        mediaType = "application/problem+json",
                        schema = @Schema(implementation = ProblemDetail.class),
                        examples =
                                @ExampleObject(
                                        value =
                                                """
 {"type":"about:blank","title":"Bad Request","status":400,"detail":"Requisição inválida.","errors":{"email":"Email obrigatório."}}
 """)))
@RestController
@RequestMapping("/api/auth")
public class AuthenticatorController {

    private final AuthService auth;

    public AuthenticatorController(AuthService auth) {
        this.auth = auth;
    }

    @ApiResponse(
            responseCode = "401",
            description = "Credenciais inválidas",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ResponseStatus(HttpStatus.OK)
    @PostMapping("/login")
    public LoginResponseDTO login(@Valid @RequestBody LoginRequestDTO dto) {
        return auth.login(dto);
    }

    @ApiResponse(
            responseCode = "409",
            description = "E-mail já cadastrado",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterUserResponseDTO register(@Valid @RequestBody RegisterUserRequestDTO dto) {
        return auth.register(dto);
    }
}
