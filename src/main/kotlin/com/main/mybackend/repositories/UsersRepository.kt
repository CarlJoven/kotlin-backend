package com.main.mybackend.repositories

import com.main.mybackend.models.User
import kotlinx.coroutines.flow.Flow
import org.springframework.data.r2dbc.repository.Modifying
import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository

@Repository
interface UsersRepository : CoroutineCrudRepository<User, Long> {
    suspend fun findByUserId(uuid: String): User?

    @Query(
        """
        SELECT *
        FROM auth.users
        WHERE LOWER(username) = :username AND deleted_at IS NULL;
    """
    )
    suspend fun findByUsername(@Param("username") username: String): User?

    @Query(
        """
        SELECT *
        FROM auth.users
        WHERE LOWER(email) = LOWER(:email) AND deleted_at IS NULL;
    """
    )
    suspend fun findActiveByEmail(@Param("email") email: String): User?

    @Query(
        """
        SELECT *
        FROM auth.users
        WHERE LOWER(first_name) LIKE CONCAT('%', :firstName, '%') AND deleted_at IS NULL
        ORDER BY first_name
        LIMIT :limit OFFSET :offset;
    """
    )
    fun findByFirstName(
        @Param("firstName") firstName: String,
        @Param("limit") limit: Int,
        @Param("offset") offset: Int
    ): Flow<User>

    @Query(
        """
        SELECT *
        FROM auth.users
        ORDER BY id
        LIMIT :limit OFFSET :offset;
    """
    )
    fun findAllUsers(@Param("limit") limit: Int, @Param("offset") offset: Int): Flow<User>

    // Ids only: rows with a NULL password cannot be mapped to User (password is non-null).
    @Query(
        """
        SELECT id
        FROM auth.users
        WHERE password IS NULL
        ORDER BY id
        LIMIT :limit;
    """
    )
    fun findIdsWithoutPassword(@Param("limit") limit: Int): Flow<Long>

    // `password IS NULL` guard so a password set in the meantime is never overwritten.
    @Modifying
    @Query(
        """
        UPDATE auth.users
        SET password = :password
        WHERE id = :id AND password IS NULL;
    """
    )
    suspend fun setPasswordIfNull(@Param("id") id: Long, @Param("password") password: String): Long

    suspend fun deleteByUserId(uuid: String)
}
