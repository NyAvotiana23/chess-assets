package io.github.nyavotiana23.chessassets.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class Gender { MALE, FEMALE, OTHER }

@Serializable
enum class Title { GM, IM, FM, CM, WGM, WIM, WFM, WCM }

@Serializable
data class Player(
    val id: PlayerId,
    val lastName: String,
    val firstName: String,
    val gender: Gender,
    /** null = unrated. */
    val rating: Int? = null,
    val title: Title? = null,
    val club: String? = null,
    val fideId: Long? = null,
    val birthYear: Int? = null,
) {
    init {
        require(lastName.isNotBlank()) { "lastName must not be blank" }
        require(rating == null || rating > 0) { "rating must be positive or null" }
    }

    val fullName: String get() = listOf(lastName, firstName).filter { it.isNotBlank() }.joinToString(" ")
}
