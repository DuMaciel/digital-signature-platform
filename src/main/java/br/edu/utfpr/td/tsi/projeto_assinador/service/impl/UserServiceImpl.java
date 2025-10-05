package br.edu.utfpr.td.tsi.projeto_assinador.service.impl;

import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserLoginDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserRegistrationDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserResponseDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.exception.InvalidCredentialsException;
import br.edu.utfpr.td.tsi.projeto_assinador.exception.UserAlreadyExistsException;
import br.edu.utfpr.td.tsi.projeto_assinador.exception.UserNotFoundException;
import br.edu.utfpr.td.tsi.projeto_assinador.model.User;
import br.edu.utfpr.td.tsi.projeto_assinador.repository.UserRepository;
import br.edu.utfpr.td.tsi.projeto_assinador.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Implementation of UserService interface.
 * Handles user management operations including registration, authentication, and CRUD operations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public UserResponseDTO registerUser(UserRegistrationDTO registrationDTO) {
        log.info("Tentando registrar novo usuário com email: {}", registrationDTO.getEmail());

        // Check if email already exists
        if (userRepository.existsByEmail(registrationDTO.getEmail())) {
            log.warn("Tentativa de registro com email já existente: {}", registrationDTO.getEmail());
            throw new UserAlreadyExistsException("Já existe um usuário cadastrado com este email");
        }

        // Check if CPF already exists
        if (userRepository.existsByCpf(registrationDTO.getCpf())) {
            log.warn("Tentativa de registro com CPF já existente: {}", registrationDTO.getCpf());
            throw new UserAlreadyExistsException("Já existe um usuário cadastrado com este CPF");
        }

        // Create new user
        User user = User.builder()
                .name(registrationDTO.getName())
                .email(registrationDTO.getEmail())
                .dateOfBirth(registrationDTO.getDateOfBirth())
                .cpf(registrationDTO.getCpf())
                .passwordHash(passwordEncoder.encode(registrationDTO.getPassword()))
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        User savedUser = userRepository.save(user);
        log.info("Usuário registrado com sucesso: {}", savedUser.getId());

        return mapToResponseDTO(savedUser);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponseDTO authenticateUser(UserLoginDTO loginDTO) {
        log.info("Tentando autenticar usuário: {}", loginDTO.getEmail());

        User user = userRepository.findByEmail(loginDTO.getEmail())
                .orElseThrow(() -> {
                    log.warn("Tentativa de login com email não encontrado ou inativo: {}", loginDTO.getEmail());
                    return new UserNotFoundException("Usuário não encontrado ou inativo");
                });

        if (!passwordEncoder.matches(loginDTO.getPassword(), user.getPasswordHash())) {
            log.warn("Tentativa de login com senha incorreta para o usuário: {}", loginDTO.getEmail());
            throw new InvalidCredentialsException("Credenciais inválidas");
        }

        log.info("Usuário autenticado com sucesso: {}", user.getId());
        return mapToResponseDTO(user);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserResponseDTO> findUserById(String id) {
        log.debug("Buscando usuário por ID: {}", id);
        return userRepository.findById(id)
                .map(this::mapToResponseDTO);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserResponseDTO> findUserByEmail(String email) {
        log.debug("Buscando usuário por email: {}", email);
        return userRepository.findByEmail(email)
                .map(this::mapToResponseDTO);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserResponseDTO> findUserByCpf(String cpf) {
        log.debug("Buscando usuário por CPF: {}", cpf);
        return userRepository.findByCpf(cpf)
                .map(this::mapToResponseDTO);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponseDTO> getAllUsers() {
        log.debug("Buscando todos os usuários");
        return userRepository.findAll().stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public UserResponseDTO updateUser(String id, UserRegistrationDTO registrationDTO) {
        log.info("Tentando atualizar usuário: {}", id);

        User user = userRepository.findById(id)
                .orElseThrow(() -> {
                    log.warn("Tentativa de atualizar usuário não encontrado: {}", id);
                    return new UserNotFoundException("Usuário não encontrado");
                });

        // Check if email is being changed and if it's already in use
        if (!user.getEmail().equals(registrationDTO.getEmail()) &&
                userRepository.existsByEmail(registrationDTO.getEmail())) {
            log.warn("Tentativa de atualizar para email já existente: {}", registrationDTO.getEmail());
            throw new UserAlreadyExistsException("Já existe um usuário cadastrado com este email");
        }

        // Check if CPF is being changed and if it's already in use
        if (!user.getCpf().equals(registrationDTO.getCpf()) &&
                userRepository.existsByCpf(registrationDTO.getCpf())) {
            log.warn("Tentativa de atualizar para CPF já existente: {}", registrationDTO.getCpf());
            throw new UserAlreadyExistsException("Já existe um usuário cadastrado com este CPF");
        }

        // Update user fields
        user.setName(registrationDTO.getName());
        user.setEmail(registrationDTO.getEmail());
        user.setDateOfBirth(registrationDTO.getDateOfBirth());
        user.setCpf(registrationDTO.getCpf());
        
        // Only update password if provided
        if (registrationDTO.getPassword() != null && !registrationDTO.getPassword().isEmpty()) {
            user.setPasswordHash(passwordEncoder.encode(registrationDTO.getPassword()));
        }
        
        user.updateTimestamp();

        User updatedUser = userRepository.save(user);
        log.info("Usuário atualizado com sucesso: {}", updatedUser.getId());

        return mapToResponseDTO(updatedUser);
    }

    @Override
    @Transactional
    public void deleteUser(String id) {
        log.info("Tentando deletar usuário: {}", id);

        if (!userRepository.existsById(id)) {
            log.warn("Tentativa de deletar usuário não encontrado: {}", id);
            throw new UserNotFoundException("Usuário não encontrado");
        }

        userRepository.deleteById(id);
        log.info("Usuário deletado com sucesso: {}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByCpf(String cpf) {
        return userRepository.existsByCpf(cpf);
    }

    /**
     * Maps a User entity to a UserResponseDTO.
     * Excludes sensitive information like password hash.
     * 
     * @param user the user entity
     * @return the user response DTO
     */
    private UserResponseDTO mapToResponseDTO(User user) {
        return UserResponseDTO.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .dateOfBirth(user.getDateOfBirth())
                .cpf(user.getCpf())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
