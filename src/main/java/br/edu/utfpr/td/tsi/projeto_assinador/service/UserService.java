package br.edu.utfpr.td.tsi.projeto_assinador.service;

import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserLoginDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserRegistrationDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserResponseDTO;

import java.util.List;
import java.util.Optional;

/**
 * Service interface for user management operations.
 * Handles user registration, authentication, and CRUD operations.
 */
public interface UserService {

    /**
     * Register a new user in the system.
     * 
     * @param registrationDTO the registration data
     * @return the created user as a response DTO
     * @throws br.edu.utfpr.td.tsi.projeto_assinador.exception.UserAlreadyExistsException if email or CPF already exists
     */
    UserResponseDTO registerUser(UserRegistrationDTO registrationDTO);

    /**
     * Authenticate a user with email and password.
     * 
     * @param loginDTO the login credentials
     * @return the authenticated user as a response DTO
     * @throws br.edu.utfpr.td.tsi.projeto_assinador.exception.InvalidCredentialsException if credentials are invalid
     * @throws br.edu.utfpr.td.tsi.projeto_assinador.exception.UserNotFoundException if user is not found
     */
    UserResponseDTO authenticateUser(UserLoginDTO loginDTO);

    /**
     * Find a user by ID.
     * 
     * @param id the user ID
     * @return Optional containing the user if found
     */
    Optional<UserResponseDTO> findUserById(String id);

    /**
     * Find a user by email.
     * 
     * @param email the email address
     * @return Optional containing the user if found
     */
    Optional<UserResponseDTO> findUserByEmail(String email);

    /**
     * Find a user by CPF.
     * 
     * @param cpf the CPF
     * @return Optional containing the user if found
     */
    Optional<UserResponseDTO> findUserByCpf(String cpf);

    /**
     * Get all users in the system.
     * 
     * @return list of all users
     */
    List<UserResponseDTO> getAllUsers();

    /**
     * Update user information.
     * 
     * @param id the user ID
     * @param registrationDTO the updated user data
     * @return the updated user as a response DTO
     * @throws br.edu.utfpr.td.tsi.projeto_assinador.exception.UserNotFoundException if user is not found
     */
    UserResponseDTO updateUser(String id, UserRegistrationDTO registrationDTO);

    /**
     * Delete a user permanently.
     * 
     * @param id the user ID
     * @throws br.edu.utfpr.td.tsi.projeto_assinador.exception.UserNotFoundException if user is not found
     */
    void deleteUser(String id);

    /**
     * Check if an email is already in use.
     * 
     * @param email the email to check
     * @return true if email exists, false otherwise
     */
    boolean existsByEmail(String email);

    /**
     * Check if a CPF is already in use.
     * 
     * @param cpf the CPF to check
     * @return true if CPF exists, false otherwise
     */
    boolean existsByCpf(String cpf);
}
