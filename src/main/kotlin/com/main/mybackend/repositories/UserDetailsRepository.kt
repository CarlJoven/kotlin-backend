package com.main.mybackend.repositories

import com.main.mybackend.models.UserDetail
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository

@Repository
interface UserDetailsRepository : CoroutineCrudRepository<UserDetail, Long>