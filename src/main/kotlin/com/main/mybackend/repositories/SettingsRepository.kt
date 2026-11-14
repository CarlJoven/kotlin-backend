package com.main.mybackend.repositories

import com.main.mybackend.models.Setting
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository

@Repository
interface SettingsRepository : CoroutineCrudRepository<Setting, Long>
