package com.main.mybackend.repositories

import com.main.mybackend.models.User
import kotlinx.coroutines.flow.Flow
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
        LIMIT :limit OFFSET :offset;
    """
    )
    fun findAllUsers(@Param("limit") limit: Int, @Param("offset") offset: Int): Flow<User>

    suspend fun deleteByUserId(uuid: String)
}
