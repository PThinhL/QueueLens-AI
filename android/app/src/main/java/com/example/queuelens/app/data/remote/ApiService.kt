package com.example.queuelens.app.data.remote

import com.example.queuelens.app.data.model.request.ConfirmOverrideRequest
import com.example.queuelens.app.data.model.request.FeedbackRequest
import com.example.queuelens.app.data.model.request.ForgotPasswordRequest
import com.example.queuelens.app.data.model.request.LoginRequest
import com.example.queuelens.app.data.model.request.RegisterRequest
import com.example.queuelens.app.data.model.request.ResolveEstimateRequest
import com.example.queuelens.app.data.model.request.ResetPasswordRequest
import com.example.queuelens.app.data.model.request.SocialExchangeRequest
import com.example.queuelens.app.data.model.response.ApiResponse
import com.example.queuelens.app.data.model.response.AuthData
import com.example.queuelens.app.data.model.response.FeedbackData
import com.example.queuelens.app.data.model.response.HealthData
import com.example.queuelens.app.data.model.response.LocationHistoryData
import com.example.queuelens.app.data.model.response.NearbyLocationsData
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.data.model.response.UserProfileData
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    //Kiểm tra trạng thái kết nối Server & Database
    @GET("health")
    suspend fun checkHealth(): Response<ApiResponse<HealthData>>

    //Xác thực tài khoản (/api/auth)
    @POST("auth/register")
    suspend fun register(
        @Body request: RegisterRequest
    ): Response<ApiResponse<AuthData>>

    @POST("auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<ApiResponse<AuthData>>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(
        @Body request: ForgotPasswordRequest
    ): Response<ApiResponse<Unit>>

    @POST("auth/social/exchange")
    suspend fun exchangeFirebaseIdToken(
        @Body request: SocialExchangeRequest
    ): Response<ApiResponse<AuthData>>

    @POST("auth/reset-password")
    suspend fun resetPassword(
        @Body request: ResetPasswordRequest
    ): Response<ApiResponse<Unit>>

    @GET("auth/me")
    suspend fun getMe(): Response<ApiResponse<UserProfileData>>

    //Định danh quầy & Dự đoán thời gian chờ (/api/locations)
    @POST("locations/resolve-and-estimate")
    suspend fun resolveAndEstimate(
        @Body request: ResolveEstimateRequest
    ): Response<ApiResponse<ResolveEstimateData>>

    @POST("locations/confirm-override")
    suspend fun confirmOverride(
        @Body request: ConfirmOverrideRequest
    ): Response<ApiResponse<ResolveEstimateData>>

    @GET("locations/nearby")
    suspend fun getNearbyLocations(
        @Query("lat") latitude: Double,
        @Query("lng") longitude: Double,
        @Query("radius_km") radiusKm: Double? = null
    ): Response<ApiResponse<NearbyLocationsData>>

    @GET("locations/{id}/history")
    suspend fun getLocationHistory(
        @Path("id") locationId: Int,
        @Query("limit") limit: Int? = null
    ): Response<ApiResponse<LocationHistoryData>>

    //Tự học EMA từ phản hồi thực tế (/api/reports)
    @POST("reports/{reportId}/feedback")
    suspend fun submitFeedback(
        @Path("reportId") reportId: Int,
        @Body request: FeedbackRequest
    ): Response<ApiResponse<FeedbackData>>
}
