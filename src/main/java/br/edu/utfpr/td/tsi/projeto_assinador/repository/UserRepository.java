package br.edu.utfpr.td.tsi.projeto_assinador.repository;

import br.edu.utfpr.td.tsi.projeto_assinador.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository interface for User entity.
 * Provides CRUD operations and custom queries for User data access.
 */
@Repository
public interface UserRepository extends MongoRepository<User, String> {

    /**
     * Find a user by email address.
     * 
     * @param email the email address to search for
     * @return Optional containing the user if found, empty otherwise
     */
    Optional<User> findByEmail(String email);

    /**
     * Find a user by CPF (Brazilian Social Security Number).
     * 
     * @param cpf the CPF to search for
     * @return Optional containing the user if found, empty otherwise
     */
    Optional<User> findByCpf(String cpf);

    /**
     * Check if a user exists with the given email.
     * 
     * @param email the email address to check
     * @return true if a user with the email exists, false otherwise
     */
    boolean existsByEmail(String email);

    /**
     * Check if a user exists with the given CPF.
     * 
     * @param cpf the CPF to check
     * @return true if a user with the CPF exists, false otherwise
     */
    boolean existsByCpf(String cpf);

    /**
     * Find a user by email and active status.
     * 
     * @param email the email address to search for
     * @param active the active status
     * @return Optional containing the user if found, empty otherwise
     */
    Optional<User> findByEmailAndActive(String email, boolean active);
}
