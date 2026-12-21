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
        CryptoWallet(
            symbol = "BTC",
            network = "Bitcoin (SegWit)",
            address = "bc1qtxk6pn6qwtlek0uzqqlud82hljua7g5kek3cax"
        ),
        CryptoWallet(
            symbol = "ETH",
            network = "Ethereum (ERC-20)",
            address = "0x1920Ed0CB04A810A042414299045296122af4d8F"
        ),
        CryptoWallet(
            symbol = "XMR",
            network = "Monero",
            address = "85aufVs1qm9Lq9xnvJDByxYoNT7Kin9TN4xmE66A58aMPPfmeKD9cAxSECwnYnHgk25jGCnBrdEDYBjBcJxgnzrkMb29HSc"
        )
    )
}
