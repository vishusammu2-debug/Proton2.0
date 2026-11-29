package com.example.data.marketplace

import android.content.Context
import android.telephony.TelephonyManager
import com.example.domain.marketplace.OperatorAuthStatus
import com.example.domain.marketplace.SimOperatorCompatibility
import com.example.domain.marketplace.SimOperatorId
import java.util.Locale

/**
 * Inspects active SIM carrier metadata using zero dangerous permissions (`TelephonyManager.simOperator`
 * and `simOperatorName`) and pairs it with verified backend commercial authorization records.
 *
 * Strictly enforces telecom honesty:
 * - Never pretends unused retail SIM data is transferable.
 * - Never substitutes mobile hotspot / VPN / proxy tethering for commercial operator authorization.
 * - Disables real-money selling unless the official backend reports [OperatorAuthStatus.AUTHORIZED].
 */
object SimOperatorDetector {

    fun detectDeviceAndIndianOperators(
        context: Context,
        backendAuthorizedOperators: Map<SimOperatorId, Long> = emptyMap(),
        unlimitedPermittedOperators: Set<SimOperatorId> = emptySet()
    ): List<SimOperatorCompatibility> {
        val (detectedId, detectedLabel, detectedMccMnc) = readActiveSimMetadata(context)
        return buildOperatorCatalog(
            detectedOperator = detectedId,
            detectedCarrierLabel = detectedLabel,
            detectedMccMnc = detectedMccMnc,
            backendAuthorizedOperators = backendAuthorizedOperators,
            unlimitedPermittedOperators = unlimitedPermittedOperators
        )
    }

    internal fun readActiveSimMetadata(context: Context): Triple<SimOperatorId?, String?, String?> {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                ?: return Triple(null, null, null)
            val mccMnc = tm.simOperator?.takeIf { it.isNotBlank() }
                ?: tm.networkOperator?.takeIf { it.isNotBlank() }
            val rawName = tm.simOperatorName?.takeIf { it.isNotBlank() }
                ?: tm.networkOperatorName?.takeIf { it.isNotBlank() }
            val resolved = resolveIndianOperator(rawName, mccMnc)
            Triple(resolved, rawName, mccMnc)
        } catch (_: SecurityException) {
            Triple(null, null, null)
        } catch (_: Exception) {
            Triple(null, null, null)
        }
    }

    fun resolveIndianOperator(carrierName: String?, mccMnc: String?): SimOperatorId? {
        val name = carrierName?.trim()?.lowercase(Locale.US).orEmpty()
        val code = mccMnc?.trim().orEmpty()

        return when {
            name.contains("airtel") || isAirtelMccMnc(code) -> SimOperatorId.AIRTEL
            name.contains("jio") || isJioMccMnc(code) -> SimOperatorId.JIO
            name.contains("vi ") || name == "vi" || name.contains("vodafone") || name.contains("idea") || isViMccMnc(code) -> SimOperatorId.VI
            name.contains("bsnl") || name.contains("mtnl") || name.contains("cellone") || isBsnlMccMnc(code) -> SimOperatorId.BSNL
            code.startsWith("404") || code.startsWith("405") || name.isNotBlank() -> SimOperatorId.OTHER
            else -> null
        }
    }

    fun buildOperatorCatalog(
        detectedOperator: SimOperatorId?,
        detectedCarrierLabel: String?,
        detectedMccMnc: String?,
        backendAuthorizedOperators: Map<SimOperatorId, Long> = emptyMap(),
        unlimitedPermittedOperators: Set<SimOperatorId> = emptySet()
    ): List<SimOperatorCompatibility> {
        return SimOperatorId.entries.map { op ->
            val isDetected = op == detectedOperator
            val authorizedQuotaMb = backendAuthorizedOperators[op]
            val unlimitedAllowed = authorizedQuotaMb != null && op in unlimitedPermittedOperators
            val authStatus = when {
                authorizedQuotaMb != null -> OperatorAuthStatus.AUTHORIZED
                op == SimOperatorId.OTHER -> OperatorAuthStatus.NOT_AUTHORIZED
                else -> OperatorAuthStatus.PARTNER_API_UNCONFIGURED
            }
            val explanation = when (authStatus) {
                OperatorAuthStatus.AUTHORIZED ->
                    "Official commercial partner API verified. Authorized transferable balance: $authorizedQuotaMb MB. Unlimited plans: ${if (unlimitedAllowed) "Explicitly permitted" else "Disabled (non-transferable)"}."
                OperatorAuthStatus.PARTNER_API_UNCONFIGURED ->
                    "Real-money selling disabled: ${op.legalEntityHint} B2B commercial data-transfer API and TRAI tariff authorization are not active in this build. Ordinary unlimited plans and hotspot tethering are strictly blocked."
                OperatorAuthStatus.NOT_AUTHORIZED ->
                    "Unsupported operator: No official telecom data-resale partnership or transfer API exists for this SIM."
            }
            SimOperatorCompatibility(
                operatorId = op,
                carrierLabel = if (isDetected && !detectedCarrierLabel.isNullOrBlank()) {
                    "${op.displayName} ($detectedCarrierLabel)"
                } else {
                    op.displayName
                },
                mccMnc = if (isDetected) detectedMccMnc else null,
                detectedOnDevice = isDetected,
                authStatus = authStatus,
                transferableDataMb = authorizedQuotaMb ?: 0L,
                statusExplanation = explanation,
                unlimitedResaleExplicitlyPermitted = unlimitedAllowed
            )
        }
    }

    private fun isAirtelMccMnc(code: String): Boolean = code in setOf(
        "40402", "40403", "40410", "40416", "40431", "40440", "40445", "40449",
        "40470", "40490", "40492", "40493", "40494", "40495", "40496", "40497", "40498",
        "40551", "40552", "40553", "40554", "40555", "40556"
    )

    private fun isJioMccMnc(code: String): Boolean =
        code == "405840" || (code.startsWith("40585") && code.length == 6) ||
            (code.startsWith("40586") && code.length == 6) ||
            (code.startsWith("40587") && code.length == 6)

    private fun isViMccMnc(code: String): Boolean = code in setOf(
        "40401", "40404", "40405", "40407", "40411", "40412", "40413", "40414", "40415",
        "40419", "40420", "40421", "40422", "40424", "40427", "40430", "40443", "40446",
        "40456", "40478", "40484", "40486", "40488", "40489", "40566", "40567", "40570",
        "405750", "405751", "405752", "405753", "405754", "405755", "405756"
    )

    private fun isBsnlMccMnc(code: String): Boolean = code in setOf(
        "40434", "40438", "40451", "40453", "40454", "40455", "40457", "40458", "40459",
        "40462", "40464", "40466", "40468", "40469", "40471", "40472", "40473", "40474",
        "40475", "40476", "40477", "40480", "40481"
    )
}
