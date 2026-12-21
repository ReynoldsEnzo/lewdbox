package com.r34browser.app.data.model

data class CryptoWallet(
    val symbol: String,
    val network: String,
    val address: String
)

object SupportConfig {
    const val GITHUB_REPO_URL = "https://github.com/reynoldsenzobeta-dotcom/r34-browser-android"
    const val BUG_REPORT_URL = "$GITHUB_REPO_URL/issues/new?template=bug_report.md"
    const val FEATURE_REQUEST_URL = "$GITHUB_REPO_URL/issues/new?template=feature_request.md"

    val DONATION_WALLETS: List<CryptoWallet> = listOf(
        // Wallet address(es) will be populated here once provided
    )
}
