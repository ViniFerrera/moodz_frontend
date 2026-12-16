package com.moodz.data.api

import com.moodz.domain.models.*
import retrofit2.http.*

interface MoodzApiService {

    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): UserResponse

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): TokenResponse

    @POST("auth/google")
    suspend fun loginWithGoogle(@Body body: GoogleAuthRequest): TokenResponse

    @POST("sync")
    suspend fun sync(@Body body: SyncRequest): SyncResponse

    @GET("summary/today")
    suspend fun getSummaryToday(): TodaySummary

    @GET("summary/weekly")
    suspend fun getSummaryWeekly(): WeeklySummary

    @GET("trends")
    suspend fun getTrends(): TrendsResponse

    @GET("history/{metric}")
    suspend fun getHistory(@Path("metric") metric: String): HistoryResponse

    @GET("exercises/recent")
    suspend fun getRecentExercises(@Query("limit") limit: Int = 10): List<ExerciseSessionResponse>
}
