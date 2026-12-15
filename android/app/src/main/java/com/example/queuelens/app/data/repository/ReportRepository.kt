package com.example.queuelens.app.data.repository

import com.example.queuelens.app.data.model.request.FeedbackRequest
import com.example.queuelens.app.data.model.response.FeedbackData
import com.example.queuelens.app.data.remote.ApiService

class ReportRepository(
    private val apiService: ApiService
) {

    suspend fun submitFeedback(reportId: Int, actualWaitSec: Int): Result<FeedbackData> {
        return safeApiCall {
            apiService.submitFeedback(
                reportId = reportId,
                request = FeedbackRequest(actualWaitSec = actualWaitSec)
            )
        }
    }
}