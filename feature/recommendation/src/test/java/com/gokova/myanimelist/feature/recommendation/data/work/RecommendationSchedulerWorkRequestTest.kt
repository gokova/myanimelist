package com.gokova.myanimelist.feature.recommendation.data.work

import androidx.work.BackoffPolicy
import androidx.work.NetworkType
import androidx.work.WorkRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.concurrent.TimeUnit

class RecommendationSchedulerWorkRequestTest {
    @Test
    fun `manual candidate fetch is unconstrained and uses exponential backoff`() {
        val request = buildRecommendationFetchRequest(isManual = true)

        assertEquals(
            NetworkType.NOT_REQUIRED,
            request.workSpec.constraints.requiredNetworkType,
        )
        assertEquals(BackoffPolicy.EXPONENTIAL, request.workSpec.backoffPolicy)
        assertEquals(WorkRequest.MIN_BACKOFF_MILLIS, request.workSpec.backoffDelayDuration)
        assertEquals(
            true,
            request.workSpec.input.getBoolean(RecommendationScheduler.KEY_IS_MANUAL, false),
        )
    }

    @Test
    fun `periodic trigger is delayed by interval and not idle constrained`() {
        val periodicRequest = buildRecommendationPeriodicRequest()

        assertEquals(
            NetworkType.CONNECTED,
            periodicRequest.workSpec.constraints.requiredNetworkType,
        )
        assertFalse(periodicRequest.workSpec.constraints.requiresDeviceIdle())
        assertEquals(
            TimeUnit.DAYS.toMillis(RecommendationScheduler.PERIODIC_INTERVAL_DAYS),
            periodicRequest.workSpec.initialDelay,
        )
    }

    @Test
    fun `background evaluation request does not require device idle`() {
        val evalRequest = buildRecommendationEvaluationRequest(isManual = false)
        val isManual =
            evalRequest.workSpec.input.getBoolean(
                RecommendationScheduler.KEY_IS_MANUAL,
                true,
            )

        assertFalse(evalRequest.workSpec.constraints.requiresDeviceIdle())
        assertFalse(isManual)
    }
}
