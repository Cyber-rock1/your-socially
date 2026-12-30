package com.dibabiswas.yoursocially

data class Post(
    val id: String = "",
    val author: String = "Your Socially User",
    val text: String = "",
    val createdAt: Long = 0L,
    val likes: Long = 0L
)
