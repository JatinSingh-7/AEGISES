package com.aegises.app.core.security

/**
 * Plain-language disclosures shown BEFORE any opt-in network request leaves the phone.
 */
object NetworkDisclosurePolicy {
    const val LIVE_LINK_CHECK_TITLE = "Live link inspection (optional)"
    const val LIVE_LINK_CHECK_DISCLOSURE =
        "When enabled, AEGISES connects directly from your phone to the link's host using a HEAD/TLS request to inspect redirects and the HTTPS certificate. Only the URL you choose to inspect leaves your phone. No AEGISES server, account, or message text is ever sent."

    const val RULE_UPDATE_TITLE = "Rule list updates (optional)"
    const val RULE_UPDATE_DISCLOSURE =
        "When enabled, AEGISES checks for updated known Indian sender headers and scam rules. No personal data, messages, or device identifiers are transmitted."
}
