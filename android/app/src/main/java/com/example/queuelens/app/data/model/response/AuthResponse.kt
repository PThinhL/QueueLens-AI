package com.example.queuelens.app.data.model.response

import com.google.gson.annotations.SerializedName

data class AuthData(
    @SerializedName("token")
    val token: String,

    @SerializedName("user")
    val user: UserDto
)

data class UserProfileData(
    @SerializedName("user")
    val user: UserDto,

    @SerializedName("stats")
    val stats: UserStatsDto? = null
)

data class UserDto(
    @SerializedName("id")
    val id: Int,

    @SerializedName("email")
    val email: String,

    @SerializedName("full_name")
    val fullName: String,

    @SerializedName("created_at")
    val createdAt: String? = null
)

data class UserStatsDto(
    @SerializedName("total_reports")
    val totalReports: Int = 0,

    @SerializedName("total_feedbacks")
    val totalFeedbacks: Int = 0
)