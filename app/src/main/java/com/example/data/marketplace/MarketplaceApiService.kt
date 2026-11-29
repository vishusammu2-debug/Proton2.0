package com.example.data.marketplace

import com.example.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class BackendPricingTierDto(
    val tierId: String,
    val dataMb: Long,
    val label: String,
    val pricePaise: Long,
    val updatedByAdminEpochMs: Long
)

data class BackendOperatorAuthDto(
    val operatorId: String,
    val authorized: Boolean,
    val transferableDataMb: Long,
    val reason: String,
    val unlimitedResalePermitted: Boolean = false
)

data class BackendConfigSnapshotDto(
    val pricingTiers: List<BackendPricingTierDto>,
    val operators: List<BackendOperatorAuthDto>,
    val ownerUpiVerified: Boolean,
    val ownerAuthorizationObtained: Boolean,
    val payoutProviderApproved: Boolean
)

data class InitiateSaleRequestDto(
    val userId: String,
    val operatorId: String,
    val tierId: String,
    val expectedPricePaise: Long,
    val planCategory: String = "FIXED_QUOTA"
)

data class InitiateSaleResponseDto(
    val transactionId: String,
    val operatorReferenceId: String?,
    val status: String,
    val grossPaise: Long,
    val customerSharePaise: Long,
    val platformCommissionPaise: Long,
    val message: String
)

data class InitiateWithdrawalRequestDto(
    val userId: String,
    val destinationId: String,
    val amountPaise: Long
)

data class WithdrawalStatusResponseDto(
    val withdrawalId: String,
    val status: String,
    val providerReferenceId: String?,
    val providerMessage: String,
    val estimatedResolution: String,
    val retryableFailure: Boolean = false,
    val failureCode: String? = null
)

interface MarketplaceApiService {
    @GET("v1/marketplace/config")
    suspend fun fetchMarketplaceConfig(): BackendConfigSnapshotDto

    @POST("v1/marketplace/sales/initiate")
    suspend fun initiateDataSale(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: InitiateSaleRequestDto
    ): InitiateSaleResponseDto

    @POST("v1/marketplace/payouts/withdraw")
    suspend fun initiateWithdrawal(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: InitiateWithdrawalRequestDto
    ): WithdrawalStatusResponseDto

    @GET("v1/marketplace/payouts/{withdrawalId}/status")
    suspend fun fetchWithdrawalStatus(
        @Path("withdrawalId") withdrawalId: String
    ): WithdrawalStatusResponseDto
}

object MarketplaceBackendClient {

    fun configuredBaseUrl(): String {
        val raw = BuildConfig.PROTON_MARKETPLACE_API_URL.trim()
        return if (raw.equals("UNCONFIGURED", ignoreCase = true)) "" else raw
    }

    fun isValidProductionBackendUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        return try {
            val uri = URI(rawUrl)
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            if (host == "localhost" || host == "127.0.0.1" || host == "::1") return false
            if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")) return false
            if (host.startsWith("172.")) {
                val second = host.split(".").getOrNull(1)?.toIntOrNull()
                if (second != null && second in 16..31) return false
            }
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
            if (addr != null && (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress)) {
                return false
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private val SAFE_RESOURCE_ID_REGEX = Regex("^[A-Za-z0-9_-]{3,128}$")

    fun isValidResourceId(id: String?): Boolean {
        val trimmed = id?.trim().orEmpty()
        return SAFE_RESOURCE_ID_REGEX.matches(trimmed) && !trimmed.contains("..")
    }

    fun isBackendConfigured(): Boolean = isValidProductionBackendUrl(configuredBaseUrl())

    fun createServiceOrNull(): MarketplaceApiService? {
        val baseUrl = configuredBaseUrl()
        if (!isValidProductionBackendUrl(baseUrl)) return null
        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.NONE // Never log financial payloads or headers
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
        return Retrofit.Builder()
            .baseUrl(normalizedBase)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(MarketplaceApiService::class.java)
    }
}
