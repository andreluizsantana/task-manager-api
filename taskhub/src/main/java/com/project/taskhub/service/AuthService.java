package com.project.taskhub.service;

import com.project.taskhub.dto.mapper.UserMapper;
import com.project.taskhub.dto.request.LoginRequestDTO;
import com.project.taskhub.dto.request.RegisterUserRequestDTO;
import com.project.taskhub.dto.response.LoginResponseDTO;
import com.project.taskhub.dto.response.RegisterUserResponseDTO;
import com.project.taskhub.entity.User;
import com.project.taskhub.repository.UserRepository;
import com.project.taskhub.security.TokenConfiguration;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserMapper userMapper;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final TokenConfiguration tokenConfiguration;

    public AuthService(
            UserRepository userRepository,
            UserMapper userMapper,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            TokenConfiguration tokenConfiguration) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.tokenConfiguration = tokenConfiguration;
    }

    public LoginResponseDTO login(LoginRequestDTO dto) {
        UsernamePasswordAuthenticationToken credentials =
                new UsernamePasswordAuthenticationToken(dto.email(), dto.password());
        Authentication auth = authenticationManager.authenticate(credentials);
        User user = (User) auth.getPrincipal();
        String token = tokenConfiguration.generateToken(user);

        return new LoginResponseDTO(token);
    }

    public RegisterUserResponseDTO register(RegisterUserRequestDTO dto) {
        User user = userMapper.toEntity(dto);
        user.setEmail(dto.email().trim().toLowerCase(Locale.ROOT));
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new DataIntegrityViolationException("Email já cadastrado.");
        }
        user.setPassword(passwordEncoder.encode(dto.password()));
        userRepository.save(user);

        return userMapper.toRegisterDTO(user);
    }
}
