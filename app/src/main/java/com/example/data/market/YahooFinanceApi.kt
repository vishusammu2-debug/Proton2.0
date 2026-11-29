package com.example.data.market

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class YahooChartResponse(
    val chart: YahooChartBody?
)

@JsonClass(generateAdapter = true)
data class YahooChartBody(
    val result: List<YahooChartResult>?,
    val error: YahooChartError?
)

@JsonClass(generateAdapter = true)
data class YahooChartError(
    val code: String?,
    val description: String?
)

@JsonClass(generateAdapter = true)
data class YahooChartResult(
    val meta: YahooChartMeta?,
    val timestamp: List<Long>?,
    val indicators: YahooIndicators?
)

@JsonClass(generateAdapter = true)
data class YahooChartMeta(
    val symbol: String?,
    val currency: String?,
    val exchangeName: String?,
    val shortName: String?,
    val longName: String?,
    val regularMarketPrice: Double?,
    val chartPreviousClose: Double?,
    val regularMarketTime: Long?
)

@JsonClass(generateAdapter = true)
data class YahooIndicators(
    val quote: List<YahooQuoteSeries>?
)

@JsonClass(generateAdapter = true)
data class YahooQuoteSeries(
    val open: List<Double?>?,
    val high: List<Double?>?,
    val low: List<Double?>?,
    val close: List<Double?>?,
    val volume: List<Long?>?
)

interface YahooFinanceApi {
    @GET("v8/finance/chart/{symbol}")
    suspend fun getChart(
        @Path("symbol") symbol: String,
        @Query("range") range: String = "3mo",
        @Query("interval") interval: String = "1d"
    ): YahooChartResponse
}
