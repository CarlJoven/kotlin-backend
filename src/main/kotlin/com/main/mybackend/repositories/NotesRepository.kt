package com.main.mybackend.repositories

import com.main.mybackend.models.Note
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository

@Repository
interface NotesRepository : CoroutineCrudRepository<Note, Long>
